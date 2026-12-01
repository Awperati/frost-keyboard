import com.android.build.api.variant.ApplicationVariant
import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("plugin.serialization") version "2.4.0"
    kotlin("plugin.compose") version "2.4.0"
}

val releaseSigningFile = File(System.getProperty("user.home"), ".config/frost-keyboard/signing.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use { load(it) }
}
// storeFile may be absolute, start with ~/, or be relative to the properties file's folder
val releaseStoreFile: File? = releaseSigning.getProperty("storeFile")?.let {
    val path = if (it.startsWith("~/")) System.getProperty("user.home") + it.substring(1) else it
    releaseSigningFile.parentFile.resolve(path)
}
// null when release signing can be used. Never contains a property value.
val releaseSigningProblem: String? = if (!releaseSigningFile.isFile) {
    "signing.properties missing: expected $releaseSigningFile"
} else {
    val missing = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .filter { releaseSigning.getProperty(it).isNullOrEmpty() }
    when {
        missing.isNotEmpty() -> "signing.properties incomplete: $releaseSigningFile lacks ${missing.joinToString()}"
        releaseStoreFile?.isFile != true -> "signing.properties: the storeFile it names does not exist"
        else -> null
    }
}

android {
    compileSdk = 37

    defaultConfig {
        applicationId = "app.frosttech.keyboard"
        minSdk = 21
        targetSdk = 37
        versionCode = 4204
        versionName = "4.2.3"
        ndk {
            abiFilters.clear()
            // per build type below: release = arm64-v8a (the Pixel 8), debug = arm64-v8a + x86_64 (the test emulator)
        }
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }

    // Release signing comes from a file OUTSIDE the repository (keys: storeFile, storePassword, keyAlias, keyPassword).
    // If it is missing or incomplete there is no release signing config, and the check at the end of this file stops the build.
    signingConfigs {
        if (releaseSigningProblem == null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") // never the debug key
            isMinifyEnabled = true
            isShrinkResources = true
            ndk { abiFilters.add("arm64-v8a") } // the phone only
            isDebuggable = false
            isJniDebuggable = false
        }
        create("nouserlib") { // same as release, but does not allow the user to provide a library
            isMinifyEnabled = true
            isShrinkResources = false
            isDebuggable = false
            isJniDebuggable = false
        }
        debug {
            ndk { abiFilters.addAll(listOf("arm64-v8a", "x86_64")) }
            // "normal" debug has minify for smaller APK to fit the GitHub 25 MB limit when zipped
            // and for better performance in case users want to install a debug APK
            isMinifyEnabled = true
            isJniDebuggable = false
            applicationIdSuffix = ".debug"
        }
        create("runTests") { // build variant for running tests on CI that skips tests known to fail
            isMinifyEnabled = false
            isJniDebuggable = false
        }
        create("debugNoMinify") { // for faster builds in IDE
            isDebuggable = true
            isMinifyEnabled = false
            isJniDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            isDefault = true
        }

        androidComponents.onVariants { variant: ApplicationVariant ->
            if (variant.buildType == "debug") {
                // got a little too big for GitHub after some dependency upgrades, so we remove the largest dictionary
                variant.androidResources.ignoreAssetsPatterns = listOf("main_ro.dict")
                variant.proguardFiles = emptyList()
                //noinspection ProguardAndroidTxtUsage we intentionally use the "normal" file here
                variant.proguardFiles.add(project.layout.buildDirectory.file(project.buildFile.parent + "/dontoptimize.pro"))
                variant.proguardFiles.add(project.layout.buildDirectory.file(project.buildFile.parent + "/proguard-rules.pro"))
            }
            variant.outputs.forEach { output ->
                if (output is com.android.build.api.variant.impl.VariantOutputImpl) {
                    output.outputFileName = if (variant.buildType == "release") "FrostKeyboard-${defaultConfig.versionName}.apk"
                        else "FrostKeyboard_${defaultConfig.versionName}-${variant.buildType}.apk"
                }
            }
        }
    }

    androidResources {
        localeFilters += listOf("en") // English only at launch: no translated strings for other languages
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }

    externalNativeBuild {
        ndkBuild {
            path = File("src/main/jni/Android.mk")
        }
    }
    ndkVersion = "28.0.13004108"

    packaging {
        jniLibs {
            // shrinks APK by 3 MB, zipped size unchanged
            useLegacyPackaging = true
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // see https://github.com/HeliBorg/HeliBoard/issues/477
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = "helium314.keyboard.latin"
    lint {
        abortOnError = true
    }
}

dependencies {
    // androidx
    implementation("androidx.core:core-ktx:1.17.0") // 1.18.0 requires minSdk 23
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.autofill:autofill:1.3.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")

    // kotlin
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    // compose
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(platform("androidx.compose:compose-bom:2025.11.01")) // newer requires minSdk 23
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    "debugNoMinifyImplementation"("androidx.compose.ui:ui-tooling")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("sh.calvin.reorderable:reorderable:3.1.0") // for easier re-ordering
    implementation("com.github.skydoves:colorpicker-compose:1.1.3") // for user-defined colors, newer requires minSdk 23

    // test
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit")
    testImplementation("org.mockito:mockito-core:5.23.0")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:runner:1.7.0")
    testImplementation("androidx.test:core:1.7.0")
}

// Stop before any work when a release APK or bundle is asked for without a usable release key (it would otherwise come out unsigned).
// Debug builds and unit tests are not affected.
val releasePackageTasks = setOf("${project.path}:packageRelease", "${project.path}:packageReleaseBundle")
val releaseSigningError = releaseSigningProblem
gradle.taskGraph.whenReady {
    if (releaseSigningError != null && allTasks.any { it.path in releasePackageTasks }) {
        throw GradleException("Release build refused, $releaseSigningError. The debug key is never used for a release.")
    }
}
