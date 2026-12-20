import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("mmaarij.axycord.plugin")
}

val releaseSigningFile = rootProject.file("keystore.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.exists()) releaseSigningFile.inputStream().use(::load)
}

axycordPlugin {
    id.set("mmaarij123.axycord.superplugin")
    entrypoint.set("mmaarij123.axycord.superplugin.SuperPlugin")
    description.set("Custom RPC, owner crowns, member counts, mention avatars, profile badges, server info, sidebar indicators, Google Fonts, voice note downloads, voice join/leave sounds, mass mention confirmation, NSFW media reveal, chat filters, staff tags, NSFW channel labels, and automatic voice status.")
    // Plugin API levels, independent of the app's versionName and SDK artifact version.
    axycordVersionMinimum.set(3)
    axycordVersionMaximumExclusive.set(4)
    usesResources.set(true)
    async()
}

android {
    namespace = "mmaarij123.axycord.superplugin"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "mmaarij123.axycord.superplugin"
        minSdk = 23
        targetSdk = 36
        versionCode = 11
        versionName = "4.4"
    }

    signingConfigs {
        if (releaseSigningFile.exists()) create("release") {
            storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
            storePassword = releaseSigning.getProperty("storePassword")
            keyAlias = releaseSigning.getProperty("keyAlias")
            keyPassword = releaseSigning.getProperty("keyPassword")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    }
    lint {
        checkOnly += setOf("NewApi")
        fatal += "NewApi"
    }
}

dependencies {
    val checkout = providers.gradleProperty("axycordCheckout").orNull
    if (checkout != null) {
        val sdk = file(checkout).resolve("build/plugin-sdk/axycord-plugin-api-1.0.6.jar")
        require(sdk.isFile) { "Generate the local SDK first: scripts/build.sh pluginSdkJar" }
        compileOnly(files(sdk))
    } else {
        compileOnly("mmaarij.axycord:plugin-api:1.0.6")
    }
    compileOnly(kotlin("stdlib"))
    compileOnly(libs.rxjava)
    compileOnly("androidx.fragment:fragment:1.8.9")
    compileOnly("androidx.appcompat:appcompat:1.7.1")
    testImplementation("androidx.fragment:fragment:1.8.9")
    testImplementation("androidx.appcompat:appcompat:1.7.1")
    compileOnly("androidx.core:core:1.16.0") { isTransitive = false }
    compileOnly("androidx.recyclerview:recyclerview:1.4.0") { isTransitive = false }
    testImplementation("mmaarij.axycord:plugin-api:1.0.6")
    testImplementation(kotlin("stdlib"))
    testImplementation(libs.rxjava)
    testImplementation("androidx.recyclerview:recyclerview:1.4.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
}

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
}
