plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val eigenBuild = (project.findProperty("eigenBuild") as String?)?.toBoolean() ?: false

android {
    namespace = "nl.okkies.gamekings"
    compileSdk = 36
    defaultConfig {
        applicationId = "nl.okkies.gamekings"
        minSdk = 26          // Android TV 8.0 en nieuwer
        targetSdk = 34
        versionCode = 18
        versionName = "0.3.10"
        // The maker's own build adds a few private extras from src/eigen, which is not part of the public source.
        buildConfigField("boolean", "EIGEN_BUILD", eigenBuild.toString())
        val lezer = "riff"
        buildConfigField("String", "NIEUWSLEZER", "\"" + lezer + "\"")
    }
    val variant = if (eigenBuild) "eigen" else "community"
    sourceSets["main"].java.srcDir("src/$variant/java")
    if (eigenBuild) {
        sourceSets["main"].assets.srcDir("src/eigen/assets")
        sourceSets["main"].res.srcDir("src/eigen/res")
        listOf("debug", "release").forEach { sourceSets[it].manifest.srcFile("src/eigen/AndroidManifest.xml") }
    }
    // Sign with your own key (PKCS12) through the environment: THUIS_KEYSTORE, THUIS_KEYSTORE_PASSWORD, THUIS_KEY_ALIAS,
    // THUIS_KEY_PASSWORD. Without THUIS_KEYSTORE a release build falls back to the debug key.
    val eigenSleutel = System.getenv("THUIS_KEYSTORE")
    signingConfigs {
        if (eigenSleutel != null) create("eigen") {
            storeFile = file(eigenSleutel)
            storeType = "PKCS12"
            storePassword = System.getenv("THUIS_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("THUIS_KEY_ALIAS")
            keyPassword = System.getenv("THUIS_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (eigenSleutel != null) "eigen" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
}

dependencies {
    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.security:security-crypto:1.1.0")   // EncryptedSharedPreferences voor de login
    implementation("com.google.zxing:core:3.5.3")              // QR codes on the device (Apache-2.0)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")                  // real org.json for JVM unit tests
}
