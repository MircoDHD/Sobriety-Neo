// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application").version("9.5.3").apply(false)
    id("com.android.kotlin.multiplatform.library").version("9.5.3").apply(false)
    kotlin("multiplatform").version("2.5.0").apply(false)
    kotlin("plugin.serialization").version("2.5.0").apply(false)
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}