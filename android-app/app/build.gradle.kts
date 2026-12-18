
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val phoneGuardBaseUrl = providers.gradleProperty("PHONEGUARD_BASE_URL")
    .orElse("http://10.0.2.2:8000")
    .get()

android {
    namespace = "com.phoneguard.app"
    compileSdk = 36

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.phoneguard.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"$phoneGuardBaseUrl\""
        )
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
}
