import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// The app's version. A release build is told it on the command line (-PversionName, -PversionCode:
// the central release workflow computes both). Any other build reads version.properties, the
// repository's canonical version, so a local build is never "0.0.0.0".
val versionFile = Properties().apply {
    rootProject.file("version.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
fun versionPart(name: String): Int = versionFile.getProperty(name)?.trim()?.toIntOrNull() ?: 0
val appVersionName: String = (findProperty("versionName") as String?)?.takeIf { it.isNotBlank() }
    ?: listOf("versionMajor", "versionMinor", "versionPatch", "versionBuild").joinToString(".") { versionPart(it).toString() }
// Without an explicit code: major, minor and patch packed two digits each, then the build number in
// the last three digits (MMmmPPBBB, e.g. 0.9.5.1 -> 905001), so a higher version always has a higher
// code. Each part is clamped to its width so an out-of-range part can never spill into its neighbour.
// Never below 1, which Android requires. Releases do not use this: the central release workflow
// passes -PversionCode (the last one is the versionCode line of version.properties), so those codes are unchanged.
val appVersionCode: Int = (findProperty("versionCode") as String?)?.toIntOrNull()
    ?: maxOf(
        1,
        ((versionPart("versionMajor").coerceIn(0, 99) * 100 + versionPart("versionMinor").coerceIn(0, 99)) * 100 +
            versionPart("versionPatch").coerceIn(0, 99)) * 1000 + versionPart("versionBuild").coerceIn(0, 999),
    )

// The central closed-alpha Play profile opts into R8 and Play-specific update behavior.
val playRelease = providers.gradleProperty("stencilPlayRelease").orNull == "true"

android {
    namespace = "com.hereliesaz.stencil_artist"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.hereliesaz.stencil_artist"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
        // "Own one app, get the other": the code server (GraffitiXR's server/promo-codes/README.md) and the
        // Google Cloud project linked for Play Integrity. Both are public values. Blank hides the offer.
        buildConfigField("String", "PROMO_SERVER_URL", "\"${findProperty("PROMO_SERVER_URL") ?: ""}\"")
        buildConfigField("long", "PROMO_CLOUD_PROJECT", "${(findProperty("PROMO_CLOUD_PROJECT") as String?)?.toLongOrNull() ?: 0L}L")
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "PLAY_RELEASE", "false")
        }
        release {
            // The central Play publisher requires a real R8 mapping; GitHub APKs stay as before.
            isMinifyEnabled = playRelease
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "PLAY_RELEASE", playRelease.toString())
            // ONNX Runtime ships a native library per CPU type, tens of megabytes each. Phones are
            // ARM; the x86 builds only serve emulators, which the debug build still covers.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The models live once, at the repository root, and are packaged from there. Stored
    // uncompressed: ONNX weights do not compress, and reading an asset is faster without inflating.
    // The root `stageModels` task copies models/ with paints.tsv (the owner cleared its licence; see
    // models/paints.NOTICE.txt) unless -PpaintsLicenceCleared=false. It must finish before assets are merged.
    sourceSets["main"].assets.directories.add(rootProject.layout.buildDirectory.dir("staged-models").get().asFile.path)
    // Licence texts that must travel with the APK (assets/licenses/); see stageAndroidLicences below.
    sourceSets["main"].assets.directories.add(layout.buildDirectory.dir("staged-licences").get().asFile.path)
    androidResources {
        noCompress += "onnx"
    }
}

// ONNX Runtime (MIT) ships no notice of its own in the APK, and the Azrienoch font is OFL 1.1.
val stageAndroidLicences by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.file("docs/OnnxRuntime-MIT.txt"))
    from(rootProject.layout.projectDirectory.file("docs/Azrienoch-OFL.txt"))
    into(layout.buildDirectory.dir("staged-licences/licenses"))
}

tasks.configureEach {
    if (name == "preBuild" || (name.startsWith("merge") && name.endsWith("Assets")) || name.contains("Lint", ignoreCase = true)) {
        dependsOn(":stageModels", stageAndroidLicences)
    }
}

dependencies {
    implementation("com.github.HereLiesAz.AzNavRail:aznavrail-updates:12.5")
    // Asks Google Play whether it has a newer build than this one.
    implementation("com.google.android.play:app-update:2.1.0")
    implementation(project(":composeApp"))
    implementation(libs.androidx.activity.compose)
}
