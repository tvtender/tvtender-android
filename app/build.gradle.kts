import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Version from gradle.properties (or -PtvtenderVersion=…): "1.2.3" or "1.2.3-rc.4". versionCode must grow with
// every release Android installs over the last: major, minor and patch get 3 digits each below, and a final
// release ranks above its rcs (rc.N adds N, a final adds 99).
val appVersion = (findProperty("tvtenderVersion") as String?) ?: "0.1.0"
val appVersionCode = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-rc\.(\d+))?$""").matchEntire(appVersion)?.destructured
    ?.let { (major, minor, patch, rc) -> ((major.toInt() * 1000 + minor.toInt()) * 1000 + patch.toInt()) * 100 + (rc.toIntOrNull() ?: 99) }
    ?: error("tvtenderVersion must look like 1.2.3 or 1.2.3-rc.4, not $appVersion")

// The release signing key never lives in this repo. Looked for, in order:
// - environment variables (GitHub Actions secrets): TVT_KEYSTORE_FILE, TVT_KEYSTORE_PASSWORD, TVT_KEY_ALIAS, TVT_KEY_PASSWORD;
// - a keystore.properties file: -PtvtenderKeys=<path>, else ~/.tvtender/keystore.properties.
// Without either, release builds come out unsigned.
val signing: Map<String, String>? = System.getenv("TVT_KEYSTORE_FILE")?.let {
    mapOf(
        "storeFile" to it,
        "storePassword" to System.getenv("TVT_KEYSTORE_PASSWORD").orEmpty(),
        "keyAlias" to (System.getenv("TVT_KEY_ALIAS") ?: "tvtender"),
        "keyPassword" to System.getenv("TVT_KEY_PASSWORD").orEmpty(),
    )
} ?: file((findProperty("tvtenderKeys") as String?) ?: "${System.getProperty("user.home")}/.tvtender/keystore.properties")
    .takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) }.let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } } }

android {
    namespace = "app.tvtender.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.tvtender.tv"
        minSdk = 24 // Android 7: covers older TV boxes and every Fire TV stick still in use
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersion
        // Where the app looks for a newer version: the latest release of the public app repo. -PupdateUrl=… for a test server.
        buildConfigField(
            "String", "UPDATE_URL",
            "\"" + ((findProperty("updateUrl") as String?) ?: "https://api.github.com/repos/tvtender/tvtender-android/releases/latest") + "\"",
        )
        // Test boxes only (-PtestLogin=true): the app takes a player login from an adb command instead of a
        // setup code. Never in builds given to anyone: any app on the TV could send that command.
        buildConfigField("boolean", "TEST_LOGIN", (findProperty("testLogin") == "true").toString())
    }

    signingConfigs {
        if (signing != null) create("release") {
            storeFile = file(signing.getValue("storeFile"))
            storePassword = signing.getValue("storePassword")
            keyAlias = signing.getValue("keyAlias")
            keyPassword = signing.getValue("keyPassword")
        }
    }

    buildTypes {
        // Its own app ID, so a test build sits beside the official app (with its own data) instead of clashing with
        // its signing key. No update check: releases are signed for the official app and can't install over this one.
        debug {
            applicationIdSuffix = ".debug"
            if (findProperty("updateUrl") == null) buildConfigField("String", "UPDATE_URL", "\"\"")
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signing != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.tv:tv-material:1.0.0")
    // The TV home screen's Continue watching row (Watch Next).
    implementation("androidx.tvprovider:tvprovider:1.1.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
