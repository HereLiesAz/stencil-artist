import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask
import org.jetbrains.compose.desktop.application.tasks.AbstractRunDistributableTask
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Properties
import javax.imageio.ImageIO

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// The app's version. A release build is told it on the command line (-PversionName, as for androidApp);
// any other build reads version.properties, the repository's canonical version.
val versionFile = Properties().apply {
    rootProject.file("version.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
fun versionPart(name: String): Int = versionFile.getProperty(name)?.trim()?.toIntOrNull() ?: 0
val appVersionName: String = (findProperty("versionName") as String?)?.takeIf { it.isNotBlank() }
    ?: listOf("versionMajor", "versionMinor", "versionPatch", "versionBuild").joinToString(".") { versionPart(it).toString() }

// Installers want MAJOR.MINOR.PATCH: the first three numbers of the version (0.9.5.1 -> 0.9.5).
val installerVersion: String = appVersionName.split('.').map { it.toIntOrNull() ?: 0 }.let { parts ->
    (0..2).joinToString(".") { (parts.getOrNull(it) ?: 0).toString() }
}
// jpackage refuses a macOS app version that starts with 0, so a 0.x release is installed as 1.x.y there.
val macInstallerVersion: String = installerVersion.split('.').let { (major, minor, patch) ->
    "${maxOf(major.toInt(), 1)}.$minor.$patch"
}

// The Convey library is Java 21 bytecode and jpackage bundles the runtime of the JDK running this build, so an
// older one would ship an app that throws UnsupportedClassVersionError at its first number field.
// Every task that runs or packages the app: run, runRelease, runDistributable, package*, create*Distributable,
// createRuntimeImage, the KMP and hot-reload run tasks. `verifyJdkGuard` checks this against the task types.
fun needsJdk21(task: String): Boolean =
    task.startsWith("run") || task.endsWith("Run") || task.startsWith("hot") || task.startsWith("package") ||
        (task.startsWith("create") && (task.endsWith("Distributable") || task.endsWith("RuntimeImage")))

tasks.matching { needsJdk21(it.name) }.configureEach {
    doFirst {
        check(JavaVersion.current() >= JavaVersion.VERSION_21) {
            "The desktop app needs JDK 21 or newer; this build runs on ${JavaVersion.current()}."
        }
    }
}

kotlin {
    jvm("desktop")

    sourceSets {
        getByName("desktopMain").dependencies {
            implementation(project(":composeApp"))
            implementation(compose.desktop.currentOs)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}

// --- Icons, from the artwork Android and the web use ---------------------------------------------------

val launcherArtwork = rootProject.layout.projectDirectory.file("androidApp/src/main/res/drawable-nodpi/stencil_brand.jpg")
val iconDirectory = layout.buildDirectory.dir("generated/icons")

/** [source] as a square PNG, [size] pixels on a side, in the same teal as the web icons. */
fun squarePng(source: BufferedImage, size: Int): ByteArray {
    val bitmap = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val graphics = bitmap.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        graphics.drawImage(source, 0, 0, size, size, null)
    } finally {
        graphics.dispose()
    }
    val output = ByteArrayOutputStream()
    check(ImageIO.write(bitmap, "png", output)) { "PNG writer unavailable" }
    return output.toByteArray()
}

val generateIcons by tasks.registering {
    inputs.file(launcherArtwork)
    outputs.dir(iconDirectory)
    doLast {
        val source = requireNotNull(ImageIO.read(launcherArtwork.asFile))
        require(source.width == source.height) { "Launcher artwork must be square" }
        val out = iconDirectory.get().asFile.apply { mkdirs() }
        // Linux packages and the window icon.
        out.resolve("stencil-artist.png").writeBytes(squarePng(source, 512))
        out.resolve("stencil-artist-256.png").writeBytes(squarePng(source, 256))

        // Windows: an ICO holding PNG images (supported since Windows Vista).
        val sizes = listOf(16, 32, 48, 64, 128, 256)
        val images = sizes.map { squarePng(source, it) }
        val ico = ByteArrayOutputStream()
        fun DataOutputStream.le16(v: Int) { write(v and 255); write((v shr 8) and 255) }
        fun DataOutputStream.le32(v: Int) { le16(v and 0xFFFF); le16((v shr 16) and 0xFFFF) }
        DataOutputStream(ico).use { d ->
            d.le16(0); d.le16(1); d.le16(sizes.size)
            var offset = 6 + 16 * sizes.size
            sizes.forEachIndexed { i, size ->
                d.write(if (size >= 256) 0 else size); d.write(if (size >= 256) 0 else size)
                d.write(0); d.write(0); d.le16(1); d.le16(32)
                d.le32(images[i].size); d.le32(offset)
                offset += images[i].size
            }
            images.forEach { d.write(it) }
        }
        out.resolve("stencil-artist.ico").writeBytes(ico.toByteArray())

        // macOS: an ICNS holding PNG images (ic07 128, ic08 256, ic09 512, ic10 1024).
        val icns = ByteArrayOutputStream()
        val entries = listOf("ic07" to 128, "ic08" to 256, "ic09" to 512, "ic10" to 1024).map { (type, size) -> type to squarePng(source, size) }
        DataOutputStream(icns).use { d ->
            d.writeBytes("icns")
            d.writeInt(8 + entries.sumOf { 8 + it.second.size })
            entries.forEach { (type, png) -> d.writeBytes(type); d.writeInt(8 + png.size); d.write(png) }
        }
        out.resolve("stencil-artist.icns").writeBytes(icns.toByteArray())
    }
}

// The window icon is read from the classpath.
tasks.named<ProcessResources>("desktopProcessResources") {
    from(generateIcons) { include("stencil-artist-256.png"); into("icons") }
}

// --- The app and its installers -------------------------------------------------------------------------

compose.desktop {
    application {
        mainClass = "com.hereliesaz.stencilartist.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8")

        nativeDistributions {
            // Each format builds only on the operating system that can make it: Deb on Linux, Msi on
            // Windows, Dmg on macOS. The installers are unsigned (see README.md).
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "StencilArtist"
            packageVersion = installerVersion
            description = "Turn any image into stencil layers."
            vendor = "HereLiesAz"
            copyright = "Source available, all rights reserved."
            licenseFile.set(rootProject.layout.projectDirectory.file("LICENSE"))

            // What the runtime image needs beyond Compose's defaults: `suggestRuntimeModules` names the first two;
            // java.logging is ONNX Runtime's logger, java.naming is certificate host checks for the depth-model download.
            modules("java.instrument", "jdk.unsupported", "java.logging", "java.naming")

            linux {
                // Debian package names are lower case.
                packageName = "stencil-artist"
                debMaintainer = "HereLiesAz"
                appCategory = "Graphics"
                menuGroup = "Graphics"
                shortcut = true
                iconFile.set(generateIcons.map { iconDirectory.get().file("stencil-artist.png") })
            }
            windows {
                menuGroup = "Stencil Artist"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                // Fixed, so a newer installer upgrades the installed app instead of sitting beside it.
                upgradeUuid = "528cd37a-f1ad-4c86-964a-191f44ca1b64"
                iconFile.set(generateIcons.map { iconDirectory.get().file("stencil-artist.ico") })
            }
            macOS {
                bundleID = "com.hereliesaz.stencilartist"
                dockName = "Stencil Artist"
                appCategory = "public.app-category.graphics-design"
                packageVersion = macInstallerVersion
                dmgPackageVersion = macInstallerVersion
                packageBuildVersion = macInstallerVersion
                dmgPackageBuildVersion = macInstallerVersion
                iconFile.set(generateIcons.map { iconDirectory.get().file("stencil-artist.icns") })
            }
        }
    }
}

// Fails if a task that runs the app or builds its bundled runtime escapes the JDK 21 guard (CI runs this).
val verifyJdkGuard by tasks.registering {
    val appTasks = provider {
        tasks.names.filter { name ->
            val type = tasks.named(name).get()
            type is JavaExec || type is AbstractJPackageTask || type is AbstractRunDistributableTask || type is AbstractJLinkTask
        }
    }
    doLast {
        val names = appTasks.get()
        check(listOf("run", "runRelease", "runDistributable", "createReleaseDistributable").all { it in names }) {
            "The desktop tasks this checks are not all here: $names"
        }
        val unguarded = names.filterNot(::needsJdk21)
        check(unguarded.isEmpty()) { "Tasks without the JDK 21 guard: $unguarded" }
    }
}

// A development run fails fast on a Convey violation, like an Android debug build; installed builds log it.
tasks.matching { it.name == "run" }.configureEach {
    (this as? JavaExec)?.jvmArgs("-Dstencilartist.strict=true")
}
