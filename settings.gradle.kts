pluginManagement {
    repositories {
        mavenCentral()
        google { content { includeGroupByRegex("androidx[.].*") } }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google { content { includeGroupByRegex("androidx[.].*") } }
        gradlePluginPortal()
    }
}

rootProject.name = "zeravrix-cataloge-rs"
include("zeravrix-cataloge-rs-ksp")
