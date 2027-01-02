import java.security.MessageDigest
import java.util.Properties
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Private fonts are opt-in; public CI and releases never see their binaries.
val privateBrandFonts = providers.gradleProperty("privateBrandFonts").map { it == "true" }.orElse(false)
val privateBrandDirectory = rootProject.layout.projectDirectory.dir("private-branding")
if (privateBrandFonts.get()) {
    listOf("font/prodes_stencil.ttf", "font/cavier.ttf").forEach { relativePath ->
        require(privateBrandDirectory.file(relativePath).asFile.isFile) {
            "Missing private-branding/$relativePath; see README.md for local font setup."
        }
    }
}

// The version About shows: what a release build is told (-PversionName), else version.properties, as in
// :androidApp and :desktopApp.
val generateAppVersion by tasks.registering {
    val properties = providers.fileContents(rootProject.layout.projectDirectory.file("version.properties")).asText
    val version = providers.gradleProperty("versionName").filter { it.isNotBlank() }.orElse(properties.map { text ->
        val file = Properties().apply { load(text.reader()) }
        listOf("versionMajor", "versionMinor", "versionPatch", "versionBuild")
            .joinToString(".") { file.getProperty(it)?.trim() ?: "0" }
    })
    inputs.property("version", version)
    val output = layout.buildDirectory.dir("generated/appVersion")
    outputs.dir(output)
    doLast {
        output.get().file("AppVersion.kt").asFile.writeText(
            "package com.hereliesaz.stencilartist.app\n\ninternal const val APP_VERSION = \"${version.get()}\"\n")
    }
}

kotlin {
    androidLibrary {
        namespace = "com.hereliesaz.stencilartist.app"
        compileSdk = libs.versions.androidCompileSdk.get().toInt()
        minSdk = libs.versions.androidMinSdk.get().toInt()
        // Without this the library plugin leaves composeResources out of the APK, and the first
        // imageResource/painterResource call throws "Missing resource" on a device.
        androidResources { enable = true }
        // JVM host tests of common code (androidHostTest + commonTest): export limits, ZIP, state, workspace codec.
        withHostTest { }
    }

    // The desktop app (Windows, macOS, Linux): plain JVM with Compose Desktop. The packaged installers
    // are built by :desktopApp; this target holds the platform code, like androidMain and wasmJsMain.
    jvm("desktop")

    wasmJs {
        outputModuleName = "stencil-artist"
        browser {
            commonWebpackConfig {
                outputFileName = "stencil-artist.js"
            }
            // Common tests run on the JVM host test; the browser/Karma runner is not needed (or available) in CI.
            testTask { enabled = false }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppVersion)
            kotlin.srcDir(if (privateBrandFonts.get()) "src/privateBranding/kotlin" else "src/publicBranding/kotlin")
        }
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(compose.components.resources)
            implementation(libs.compose.material3)
            implementation(libs.kotlinx.coroutines.core)
            implementation("com.github.HereLiesAz.convey:convey:0.8.16")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.onnxruntime.android)
            // The barcode scanner: CameraX shows and feeds the camera, ML Kit's bundled model (not the
            // Play services one, which downloads its model) reads barcodes on the device, offline.
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.mlkit.barcode.scanning)
            // Proves a Play purchase to the "own one, get the other" code server.
            implementation(libs.play.integrity)
            implementation(libs.play.review)
        }
        getByName("desktopMain").dependencies {
            implementation(compose.desktop.currentOs)
            // ONNX Runtime for the JVM (MIT): the subject and depth models, as on Android.
            implementation(libs.onnxruntime.jvm)
        }
        wasmJsMain.dependencies {
            // Not imported by the Kotlin code, so webpack leaves it out of the bundle. It is here so
            // the package is installed and `copyOnnxRuntimeWeb` below has files to copy.
            implementation(npm("onnxruntime-web", libs.versions.onnxruntime.get()))
            // Likewise for the barcode reader's fallback decoder: see `copyZxingWasm`.
            implementation(npm("zxing-wasm", libs.versions.zxingWasm.get()))
        }
    }
}

// Compose customDirectory replaces the normal resource directory, so private builds
// stage the original resources as well as exactly the two permitted font inputs.
val stagePrivateBrandResources by tasks.registering(Sync::class) {
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(privateBrandDirectory) {
        include("font/prodes_stencil.ttf", "font/cavier.ttf")
    }
    into(layout.buildDirectory.dir("generated/privateBrandResources"))
}

// Shared Compose resources include the original paint photographs; private fonts are opt-in.
compose.resources {
    publicResClass = true
    packageOfResClass = "com.hereliesaz.stencilartist.app.generated.resources"
    if (privateBrandFonts.get()) {
        customDirectory(
            sourceSetName = "commonMain",
            directoryProvider = stagePrivateBrandResources.map { layout.buildDirectory.dir("generated/privateBrandResources").get() },
        )
    }
}

// --- Models and the web ONNX runtime, as static files of the web build -----------------------------

// ONNX Runtime Web is loaded with a script tag the first time a model is needed (see
// Inference.wasmJs.kt), not bundled: its WebAssembly binary is larger than the whole app, and a
// session that never removes a background should not download it. Only the plain-WASM build is
// copied; it is what runs on any host, GitHub Pages included.
val copyOnnxRuntimeWeb by tasks.registering(Copy::class) {
    dependsOn(rootProject.tasks.named("kotlinWasmNpmInstall"))
    from(rootProject.layout.buildDirectory.dir("wasm/node_modules/onnxruntime-web/dist")) {
        include("ort.wasm.min.js", "ort-wasm-simd-threaded.mjs", "ort-wasm-simd-threaded.wasm")
    }
    into(layout.buildDirectory.dir("webStatic/ort"))
}

// zxing-wasm (MIT) reads barcodes where the browser has no BarcodeDetector (iPhone Safari, Firefox,
// desktop Chrome on Windows and Linux). Like ONNX Runtime Web it is loaded with a script tag the first
// time a can is scanned (scanner.js), not bundled. Only the reader build is copied, as plain files:
// its classic-script JavaScript (13 kB gzipped), its WebAssembly (411 kB gzipped) and its licence.
val copyZxingWasm by tasks.registering(Copy::class) {
    dependsOn(rootProject.tasks.named("kotlinWasmNpmInstall"))
    val zxing = rootProject.layout.buildDirectory.dir("wasm/node_modules/zxing-wasm")
    from(zxing.map { it.file("dist/iife/reader/index.js") }) { rename { "zxing_reader.js" } }
    from(zxing.map { it.file("dist/reader/zxing_reader.wasm") })
    from(zxing.map { it.file("LICENSE") })
    into(layout.buildDirectory.dir("webStatic/zxing"))
}

// Generate the PWA and Apple launchers from the same artwork Android uses.
val launcherArtwork = rootProject.layout.projectDirectory.file("androidApp/src/main/res/drawable-nodpi/stencil_brand.jpg")
val brandWebIcons = layout.buildDirectory.dir("generated/brandWebIcons")
val generateBrandWebIcons by tasks.registering {
    inputs.file(launcherArtwork)
    outputs.dir(brandWebIcons)
    doLast {
        val source = requireNotNull(ImageIO.read(launcherArtwork.asFile))
        require(source.width == source.height) { "Launcher artwork must be square" }
        val icons = brandWebIcons.get().asFile.resolve("icons").apply { mkdirs() }
        listOf(
            Triple("icon-192.png", 192, false),
            Triple("icon-512.png", 512, false),
            Triple("icon-maskable-512.png", 512, true),
            Triple("apple-touch-icon.png", 180, false),
        ).forEach { (name, size, maskable) ->
            val bitmap = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
            val graphics = bitmap.createGraphics()
            try {
                graphics.color = Color(0x416770)
                graphics.fillRect(0, 0, size, size)
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                val edge = if (maskable) size * 3 / 4 else size
                val offset = (size - edge) / 2
                graphics.drawImage(source, offset, offset, edge, edge, null)
            } finally {
                graphics.dispose()
            }
            check(ImageIO.write(bitmap, "png", icons.resolve(name))) { "PNG writer unavailable" }
        }
    }
}

// The desktop build reads the same models/ folder from its classpath (models/u2netp.onnx, models/paints.tsv),
// staged by the root `stageModels` task so -PpaintsLicenceCleared=false leaves the catalogue out here too.
tasks.named<ProcessResources>("desktopProcessResources") {
    from(rootProject.layout.buildDirectory.dir("staged-models")) { into("models") }
    from(rootProject.layout.projectDirectory.file("docs/OnnxRuntime-MIT.txt")) { into("licenses") }
    from(rootProject.layout.projectDirectory.file("docs/Azrienoch-OFL.txt")) { into("licenses") }
    from(rootProject.layout.projectDirectory.file("docs/Skia-BSD-3.txt")) { into("licenses") }
    dependsOn(rootProject.tasks.named("stageModels"))
}

// Licences that travel with the web build: the Azrienoch font (SIL OFL 1.1, bundled as a Compose
// resource), ONNX Runtime Web (MIT; the npm package ships no licence file, so docs/OnnxRuntime-MIT.txt
// carries the text) and Skia (BSD 3-Clause, inside Skiko) ship in licenses/.

// The service worker's cache version is a hash of every heavy file the build ships, so replacing a
// model, the ONNX runtime, the zxing reader or the paint catalogue under the same name can never be
// served from an old cache, and nobody has to remember to bump a number (see sw.js).
val serviceWorkerVersion by tasks.registering {
    val staged = rootProject.tasks.named("stageModels")
    dependsOn(staged, copyOnnxRuntimeWeb, copyZxingWasm)
    val heavyFiles = files(
        rootProject.layout.buildDirectory.dir("staged-models"),
        copyOnnxRuntimeWeb.map { it.destinationDir },
        copyZxingWasm.map { it.destinationDir },
        layout.projectDirectory.file("src/wasmJsMain/resources/sw.js"),
    )
    inputs.files(heavyFiles)
    val output = layout.buildDirectory.file("generated/sw-version.txt")
    outputs.file(output)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256")
        heavyFiles.asFileTree.files.sortedBy { it.invariantSeparatorsPath }.forEach { file ->
            digest.update(file.name.toByteArray())
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
        }
        output.get().asFile.apply { parentFile.mkdirs() }.writeText(digest.digest().joinToString("") { "%02x".format(it) }.take(16))
    }
}

tasks.named<ProcessResources>("wasmJsProcessResources") {
    from(generateBrandWebIcons)
    from(copyOnnxRuntimeWeb) { into("ort") }
    from(rootProject.layout.projectDirectory.file("docs/OnnxRuntime-MIT.txt")) { into("licenses") }
    from(copyZxingWasm) { into("zxing") }
    from(rootProject.layout.projectDirectory.file("docs/Skia-BSD-3.txt")) { into("licenses") }
    from(rootProject.layout.projectDirectory.file("docs/Azrienoch-OFL.txt")) { into("licenses") }
    // models/ comes from the shared staging task: paints.tsv unless -PpaintsLicenceCleared=false.
    from(rootProject.layout.buildDirectory.dir("staged-models")) { into("models") }
    dependsOn(rootProject.tasks.named("stageModels"), serviceWorkerVersion)
    val versionFile = layout.buildDirectory.file("generated/sw-version.txt")
    inputs.file(versionFile)
    filesMatching("sw.js") {
        filter { line -> line.replace("__BUILD_VERSION__", versionFile.get().asFile.readText().trim()) }
    }
}

// The webpack source map (stencil-artist.js.map) is a debugging aid, not part of what is published:
// it would hand out the whole original bundle. Remove it from the distribution (CI asserts it is gone).
tasks.matching { it.name == "wasmJsBrowserDistribution" }.configureEach {
    doLast {
        fileTree(layout.buildDirectory.dir("dist")) { include("**/*.map") }.forEach { it.delete() }
    }
}
