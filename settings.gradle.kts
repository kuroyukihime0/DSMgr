rootProject.name = "DSMgr"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        if (System.getenv("CI") == "true") {
            maven {
                name = "GoogleMavenCentralMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        if (System.getenv("CI") == "true") {
            maven {
                name = "GoogleMavenCentralMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2")
            }
        }
        mavenCentral()
    }
}

include(":composeApp")

include(":core:model")
include(":core:network")
include(":core:synology-api")
include(":core:security")
include(":core:data")
include(":core:designsystem")

include(":feature:auth")
include(":feature:dashboard")
include(":feature:files")
include(":feature:docker")
include(":feature:packages")
include(":feature:downloadstation")
include(":feature:storage")
include(":feature:vmm")
include(":feature:logs")
include(":feature:controlpanel")
include(":feature:photos")
include(":feature:settings")
