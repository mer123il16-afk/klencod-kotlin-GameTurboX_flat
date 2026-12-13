plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// بدون معرّفاتك تُستخدم معرّفات Google الرسمية للاختبار
val admobAppId = (project.findProperty("ADMOB_APP_ID") as String?)?.takeIf { it.isNotBlank() }
    ?: "ca-app-pub-3940256099942544~3347511713"
val rewardedId = (project.findProperty("ADMOB_REWARDED_ID") as String?)?.takeIf { it.isNotBlank() }
    ?: "ca-app-pub-3940256099942544/5224354917"

android {
    namespace = "com.gameturbox"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.gameturbox"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "REWARDED_UNIT_ID", "\"$rewardedId\"")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.android.gms:play-services-ads:23.2.0")
}
