// Build file of the Android app module.
// The shared (platform independent) code lives in the :shared module.
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
}

android {
    compileSdk = 37

    defaultConfig {
        // FORK: the original app uses "com.katiearose.sobriety". A different applicationId lets the
        // fork be installed NEXT TO the original (no data is overwritten). Change it only before
        // the first install: Android treats another id as another app, and its data does not move.
        // The code package / namespace (below) deliberately stays "com.katiearose.sobriety".
        applicationId = "io.github.mircodhd.sobrietyneo"
        // Increase versionCode with every build that is installed over an older one, otherwise
        // Android refuses the update. Version names: releases on GitHub are "v11.0.0", "v11.0.1";
        // local test builds before a release are "v11.0.1-1", "v11.0.1-2", ... (never published).
        versionCode = 33
        versionName = "v12.1.0-beta.1"
        base.archivesName.set("Sobriety-Neo-$versionName")
    }

    // Sobriety Neo comes in two variants ("flavors") that share all data logic and most screens:
    //  - neo:     the new user interface (tabs, new cards, more options), Android 12+ (API 31).
    //             This is the main app and keeps the app id, so an installed Sobriety Neo is updated to it.
    //  - classic: the user interface of the original app, Android 8.0+ (API 26), as an extra app
    //             ("Sobriety Neo Classic") with its own app id, so both can be installed side by side.
    // Code and resources only used by one variant live in src/neo and src/classic; everything else
    // is in src/main. Each variant has its own activities/Main.kt. BuildConfig.NEW_UI tells shared
    // code which variant is running.
    flavorDimensions += "ui"
    productFlavors {
        create("neo") {
            dimension = "ui"
            minSdk = 31
            targetSdk = 37
            buildConfigField("boolean", "NEW_UI", "true")
        }
        create("classic") {
            dimension = "ui"
            minSdk = 26
            targetSdk = 34
            applicationIdSuffix = ".classic"
            versionNameSuffix = "-classic"
            buildConfigField("boolean", "NEW_UI", "false")
        }
    }

    signingConfigs {
        // FORK: one fixed key for debug builds. Builds on GitHub get a fresh random debug key on
        // every run, and Android refuses to install an update that is signed with another key
        // ("App not installed"). The key is public (password "android"), which is fine for personal
        // test builds but it must NOT be used to publish the app. Releases use the private key below.
        getByName("debug") {
            storeFile = file("fork-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // Release key: private, never in the repository. Its location is read from a properties
        // file (storeFile, storePassword, keyAlias, keyPassword) whose path is given by
        //   - the line "release.signing=/path/to/signing.properties" in local.properties, or
        //   - the environment variable SOBRIETY_SIGNING_PROPERTIES.
        // Without it, release builds are produced unsigned (and can not be installed).
        releaseSigningProperties()?.let { props ->
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles += getDefaultProguardFile("proguard-android-optimize.txt")
            proguardFiles += file("proguard-rules.pro")
        }

        debug {
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles += getDefaultProguardFile("proguard-android-optimize.txt")
            proguardFiles += file("proguard-rules.pro")
            versionNameSuffix = "-debug"
            isJniDebuggable = false
            //signingConfig = signingConfigs.debug
        }
    }
    compileOptions {
        // java.time is built in from Android 8.0 (API 26); core library desugaring is not needed.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        // View binding generates a class per layout (ActivityMainBinding ...), no findViewById.
        viewBinding = true
        buildConfig = true
    }
    androidResources {
        // Per-app language (Android 13+): AGP lists every language the app has translations for
        // (values-xx folders) in a generated locale config, so the user can pick the app's
        // language in Android's settings (Settings > Apps > Sobriety Neo > Language). The default
        // language of the unqualified "values" folder is set in res/resources.properties.
        generateLocaleConfig = true
    }
    lint {
        // New texts are only written in English; translations are added by contributors.
        disable += listOf("MissingTranslation")
    }
    // Package of the code and of the generated R / BuildConfig classes (not the app id!).
    namespace = "com.katiearose.sobriety"
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {

    // Platform independent code: data model, time calculation, saving/loading (see shared/).
    implementation(project(":shared"))
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0")
    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.7.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    // Swipeable tabs of the new UI.
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.preference:preference-ktx:1.2.0")
    //required for AndroidX Preference library
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.5.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.5.1")
    implementation("com.github.vipulasri:timelineview:1.1.5")
    // Sobriety Neo app lock: Android's own fingerprint / face dialog (works on all supported
    // Android versions, nothing leaves the phone).
    implementation("androidx.biometric:biometric:1.4.0")
    // Spring (physics) animations for the press feedback and the elastic lists (Sobriety Neo).
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.0")
}

/** The release signing properties (see signingConfigs above), or null if none are configured. */
fun releaseSigningProperties(): Properties? {
    val local = Properties()
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) localFile.inputStream().use { local.load(it) }
    val path = local.getProperty("release.signing") ?: System.getenv("SOBRIETY_SIGNING_PROPERTIES") ?: return null
    val file = File(path)
    if (!file.exists()) return null
    return Properties().apply { file.inputStream().use { load(it) } }
}
