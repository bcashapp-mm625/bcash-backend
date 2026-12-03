import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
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
    namespace = "com.example.expenses"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bcash.app"
        minSdk = 26
        targetSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 145
        versionName = "1.103.0"
        // عدّل الرابط ده لو حبيت، أو من شاشة الدخول -> إعدادات السيرفر
        buildConfigField("String", "API_BASE_URL", "\"https://bcash-backend.vercel.app\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}
