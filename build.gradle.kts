import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootExtension
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
}

// Kotlin's Wasm tooling installs Karma from a tarball of JetBrains' GitHub fork, even for projects
// that never run a browser test. This build does not use Karma; taking the upstream release from
// the npm registry keeps tooling setup to one package source.
plugins.withType<WasmNodeJsRootPlugin> {
    the<WasmNodeJsRootExtension>().versions.karma.version = "6.4.4"
}

// --- Paint catalogue ----------------------------------------------------------------------------------
// The owner has cleared the licence for models/paints.tsv, so every build ships it. -PpaintsLicenceCleared=false
// leaves it (and its notice) out of the APK and the web build; the app then says "the paint catalogue isn't
// available in this build" (CatalogueUnavailableException). Both the APK (androidApp) and the web distribution
// (composeApp) package models/ through this one staging directory.
// tools/ci/assert-public-artifacts.sh checks the finished APK, bundle and web build.
val paintsLicenceCleared = providers.gradleProperty("paintsLicenceCleared").map { it == "true" }.orElse(true)
tasks.register<Sync>("stageModels") {
    from(layout.projectDirectory.dir("models")) {
        if (!paintsLicenceCleared.get()) exclude("paints.tsv", "paints.NOTICE.txt")
    }
    into(layout.buildDirectory.dir("staged-models"))
    doFirst {
        if (!paintsLicenceCleared.get()) logger.warn("paintsLicenceCleared=false: models/paints.tsv is LEFT OUT of this build.")
    }
}

// Every module's Wasm npm packages are locked by kotlin-js-store/wasm/yarn.lock (committed, with a
// sha512 integrity for every package). Fail the build on any drift instead of silently rewriting it;
// `./gradlew kotlinWasmUpgradeYarnLock` is the deliberate way to change it.
rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin> {
    the<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootExtension>().apply {
        yarnLockMismatchReport = org.jetbrains.kotlin.gradle.targets.js.yarn.YarnLockMismatchReport.FAIL
        reportNewYarnLock = false
        yarnLockAutoReplace = false
    }
}
