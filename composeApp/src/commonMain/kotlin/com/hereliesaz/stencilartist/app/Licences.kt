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
import androidx.compose.material3.OutlinedButton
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
    "ONNX Runtime (Android) and ONNX Runtime Web" to "MIT",
    "zxing-wasm, web barcode fallback" to "MIT (zxing-cpp: Apache License 2.0)",
    "Google ML Kit barcode scanning (Android)" to "Google ML Kit terms (not open source)",
    "Kotlin, coroutines, Compose, Material 3, AndroidX, CameraX" to "Apache License 2.0",
    "Convey design system" to "Apache License 2.0",
    "AzNavRail updates" to "Apache License 2.0",
    "Depth Anything V2 Small (downloaded on first use)" to "Apache License 2.0",
)

/** A small "Licences" button at the top right and, when tapped, a full-screen list. One call site in App. */
@Composable
internal fun BoxScope.LicencesEntry() {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.align(Alignment.TopEnd).padding(Space.s).touchTarget()) {
        Text("Licences")
    }
    if (open) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable { open = false }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                Text("Licences", style = MaterialTheme.typography.titleLarge)
                Text("Stencil Artist is source available, all rights reserved: the source may be read and " +
                    "commented on, not used or redistributed. Third-party components keep their own licences:",
                    style = MaterialTheme.typography.bodyMedium)
                for ((name, licence) in THIRD_PARTY) {
                    Column {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                        Text(licence, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Full texts are in the repository (NOTICE, LICENSE) and in the web build under licenses/.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { open = false }, modifier = Modifier.touchTarget()) { Text("Close") }
            }
        }
    }
}
