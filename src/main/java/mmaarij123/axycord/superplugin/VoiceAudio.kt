package mmaarij123.axycord.superplugin

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.PathShape
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.PathParser
import androidx.fragment.app.FragmentActivity
import com.discord.R
import com.discord.api.message.attachment.MessageAttachment
import com.discord.utilities.attachments.AttachmentUrlRefresher
import com.discord.utilities.rest.ClientBackend
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import rx.Observable
import rx.schedulers.Schedulers
import rx.subscriptions.CompositeSubscription

private const val FOLDER = "voiceAudioFolder"
private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private const val DOWNLOAD_PATH = "M11 3h2v10.2l3.6-3.6L18 11l-6 6-6-6 1.4-1.4 3.6 3.6z M4 16h2v4h12v-4h2v6H4z"
private const val MAX_BYTES = 50L * 1024 * 1024

internal fun audioName(messageId: Long, filename: String): String {
    val ext = filename.substringAfterLast('.', "").lowercase()
    return "voice-$messageId.${ext.takeIf { it in setOf("ogg", "opus", "mp3", "m4a", "wav", "webm", "aac", "flac") } ?: "ogg"}"
}
internal fun downloadIcon(view: TextView) = ShapeDrawable(
    PathShape(PathParser.createPathFromPathData(DOWNLOAD_PATH), 24f, 24f)
).apply {
    intrinsicWidth = view.dp(24)
    intrinsicHeight = view.dp(24)
    setTint(view.context.color(R.attr.colorInteractiveNormal))
}

internal class VoiceAudio(private val plugin: SuperPlugin) {
    private val tasks = CompositeSubscription()
    private val saving = mutableSetOf<Long>()
    private var picker: androidx.activity.result.ActivityResultLauncher<Intent>? = null
    private val context get() = plugin.scope.applicationContext
    private val resolver get() = context.contentResolver

    fun close() {
        picker?.unregister()
        picker = null
        tasks.clear()
        saving.clear()
    }

    private fun folder(): Uri? = plugin.scope.settings.getString(FOLDER).takeIf { it.isNotBlank() }
        ?.let(Uri::parse)?.takeIf { uri -> resolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission } }

    private fun label(): String {
        val uri = folder() ?: return "Select save folder"
        return "Save folder: ${DocumentsContract.getTreeDocumentId(uri).substringAfterLast('/').substringAfterLast(':')}"
    }

    fun folderButton(viewContext: android.content.Context) = viewContext.action(label()) { button ->
        plugin.scope.runOnMainThread { host ->
            val activity = host as? FragmentActivity
            if (activity == null) {
                toast("Folder picker unavailable")
                return@runOnMainThread
            }
            if (picker != null) return@runOnMainThread
            runCatching {
                picker = activity.activityResultRegistry.register("superplugin.voice.folder", ActivityResultContracts.StartActivityForResult()) { result ->
                    picker?.unregister()
                    picker = null
                    val data = result.data
                    val uri = data?.data
                    if (result.resultCode == Activity.RESULT_OK && uri != null) {
                        runCatching {
                            require(uri.scheme == "content" && DocumentsContract.getTreeDocumentId(uri).isNotBlank())
                            val flags = data.flags and ACCESS
                            require(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
                            resolver.takePersistableUriPermission(uri, flags)
                            plugin.scope.settings.putString(FOLDER, uri.toString())
                            button.text = label()
                        }.onFailure { toast("Couldn't save folder access") }
                    }
                }
                picker?.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                    ACCESS or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ))
            }.onFailure {
                picker?.unregister()
                picker = null
                toast("Couldn't open folder picker")
            }
        }
    }

    fun save(id: Long, attachment: MessageAttachment) {
        val tree = folder() ?: return toast("Select a save folder in SuperPlugin first")
        if (!saving.add(id)) return
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        fun finished(message: String) = main.post {
            saving.remove(id)
            if (plugin.active(Feature.VOICE_AUDIO)) toast(message)
        }
        val name = audioName(id, attachment.filename)
        tasks.add(Observable.fromCallable {
            fun checked(raw: String): URL {
                val url = URL(raw)
                val backend = ClientBackend.active
                val allowed = listOf(URL(backend.cdn), URL(backend.media))
                fun URL.portOrHttps() = if (port == -1) 443 else port
                require(url.protocol == "https" && url.userInfo == null && allowed.any {
                    url.host.equals(it.host, ignoreCase = true) && url.portOrHttps() == it.portOrHttps()
                })
                return url
            }
            checked(attachment.url)
            val resolved = AttachmentUrlRefresher.refreshExpired(listOf(attachment.url), System.currentTimeMillis())
                .timeout(20, java.util.concurrent.TimeUnit.SECONDS).toBlocking().first()[attachment.url]
            val url = checked(resolved ?: attachment.url)
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
            }
            var target: Uri? = null
            try {
                check(connection.responseCode == 200)
                check(attachment.size in 1..MAX_BYTES)
                val mime = attachment.contentType?.substringBefore(';')?.takeIf { it.startsWith("audio/") } ?: "audio/ogg"
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                target = checkNotNull(DocumentsContract.createDocument(resolver, parent, mime, name))
                connection.inputStream.use { input ->
                    checkNotNull(resolver.openOutputStream(target, "w")).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= attachment.size)
                            output.write(buffer, 0, count)
                        }
                        check(total == attachment.size)
                    }
                }
            } catch (error: Exception) {
                target?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                throw error
            } finally {
                connection.disconnect()
            }
            name
        }.subscribeOn(Schedulers.io()).subscribe({ finished("Audio saved") }, { finished("Couldn't save audio. Check the folder or try again.") }))
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
