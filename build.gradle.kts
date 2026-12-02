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

// --- Public builds ship no paint catalogue ------------------------------------------------------------
// models/paints.NOTICE.txt: "DO NOT SHIP THIS DATA PUBLICLY YET" (no licence to redistribute it was found).
// Both the APK (androidApp) and the web distribution (composeApp) package models/ through this one staging
// directory, so the rule lives in one place: paints.tsv and its notice are left out unless the build is told
// -PpaintsLicenceCleared=true, which a person sets only once the licence question in the notice is settled.
// The app then says "the paint catalogue isn't available in this build" (CatalogueUnavailableException).
// tools/ci/assert-public-artifacts.sh checks the finished APK, bundle and web build.
val paintsLicenceCleared = providers.gradleProperty("paintsLicenceCleared").map { it == "true" }.orElse(false)
tasks.register<Sync>("stageModels") {
    from(layout.projectDirectory.dir("models")) {
        if (!paintsLicenceCleared.get()) exclude("paints.tsv", "paints.NOTICE.txt")
    }
    into(layout.buildDirectory.dir("staged-models"))
    doFirst {
        if (paintsLicenceCleared.get()) logger.warn("paintsLicenceCleared=true: models/paints.tsv IS INCLUDED in this build.")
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
