// Build file of the shared module: code that does not depend on Android and could also be used by
// the iOS port. The data model (Addiction), the time calculation (ElapsedTime), JSON conversion
// and the unit tests live here.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "com.katiearose.sobriety.shared"
        compileSdk = 33
        minSdk = 21

        androidResources {
            enable = true
        }

        withHostTest {}

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach {
        it.binaries.framework {
            baseName = "shared"
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.4.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
        }
        // Unit tests in src/commonTest run on the JVM via the Android host test task (also in CI).
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}