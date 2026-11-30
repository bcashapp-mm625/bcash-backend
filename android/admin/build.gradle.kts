import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val relProps = Properties().also { p -> val f = rootProject.file("keys/signing.properties"); if (f.exists()) f.inputStream().use { p.load(it) } }

android {
    signingConfigs {
        create("rel") {
            if (relProps.isNotEmpty()) {
                storeFile = rootProject.file("keys/" + relProps.getProperty("storeFile"))
                storePassword = relProps.getProperty("storePassword")
                keyAlias = relProps.getProperty("alias")
                keyPassword = relProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = if (relProps.isNotEmpty()) signingConfigs.getByName("rel") else signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
    namespace = "com.example.expenses.admin"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bcash.admin"
        minSdk = 26
        targetSdk = 34
        versionCode = 113
        versionName = "1.71.0"
        buildConfigField("String", "API_BASE_URL", "\"https://bcash-backend.vercel.app\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
}
