package com.hereliesaz.stencilartist.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sliders were replaced by scrub fields (#105); every control is a Convey one. This guards both. */
class ConveyConventionTest {
    private fun studioSources(): List<File> {
        val root = listOf("src/commonMain", "composeApp/src/commonMain").map(::File).first { it.isDirectory }
        return root.walkTopDown().filter { it.extension == "kt" }.toList()
    }

    @Test fun noMaterialSliderIsUsedInTheStudio() {
        val files = studioSources()
        assertTrue(files.isNotEmpty(), "no studio sources found")
        val banned = Regex("""material3\.(Slider|SliderDefaults|RangeSlider)\b|(?<![A-Za-z])(Range)?Slider\(""")
        val hits = files.flatMap { file ->
            file.readLines().withIndex().filter { banned.containsMatchIn(it.value) }.map { "${file.name}:${it.index + 1}" }
        }
        assertEquals(emptyList(), hits, "Use ScrubField (a scrub field), not a Slider")
    }

    @Test fun noPlainMaterialControlsAreUsedInTheStudio() {
        val banned = Regex("""material3\.(Button|OutlinedButton|TextButton|IconButton|Switch|Checkbox|RadioButton|FilterChip|AssistChip|FloatingActionButton)\b""")
        val hits = studioSources().filter { it.name != "ConveyBindings.kt" }.flatMap { file ->
            file.readLines().withIndex().filter { banned.containsMatchIn(it.value) }.map { "${file.name}:${it.index + 1}" }
        }
        assertEquals(emptyList(), hits, "Use ConveyAction (SecondaryAction, TextAction), ConveyChip or ConveySwitch")
    }

    @Test fun everyScreenIsAuditedForItsOneHero() {
        val all = studioSources().joinToString("\n") { it.readText() }
        for (screen in listOf("Start", "Projects", "Menu")) assertTrue("HeroAudit(\"$screen\")" in all, "no HeroAudit for $screen")
    }
}
