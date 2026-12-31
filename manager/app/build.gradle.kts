@file:Suppress("UnstableApiUsage")

import com.google.protobuf.gradle.id

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.lsplugin.apksign)
    alias(libs.plugins.protobuf)
    id("kotlin-parcelize")
}

val androidCompileSdkVersion = rootProject.extra["androidCompileSdkVersion"] as Int
val androidCompileSdkVersionMinor = rootProject.extra["androidCompileSdkVersionMinor"] as Int
val androidCompileNdkVersion = rootProject.extra["androidCompileNdkVersion"] as String
val androidBuildToolsVersion = rootProject.extra["androidBuildToolsVersion"] as String
val androidMinSdkVersion = rootProject.extra["androidMinSdkVersion"] as Int
val androidTargetSdkVersion = rootProject.extra["androidTargetSdkVersion"] as Int
val androidSourceCompatibility = rootProject.extra["androidSourceCompatibility"] as JavaVersion
val androidTargetCompatibility = rootProject.extra["androidTargetCompatibility"] as JavaVersion
val managerVersionCode = rootProject.extra["managerVersionCode"] as Int
val managerVersionName = rootProject.extra["managerVersionName"] as String

val isPrBuild = project.findProperty("IS_PR_BUILD")?.toString()?.toBoolean() ?: false
val defaultManagerPackageName = if (isPrBuild) "com.kick.mobile.pr" else "com.kick.mobile"
val defaultManagerName = if (isPrBuild) "TycoOn PR" else "Kick"
val managerPackageName = project.findProperty("KSU_PACKAGE_NAME")?.toString() ?: defaultManagerPackageName
val managerName = project.findProperty("KSU_NAME")?.toString() ?: defaultManagerName
val tycoonLicenseApiUrl = (project.findProperty("TYCOON_LICENSE_API_URL")?.toString()?.trim()?.takeIf { it.isNotBlank() }
    ?: System.getenv("TYCOON_LICENSE_API_URL")?.trim()?.takeIf { it.isNotBlank() }
    ?: "https://tycoon-su-license.createdbyjod.workers.dev").trimEnd('/')
val tycoonLicensePubKey = (project.findProperty("TYCOON_LICENSE_PUBKEY")?.toString()?.trim()?.takeIf { it.isNotBlank() }
    ?: System.getenv("TYCOON_LICENSE_PUBKEY")?.trim()?.takeIf { it.isNotBlank() }
    ?: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEZOLK0wK+744AadTbGiADnO1nRaJpMCmkEvC4bd8wDJ3NZCrthuyBcbaVj9abtVuZ9rsyktVWFTnq1c4muAhghA==")
val tycoonCertSha256 = (project.findProperty("TYCOON_CERT_SHA256")?.toString()?.trim()?.takeIf { it.isNotBlank() }
    ?: System.getenv("TYCOON_CERT_SHA256")?.trim()?.takeIf { it.isNotBlank() }
    ?: "").lowercase()

apksign {
    storeFileProperty = "KEYSTORE_FILE"
    storePasswordProperty = "KEYSTORE_PASSWORD"
    keyAliasProperty = "KEY_ALIAS"
    keyPasswordProperty = "KEY_PASSWORD"
}

protobuf {
    protoc {
        artifact = libs.protobuf.protoc.get().toString()
    }
    generateProtoTasks {
        ofNonTest().forEach { task ->
            task.builtins {
                id("java") {
                    option("lite")
                }
                id("kotlin") {
                    option("lite")
                }
            }
        }
    }
}

val baseCFlags = listOf(
    "-Wall", "-Qunused-arguments", "-fvisibility=hidden", "-fvisibility-inlines-hidden",
    "-fno-exceptions", "-fno-stack-protector", "-fomit-frame-pointer",
    "-Wno-builtin-macro-redefined", "-Wno-unused-value", "-D__FILE__=__FILE_NAME__"
)
val baseCppFlags = baseCFlags + "-fno-rtti"

android {
    namespace = "me.weishu.kernelsu"

    buildTypes {
        debug {
            externalNativeBuild {
                cmake {
                    arguments += listOf("-DCMAKE_CXX_FLAGS_DEBUG=-Og", "-DCMAKE_C_FLAGS_DEBUG=-Og")
                }
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            externalNativeBuild {
                cmake {
                    arguments += "-DDEBUG_SYMBOLS_PATH=${layout.buildDirectory.get().asFile.absolutePath}/symbols"
                    arguments += "-DCMAKE_BUILD_TYPE=Release"

                    val releaseFlags = listOf(
                        "-flto", "-ffunction-sections", "-fdata-sections", "-Wl,--gc-sections",
                        "-fno-unwind-tables", "-fno-asynchronous-unwind-tables", "-Wl,--exclude-libs,ALL"
                    )
                    val configFlags = listOf("-Oz", "-DNDEBUG").joinToString(" ")

                    cppFlags += releaseFlags
                    cFlags += releaseFlags

                    arguments += listOf(
                        "-DCMAKE_CXX_FLAGS_RELEASE=$configFlags",
                        "-DCMAKE_C_FLAGS_RELEASE=$configFlags",
                        "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--icf=all -s -Wl,--hash-style=sysv -Wl,-z,norelro"
                    )
                }
            }
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
        resValues = true
        compose = true
        prefab = true
    }

    packaging {
        dex {
            useLegacyPackaging = true
        }
        jniLibs {
            useLegacyPackaging = true
            excludes += "lib/*/libandroidx.graphics.path.so"
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    androidResources {
        generateLocaleConfig = true
    }
    compileSdk {
        version =
            release(androidCompileSdkVersion) {
                minorApiLevel = androidCompileSdkVersionMinor
            }
    }
    buildToolsVersion = androidBuildToolsVersion
    ndkVersion = androidCompileNdkVersion

    defaultConfig {
        minSdk = androidMinSdkVersion
        targetSdk = androidTargetSdkVersion
        versionCode = 37
        versionName = "37"
        applicationId = managerPackageName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "IS_PR_BUILD", isPrBuild.toString())
        buildConfigField("String", "LICENSE_API_URL", "\"$tycoonLicenseApiUrl\"")
        buildConfigField("String", "LICENSE_PUBLIC_KEY_B64", "\"$tycoonLicensePubKey\"")
        buildConfigField("String", "EXPECTED_CERT_SHA256", "\"$tycoonCertSha256\"")
        buildConfigField("String", "MANAGER_VERSION_DISPLAY", "\"37\"")

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=none"
                cFlags += baseCFlags + "-std=c2x"
                cppFlags += baseCppFlags + "-std=c++2b"
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64", "riscv64")
        }
    }

    flavorDimensions += "variant"
    productFlavors {
        create("twitch") {
            manifestPlaceholders["managerIcon"] = "@drawable/ic_app_twitch"
            dimension = "variant"
            applicationId = "tv.twitch.android.app"
            versionCode = 37
            versionName = "37"
            resValue("string", "app_name", "Twitch")
            resValue("string", "brand_name", "Twitch")
            resValue("string", "app_name_official", "Twitch")
            buildConfigField("String", "MANAGER_VARIANT_ID", "\"twitch\"")
            buildConfigField("String", "MANAGER_DISPLAY_NAME", "\"Twitch\"")
            buildConfigField("String", "TARGET_PACKAGE", "\"tv.twitch.android.app\"")
            buildConfigField("String", "TARGET_APP_NAME", "\"Twitch\"")
        }
        create("chunqiu") {
            manifestPlaceholders["managerIcon"] = "@drawable/ic_app_chunqiu"
            dimension = "variant"
            applicationId = "com.chunqiunativecheck"
            versionCode = 37
            versionName = "37"
            resValue("string", "app_name", "Chunqiu Native Check")
            resValue("string", "brand_name", "Chunqiu Native Check")
            resValue("string", "app_name_official", "Chunqiu Native Check")
            buildConfigField("String", "MANAGER_VARIANT_ID", "\"chunqiu\"")
            buildConfigField("String", "MANAGER_DISPLAY_NAME", "\"Chunqiu Native Check\"")
            buildConfigField("String", "TARGET_PACKAGE", "\"com.chunqiunativecheck\"")
            buildConfigField("String", "TARGET_APP_NAME", "\"Chunqiu Native Check\"")
        }
        create("netmirror") {
            manifestPlaceholders["managerIcon"] = "@drawable/ic_app_netmirror"
            dimension = "variant"
            applicationId = "app.netmirror.nmv2"
            versionCode = 37
            versionName = "37"
            resValue("string", "app_name", "NetMirror")
            resValue("string", "brand_name", "NetMirror")
            resValue("string", "app_name_official", "NetMirror")
            buildConfigField("String", "MANAGER_VARIANT_ID", "\"netmirror\"")
            buildConfigField("String", "MANAGER_DISPLAY_NAME", "\"NetMirror\"")
            buildConfigField("String", "TARGET_PACKAGE", "\"app.netmirror.nmv2\"")
            buildConfigField("String", "TARGET_APP_NAME", "\"NetMirror\"")
        }
        create("reddit") {
            manifestPlaceholders["managerIcon"] = "@drawable/ic_app_reddit"
            dimension = "variant"
            applicationId = "com.reddit.frontpage"
            versionCode = 37
            versionName = "37"
            resValue("string", "app_name", "Reddit")
            resValue("string", "brand_name", "Reddit")
            resValue("string", "app_name_official", "Reddit")
            buildConfigField("String", "MANAGER_VARIANT_ID", "\"reddit\"")
            buildConfigField("String", "MANAGER_DISPLAY_NAME", "\"Reddit\"")
            buildConfigField("String", "TARGET_PACKAGE", "\"com.reddit.frontpage\"")
            buildConfigField("String", "TARGET_APP_NAME", "\"Reddit\"")
        }
        create("kick") {
            manifestPlaceholders["managerIcon"] = "@drawable/ic_app_kick_stream"
            dimension = "variant"
            applicationId = "com.kick.streaming"
            versionCode = 37
            versionName = "37"
            resValue("string", "app_name", "Kick-Go Live")
            resValue("string", "brand_name", "Kick-Go Live")
            resValue("string", "app_name_official", "Kick-Go Live")
            buildConfigField("String", "MANAGER_VARIANT_ID", "\"kick\"")
            buildConfigField("String", "MANAGER_DISPLAY_NAME", "\"Kick-Go Live\"")
            buildConfigField("String", "TARGET_PACKAGE", "\"com.kick.streaming\"")
            buildConfigField("String", "TARGET_APP_NAME", "\"Kick\"")
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = androidSourceCompatibility
        targetCompatibility = androidTargetCompatibility
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) {
        it.packaging.resources.excludes.addAll(listOf("META-INF/*.version", "kotlin/**", "**.bin"))
    }
}

base {
    archivesName.set(
        "${managerName.replace(" ", "_")}_${managerVersionName}_${managerVersionCode}"
    )
}

tasks.register<Copy>("mergeScripts") {
    into("${project.projectDir}/src/main/resources/META-INF/com/google/android")
    from(rootProject.file("scripts/update_binary.sh")) {
        rename { "update-binary" }
    }
    from(rootProject.file("scripts/updater_script.sh")) {
        rename { "updater-script" }
    }
}

tasks.named("preBuild") {
    dependsOn("mergeScripts")
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.concurrent.futures)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigationevent.compose)

    implementation(libs.com.github.topjohnwu.libsu.core)
    implementation(libs.com.github.topjohnwu.libsu.service)
    implementation(libs.com.github.topjohnwu.libsu.io)

    implementation(libs.dev.rikka.rikkax.parcelablelist)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.commonmark.ext.task.list.items)
    implementation(libs.syntaxmp.tokenizer)
    implementation(libs.jsoup)

    implementation(libs.androidx.webkit)

    implementation(libs.lsposed.cxx)

    implementation(libs.hiddenapibypass)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.glass)

    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)

    implementation(libs.material.color.utilities)

    implementation(libs.appiconloader)

    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.protobuf.kotlin.lite)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}
