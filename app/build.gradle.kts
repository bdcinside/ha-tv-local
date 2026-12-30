plugins {
    id("com.android.application")
}

android {
    // The app is Java-only. AGP 9 otherwise automatically adds kotlin-stdlib.
    enableKotlin = false
    namespace = "de.bdcinside.hatvlocal"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.bdcinside.hatvlocal"
        minSdk = 25
        targetSdk = 36
        versionCode = 30001
        versionName = "0.3.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    val stableStore = System.getenv("HA_TV_KEYSTORE_PATH")
    if (!stableStore.isNullOrBlank()) {
        signingConfigs.create("stable") {
            storeFile = file(stableStore)
            storePassword = requireNotNull(System.getenv("HA_TV_KEYSTORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("HA_TV_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("HA_TV_KEY_PASSWORD"))
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            if (!stableStore.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
    }
}
// No runtime dependencies. Android SDK and system WebView only.
