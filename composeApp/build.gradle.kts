import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            linkerOpts("-lsqlite3")
            if (buildType == NativeBuildType.RELEASE) {
                freeCompilerArgs += listOf("-Xadd-light-debug=disable")
            }
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(compose.preview)
        }
        commonMain.dependencies {
            implementation(projects.core.designsystem)
            implementation(projects.core.security)
            implementation(projects.core.data)
            implementation(projects.feature.auth)
            implementation(projects.feature.dashboard)
            implementation(projects.feature.files)
            implementation(projects.feature.docker)
            implementation(projects.feature.packages)
            implementation(projects.feature.downloadstation)
            implementation(projects.feature.storage)
            implementation(projects.feature.vmm)
            implementation(projects.feature.logs)
            implementation(projects.feature.controlpanel)
            implementation(projects.feature.photos)
            implementation(projects.feature.settings)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

android {
    namespace = "com.iky.dsmgr"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.iky.dsmgr"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = providers.gradleProperty("dsmgr.versionCode").get().toInt()
        versionName = providers.gradleProperty("dsmgr.versionName").get()
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    signingConfigs {
        val keystorePath = System.getenv("DSMGR_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("DSMGR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DSMGR_KEY_ALIAS")
                keyPassword = System.getenv("DSMGR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}

compose.desktop {
    val dsmgrVersionName = providers.gradleProperty("dsmgr.versionName").get()
    application {
        mainClass = "com.iky.dsmgr.MainKt"
        jvmArgs("-Ddsmgr.app.version=$dsmgrVersionName")

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "DSMgr"
            packageVersion = dsmgrVersionName
            description = "Synology DSM Manager"
            vendor = "com.iky.dsmgr"
            modules(
                "java.instrument",
                "java.logging",
                "java.naming",
                "java.net.http",
                "jdk.crypto.ec",
                "jdk.unsupported",
            )

            macOS {
                bundleID = "com.iky.dsmgr"
                iconFile.set(project.file("src/desktopMain/resources/icon.icns"))
            }
            windows {
                iconFile.set(project.file("src/desktopMain/resources/icon.ico"))
                upgradeUuid = "7e4f2c91-6b3d-4a8e-9c12-5d8f0a3e6b41"
            }
            linux {
                iconFile.set(project.file("src/desktopMain/resources/icon.png"))
            }
        }
    }
}

val syncIosVersion = tasks.register("syncIosVersion") {
    val versionName = providers.gradleProperty("dsmgr.versionName").get()
    val versionCode = providers.gradleProperty("dsmgr.versionCode").get()
    val plistFile = rootProject.file("iosApp/iosApp/Info.plist")
    inputs.property("versionName", versionName)
    inputs.property("versionCode", versionCode)
    outputs.file(plistFile)
    doLast {
        if (!plistFile.exists()) return@doLast
        val original = plistFile.readText()
        val safeVersionName = Regex.escapeReplacement(versionName)
        val safeVersionCode = Regex.escapeReplacement(versionCode)
        val updated = original
            .replace(
                Regex("(<key>CFBundleShortVersionString</key>\\s*<string>)[^<]*(</string>)"),
                "$1$safeVersionName$2",
            )
            .replace(
                Regex("(<key>CFBundleVersion</key>\\s*<string>)[^<]*(</string>)"),
                "$1$safeVersionCode$2",
            )
        if (updated != original) {
            plistFile.writeText(updated)
        }
    }
}

tasks.matching {
    (it.name.startsWith("link") && it.name.contains("FrameworkIos")) ||
        it.name == "embedAndSignAppleFrameworkForXcode"
}.configureEach {
    dependsOn(syncIosVersion)
}
