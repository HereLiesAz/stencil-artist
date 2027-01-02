package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Component, licence. Keep in step with NOTICE at the repository root. */
private val THIRD_PARTY = listOf(
    "Azrienoch font (modified Roboto Flex)" to "SIL Open Font License 1.1",
    "U2-Net (u2netp) subject model" to "Apache License 2.0 (ONNX export: MIT)",
    "ONNX Runtime (Android, desktop JVM) and ONNX Runtime Web" to "MIT",
    "zxing-wasm, web barcode fallback" to "MIT (zxing-cpp: Apache License 2.0)",
    "Google ML Kit barcode scanning (Android)" to "Google ML Kit terms (not open source)",
    "Google Play Integrity, in-app update and in-app review (Android)" to "Play Core SDK terms (not open source)",
    "Kotlin, coroutines, Compose (incl. Desktop), Material 3, AndroidX, CameraX" to "Apache License 2.0",
    "Skiko and Skia (desktop and web graphics)" to "Apache License 2.0 / BSD 3-Clause",
    "Java runtime in the desktop installers (OpenJDK)" to "GPL v2 with the Classpath Exception",
    "Convey design system" to "Apache License 2.0",
    "AzNavRail updates" to "Apache License 2.0",
    "Depth Anything V2 Small (downloaded on first use)" to "Apache License 2.0",
)

/** The full-screen About page, with the licences. The menu opens it; it is not part of the studio. */
@Composable
internal fun AboutScreen(onClose: () -> Unit) {
    run {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable { onClose() }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                Text("About Stencil Artist", style = MaterialTheme.typography.titleLarge)
                Text("Make spray-paint stencils from an image.", style = MaterialTheme.typography.bodyMedium)
                Text("Version $APP_VERSION", style = MaterialTheme.typography.bodySmall)
                rememberPromoClaim()?.let { claim ->
                    Text("Your purchase includes GraffitiXR. Opens Google Play with your code.",
                        style = MaterialTheme.typography.bodyMedium)
                    SecondaryAction(onClick = claim, modifier = Modifier.touchTarget()) { Text("Get GraffitiXR free") }
                }
                Text("Licences", style = MaterialTheme.typography.titleMedium)
                Text("Stencil Artist is source available, all rights reserved: the source may be read and " +
                    "commented on. Official builds are free to use for personal and artistic work, and what you make " +
                    "with them is yours; the app may not be modified or redistributed. Third-party components keep " +
                    "their own licences:",
                    style = MaterialTheme.typography.bodyMedium)
                for ((name, licence) in THIRD_PARTY) {
                    Column {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                        Text(licence, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Full texts are in the repository (NOTICE, LICENSE) and in the web build under licenses/.",
                    style = MaterialTheme.typography.bodySmall)
                SecondaryAction(onClick = onClose, modifier = Modifier.touchTarget()) { Text("Close") }
            }
        }
    }
}
