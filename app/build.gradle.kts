import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Ondertekensleutel: keystore/keystore.properties (niet delen, wel bewaren: nodig voor updates)
val ksProps = Properties().apply {
    val f = rootProject.file("keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.habittracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.crosshabit"
        minSdk = 26
        targetSdk = 35
        versionCode = 48
        versionName = "5.13"
    }

    signingConfigs {
        create("release") {
            if (ksProps.isNotEmpty()) {
                storeFile = rootProject.file("keystore/" + ksProps.getProperty("storeFile"))
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
        // testversie: naast de echte app te installeren (eigen naam en eigen gegevens), zodat de echte app blijft staan
        debug {
            applicationIdSuffix = ".test"
            resValue("string", "app_name", "CrossHabit test")
        }
        // snelle testversie: zoals de release (geoptimaliseerd en niet debugbaar, dus net zo vlot), maar met de testsleutel ondertekend en
        // als "CrossHabit test" naast de echte app; bouwen met ./gradlew assembleSnel
        create("snel") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            resValue("string", "app_name", "CrossHabit test")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
        }
    }
    // F-Droid: geen versleuteld afhankelijkhedenblok (van Google) in de APK
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true; unitTests.isIncludeAndroidResources = true }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.emoji2:emoji2-emojipicker:1.5.0")   // Android-emojikiezer (fase 4)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // echte JSON in JVM-tests
    // Robolectric: Android-simulatie op de JVM voor UI- en meldingstests en schermafbeeldingen
    testImplementation(bom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
