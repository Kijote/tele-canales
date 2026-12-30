plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "ar.telecanales"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "ar.telecanales"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("apkVersionCode").orNull?.toInt() ?: 2
        versionName = providers.gradleProperty("apkVersionName").getOrElse("0.2")

        val canalesUrl = providers.gradleProperty("canalesUrl").getOrElse("")
        buildConfigField("String", "CANALES_URL", "\"$canalesUrl\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // El catálogo se edita en catalogo/ (lo mismo que se publica en GitHub) y viaja dentro de la APK.
    sourceSets["main"].assets.srcDir("../catalogo")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-session:$media3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
