import java.util.Properties
import org.gradle.api.tasks.testing.Test
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    jacoco
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")

if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val targetArchitecture = providers.gradleProperty("cinevaultArch").orElse("arm64").get()
val targetAbis = when (targetArchitecture) {
    "arm64" -> setOf("arm64-v8a")
    "arm32" -> setOf("armeabi-v7a")
    "universal" -> setOf("arm64-v8a", "armeabi-v7a")
    else -> error("cinevaultArch must be arm64, arm32 or universal")
}

android {
    namespace = "com.sole.cinevault"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sole.cinevault"
        minSdk = 24
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // CI passes its run number so every release build is a newer version for Android.
        versionCode = System.getenv("CINEVAULT_BUILD_NUMBER")?.toIntOrNull() ?: 2
        versionName = "2.0"
        val sourceSha = System.getenv("GITHUB_SHA")?.takeIf { it.matches(Regex("[0-9a-f]{40}")) }
            ?: providers.exec { commandLine("git", "rev-parse", "HEAD"); isIgnoreExitValue = true }
                .standardOutput.asText.get().trim().ifEmpty { "local" }
        buildConfigField("String", "BUILD_SHA", "\"$sourceSha\"")
        val channel = when {
            System.getenv("CINEVAULT_PRIVATE_TEST") == "true" -> "Private test"
            System.getenv("GITHUB_REF_NAME")?.startsWith("test/") == true -> "Private test"
            System.getenv("GITHUB_WORKFLOW") == "Build & Release CineVault APK" -> "Production"
            System.getenv("GITHUB_ACTIONS") == "true" -> "CI"
            else -> "Local"
        }
        buildConfigField("String", "BUILD_CHANNEL", "\"$channel\"")
        val traktId = localProperties.getProperty("TRAKT_CLIENT_ID", "").takeIf { it.matches(Regex("[a-zA-Z0-9_-]{16,128}")) }.orEmpty()
        buildConfigField("String", "TRAKT_CLIENT_ID", "\"$traktId\"")
        val traktRedirect = localProperties.getProperty("TRAKT_REDIRECT", "").takeIf { it.matches(Regex("https://[a-zA-Z0-9.-]+/[a-zA-Z0-9_./-]*")) }.orEmpty()
        buildConfigField("String", "TRAKT_REDIRECT", "\"$traktRedirect\"")

        buildConfigField("String", "TMDB_TOKEN", "\"${localProperties.getProperty("TMDB_TOKEN", "")}\"")
        buildConfigField("String", "OMDB_API_KEY", "\"${localProperties.getProperty("OMDB_API_KEY", "")}\"")
        buildConfigField("String", "FANART_API_KEY", "\"${localProperties.getProperty("FANART_API_KEY", "")}\"")
        buildConfigField("String", "OPENSUB_API_KEY", "\"${localProperties.getProperty("OPENSUB_API_KEY", "")}\"")
        buildConfigField("String", "SUBDL_API_KEY", "\"${localProperties.getProperty("SUBDL_API_KEY", "")}\"")

        ndk {
            abiFilters.addAll(targetAbis)
        }
    }

    signingConfigs {
        create("release") {
            val ksFile = rootProject.file("cinevault-release.jks")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: localProperties.getProperty("KEYSTORE_PASSWORD", "")
                keyAlias = System.getenv("KEY_ALIAS") ?: localProperties.getProperty("KEY_ALIAS", "")
                keyPassword = System.getenv("KEY_PASSWORD") ?: localProperties.getProperty("KEY_PASSWORD", "")
            }
        }
    }

    // Optional native FFmpeg container integration. Supply an Android arm64
    // FFmpeg SDK yourself; normal CI and APK builds remain unchanged.
    val ffmpegRoot = providers.gradleProperty("cinevaultFfmpegRoot")
        .orNull
        ?.takeIf { it.isNotBlank() }
    if (ffmpegRoot != null) {
        require(targetArchitecture == "arm64") { "Experimental container SDK requires ARM64" }
        // The CMake imported .so files are linked, but Android packaging must
        // also receive their runtime dependencies. Stage the SDK libraries as
        // native JNI libs for this opt-in build only.
        val ffmpegNativeLibs = file("$ffmpegRoot/lib")
        val ffmpegRequired = listOf("libavformat.so", "libavcodec.so", "libavutil.so")
        ffmpegRequired.forEach { library ->
            require(file("$ffmpegRoot/lib/$library").isFile) {
                "Missing FFmpeg native runtime dependency: $library"
            }
        }
        sourceSets.getByName("main").jniLibs.srcDir(
            file("$buildDir/generated/ffmpegJniLibs")
        )
        val stageFfmpegRuntime by tasks.registering(Copy::class) {
            from(ffmpegNativeLibs) {
                include("libav*.so", "libsw*.so")
            }
            into(layout.buildDirectory.dir("generated/ffmpegJniLibs/arm64-v8a"))
        }
        tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }
            .configureEach { dependsOn(stageFfmpegRuntime) }
        require(file("$ffmpegRoot/include/libavformat/avformat.h").isFile) {
            "cinevaultFfmpegRoot must contain include/libavformat/avformat.h"
        }
        require(file("$ffmpegRoot/lib/libavformat.so").isFile &&
                file("$ffmpegRoot/lib/libavutil.so").isFile &&
                file("$ffmpegRoot/lib/libavcodec.so").isFile) {
            "cinevaultFfmpegRoot must contain lib/libavformat.so and lib/libavutil.so"
        }
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
        defaultConfig {
            externalNativeBuild {
                cmake {
                    arguments += "-DFFMPEG_ROOT=$ffmpegRoot"
                }
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ksFile = rootProject.file("cinevault-release.jks")
            if (ksFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        noCompress += "onnx"
    }

    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")

    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")

    val media3Version = "1.9.0"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    // Picture enhancement: GPU video effects (GlEffect / setVideoEffects).
    implementation("androidx.media3:media3-effect:$media3Version")
    // B12-17 (owner approved 26 Dec): file inspection without a player. Brings no new library:
    // its own dependencies (exoplayer, effect, concurrent-futures) were already in the app.
    implementation("androidx.media3:media3-inspector:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-cast:$media3Version")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    // D16-R2-S10B: permission-free system QR scanner for CineVault Nearby invites.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.zxing:core:3.5.3") // D16-R2-S10D host-side Nearby invite QR

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")
    implementation("com.hierynomus:sshj:0.40.0")

    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")

    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    implementation("androidx.browser:browser:1.10.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")

    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

val jacocoTestReport by tasks.registering(JacocoReport::class) {
    dependsOn("testDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }

    val coverageExclusions = listOf(
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*",
        "**/*_Factory.*",
        "**/*_Impl.*",
        "**/*Dao_Impl.*",
        "**/*Database_Impl.*",
    )

    classDirectories.setFrom(
        files(
            // AGP 9 built-in Kotlin and Java compiler outputs.
            fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) {
                exclude(coverageExclusions)
            },
            fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
                exclude(coverageExclusions)
            },
            fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) {
                exclude(coverageExclusions)
            },
            fileTree(layout.buildDirectory.dir("intermediates/javac/debug/classes")) {
                exclude(coverageExclusions)
            },
        ),
    )
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin"))
    doLast {
        val xml = reports.xml.outputLocation.get().asFile.readText()
        val lines = Regex("""<counter type="LINE" missed="(\d+)" covered="(\d+)"/>""")
            .findAll(xml).lastOrNull() ?: error("JaCoCo report contains no line counters")
        val (missed, covered) = lines.destructured
        logger.lifecycle("JaCoCo line coverage: $covered of ${missed.toLong() + covered.toLong()}")
    }
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include("jacoco/testDebugUnitTest.exec")
            include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        },
    )
}

tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") finalizedBy(jacocoTestReport)
}
