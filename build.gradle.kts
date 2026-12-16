// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application").version("8.13.2").apply(false)
    id("com.android.library").version("8.13.2").apply(false)
    kotlin("android").version("2.2.21").apply(false)
    kotlin("multiplatform").version("2.2.21").apply(false)
    kotlin("plugin.serialization").version("2.2.21").apply(false)
}

tasks.register("clean") {
    delete(rootProject.buildDir)
}