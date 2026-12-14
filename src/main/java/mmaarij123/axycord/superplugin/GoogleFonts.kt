package mmaarij123.axycord.superplugin

import android.graphics.Typeface
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

internal data class Family(val name: String, val weight: String, val subsets: String)

internal object GoogleFonts {
    private val script = Regex("[a-z0-9-]+")

    fun parse(data: String): List<Family> {
        val items = JSONObject(data.substringAfter(")]}'")).getJSONArray("familyMetadataList")
        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val name = item.optString("family").trim()
                if (name.isEmpty() || name.length > 120) continue
                val styles = item.optJSONObject("fonts") ?: continue
                val weight = if (styles.has("400")) "400" else styles.keys().asSequence()
                    .filter { it.matches(Regex("[1-9]00i?")) }.firstOrNull() ?: continue
                val subsets = item.optJSONArray("subsets") ?: org.json.JSONArray()
                val scripts = (0 until subsets.length()).map { subsets.optString(it) }
                    .filter { it != "menu" && it.matches(script) }.joinToString(",")
                add(Family(name, weight, scripts))
            }
        }.also { require(it.isNotEmpty()) }
    }

    fun search(items: List<Family>, query: String): List<Family> {
        val q = query.trim()
        return items.filter { it.name.contains(q, true) }
            .sortedBy { when {
                it.name.equals(q, true) -> 0
                it.name.startsWith(q, true) -> 1
                else -> 2
            } }.take(20)
    }

    fun catalog() = parse(request("https://fonts.google.com/metadata/fonts", 8 * 1024 * 1024).decodeToString())

    fun fontUrl(css: String) = requireNotNull(
        Regex("""url\((https://fonts\.gstatic\.com/s/[a-zA-Z0-9_/-]+\.ttf)\)""").find(css)
    ).groupValues[1]

    private fun request(url: String, limit: Int): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            // The legacy Android CSS client receives TrueType, not browser-only WOFF2 subsets.
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android 4.4; Mobile)")
            require(connection.responseCode == 200 && connection.contentLength <= limit)
            return connection.inputStream.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16384)
                while (true) {
                    val size = stream.read(buffer)
                    if (size < 0) break
                    require(out.size() + size <= limit)
                    out.write(buffer, 0, size)
                }
                out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    fun file(dir: File, name: String) = File(dir, "font-" + UUID.nameUUIDFromBytes(name.toByteArray()) + ".ttf")

    fun download(dir: File, family: Family): Typeface {
        val file = file(dir, family.name)
        if (file.exists()) return Typeface.createFromFile(file)
        val name = URLEncoder.encode(family.name, "UTF-8")
        val style = if (family.weight == "400") "" else ":" + family.weight.replace("i", "italic")
        val subsets = if (family.subsets.isEmpty()) "" else "&subset=${family.subsets}"
        val css = request("https://fonts.googleapis.com/css?family=$name$style$subsets", 256 * 1024).decodeToString()
        val bytes = request(fontUrl(css), 32 * 1024 * 1024)
        require(bytes.size > 12 && bytes.copyOfRange(0, 4).contentEquals(byteArrayOf(0, 1, 0, 0)))
        dir.mkdirs()
        val temp = File.createTempFile("font-", ".tmp", dir)
        try {
            temp.writeBytes(bytes)
            check(temp.renameTo(file) || file.isFile)
            return try {
                Typeface.createFromFile(file).also { check(it != Typeface.DEFAULT) }
            } catch (e: RuntimeException) {
                file.delete()
                throw e
            }
        } finally {
            temp.delete()
        }
    }
}
