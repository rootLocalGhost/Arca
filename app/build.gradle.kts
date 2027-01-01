import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

// Single source of truth for versioning (root version.properties).
// versionCode is monotonically derived from SemVer so it can never be forgotten on release.
val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val versionOverride = (project.findProperty("versionName") as String?)
    ?: System.getenv("ARCA_VERSION_NAME")
val semverParts = if (!versionOverride.isNullOrBlank()) {
    versionOverride.removePrefix("v").split(".")
} else {
    listOf(
        versionProps.getProperty("VERSION_MAJOR", "1"),
        versionProps.getProperty("VERSION_MINOR", "0"),
        versionProps.getProperty("VERSION_PATCH", "0")
    )
}
val vMajor = semverParts.getOrNull(0)?.toIntOrNull() ?: 1
val vMinor = semverParts.getOrNull(1)?.toIntOrNull() ?: 0
val vPatch = semverParts.getOrNull(2)?.toIntOrNull() ?: 0
val vSuffix = if (!versionOverride.isNullOrBlank()) {
    val dash = versionOverride.indexOf('-')
    if (dash >= 0) versionOverride.substring(dash) else ""
} else {
    versionProps.getProperty("VERSION_SUFFIX", "")
}
val vCodeOffset = versionProps.getProperty("VERSION_CODE_OFFSET", "0").toIntOrNull() ?: 0
val computedVersionName = "$vMajor.$vMinor.$vPatch$vSuffix"
val computedVersionCode = vMajor * 10000 + vMinor * 100 + vPatch + vCodeOffset

android {
    namespace = "com.arca.expressive"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    ndkVersion = "28.0.13004108"

    defaultConfig {
        applicationId = "com.arca.expressive"
        minSdk = 29
        targetSdk = 36
        versionCode = computedVersionCode
        versionName = computedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            val storePath = System.getenv("ANDROID_KEYSTORE_PATH")
                ?: project.findProperty("android.injected.signing.store.file")?.toString()
            if (!storePath.isNullOrBlank() && file(storePath).exists()) {
                storeFile = file(storePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                    ?: project.findProperty("android.injected.signing.store.password")?.toString()
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                    ?: project.findProperty("android.injected.signing.key.alias")?.toString()
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
                    ?: project.findProperty("android.injected.signing.key.password")?.toString()
            }
        }
    }

    buildTypes {
        release {
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
            freeCompilerArgs.addAll(
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
                "-opt-in=androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
            )
        }
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Mandatory 16 KB page-size alignment compatible packaging (extractNativeLibs = false)
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    sourceSets {
        getByName("main") {
            jniLibs.directories += "src/main/jniLibs"
        }
    }
}

val cargoBuildRelease = tasks.register<Exec>("cargoBuildRelease") {
    group = "rust"
    description = "Compile rust-core cdylib with 16 KB ELF page alignment via cargo-ndk"
    workingDir = file("${rootProject.projectDir}/rust-core")
    val jniOut = file("${projectDir}/src/main/jniLibs").absolutePath
    val ndkDir = android.ndkPath
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a",
        "-t", "x86_64",
        "--platform", "29",
        "-o", jniOut,
        "build", "--release"
    )
    environment("RUSTFLAGS", "-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-lc++_static -C link-arg=-lc++abi")
    if (!ndkDir.isNullOrBlank()) {
        environment("ANDROID_NDK_HOME", ndkDir)
    }
    onlyIf {
        file("${rootProject.projectDir}/rust-core/Cargo.toml").exists()
    }
}

val syncChangelogAsset = tasks.register<Copy>("syncChangelogAsset") {
    group = "arca"
    description = "Sync root CHANGELOG.md into app assets for the in-app What's New & Changelog viewer"
    from("${rootProject.projectDir}/CHANGELOG.md")
    into("${projectDir}/src/main/assets")
}

val verifyVersionSync = tasks.register("verifyVersionSync") {
    group = "verification"
    description = "Verify version.properties matches the latest release entry in CHANGELOG.md"
    doLast {
        val changelogFile = file("${rootProject.projectDir}/CHANGELOG.md")
        if (!changelogFile.exists()) return@doLast
        val latestMatch = Regex("""(?m)^##\s+\[([^\]]+)]""").find(changelogFile.readText())
            ?: throw GradleException("No release header (## [x.y.z]) found in CHANGELOG.md")
        val changelogVersion = latestMatch.groupValues[1].trim()
        if (changelogVersion != computedVersionName) {
            throw GradleException(
                "Version mismatch! version.properties / override is '$computedVersionName' " +
                    "(versionCode $computedVersionCode), but latest CHANGELOG.md entry is '$changelogVersion'. " +
                    "Update both before releasing."
            )
        }
        logger.lifecycle("Version verified: v$computedVersionName (versionCode $computedVersionCode)")
    }
}

tasks.named("preBuild") {
    dependsOn(syncChangelogAsset)
    if (project.findProperty("buildRust")?.toString()?.toBoolean() != false &&
        System.getenv("SKIP_CARGO_BUILD") != "true"
    ) {
        dependsOn(cargoBuildRelease)
    }
}

tasks.named("check") {
    dependsOn(verifyVersionSync)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.ui.text.google.fonts)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.window)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
