import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinSerialization)
}

val dsmgrVersionName = providers.gradleProperty("dsmgr.versionName").get()
val dsmgrVersionCode = providers.gradleProperty("dsmgr.versionCode").get().toInt()
val generatedBuildInfoDir = layout.buildDirectory.dir("generated/dsmgrBuildInfo/commonMain/kotlin")

val generateDsmgrBuildInfo = tasks.register("generateDsmgrBuildInfo") {
    inputs.property("versionName", dsmgrVersionName)
    inputs.property("versionCode", dsmgrVersionCode)
    outputs.dir(generatedBuildInfoDir)
    doLast {
        val outFile = generatedBuildInfoDir.get().file("com/iky/dsmgr/core/data/DsmgrBuildInfo.kt").asFile
        outFile.parentFile.mkdirs()
        outFile.writeText(
            """
            package com.iky.dsmgr.core.data

            internal object DsmgrBuildInfo {
                const val VERSION_NAME: String = "$dsmgrVersionName"
                const val VERSION_CODE: Int = $dsmgrVersionCode
            }
            """.trimIndent() + "\n",
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain {
            kotlin.srcDir(generateDsmgrBuildInfo)
        }
        commonMain.dependencies {
            api(projects.core.model)
            api(projects.core.synologyApi)
            implementation(projects.core.security)
            implementation(projects.core.network)
            implementation(libs.koin.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.androidx.sqlite)
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.sqlite.framework)
        }
        iosMain.dependencies {
            implementation(libs.androidx.sqlite.framework)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.androidx.sqlite.bundled)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

android {
    namespace = "com.iky.dsmgr.core.data"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
