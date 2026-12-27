package com.hereliesaz.stencilartist.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Numbers are set on Convey sliders; every control is a Convey one. This guards both. Sources are
 * read with comments removed, imports resolved (wildcards and aliases included) and calls matched with any
 * whitespace before the parenthesis, so a banned control cannot hide behind an import style.
 */
class ConveyConventionTest {
    private fun studioSources(): List<File> {
        val root = listOf("src/commonMain", "composeApp/src/commonMain").map(::File).first { it.isDirectory }
        return root.walkTopDown().filter { it.extension == "kt" }.toList()
    }

    /** Source without block or line comments (string literals containing `//` are rare here and only cost a miss). */
    private fun code(file: File): String =
        file.readText().replace(Regex("""/\*[\s\S]*?\*/"""), "").lines().joinToString("\n") { it.replace(Regex("""//.*$"""), "") }

    /** Every call to a `material3` composable in [banned], through its name, an `as` alias, or a fully qualified use. */
    private fun materialCalls(file: File, banned: Set<String>): List<String> {
        val src = code(file)
        val wildcard = Regex("""import\s+androidx\.compose\.material3\.\*""").containsMatchIn(src)
        val names = mutableSetOf<String>()
        for (name in banned) {
            val explicit = Regex("""import\s+androidx\.compose\.material3\.$name(\s+as\s+(\w+))?\s*$""", RegexOption.MULTILINE).find(src)
            if (explicit != null) { names += explicit.groupValues[2].ifEmpty { name } }
            else if (wildcard) names += name
            // Fully qualified: keep the whole path, so the call match below (which rejects a leading `.`) still finds it.
            if (Regex("""androidx\.compose\.material3\.$name\s*\(""").containsMatchIn(src)) names += "androidx.compose.material3.$name"
        }
        return names.flatMap { n ->
            Regex("""(?<![\w.])${Regex.escape(n)}\s*\(""").findAll(src).map { "${file.name}: $n(" }.toList()
        }
    }

    @Test fun noMaterialSliderIsUsedInTheStudio() {
        val files = studioSources()
        assertTrue(files.isNotEmpty(), "no studio sources found")
        val hits = files.flatMap { materialCalls(it, setOf("Slider", "RangeSlider")) }
        assertEquals(emptyList(), hits, "Use SliderField (Convey's slider), not a Material Slider")
    }

    @Test fun noScrubFieldIsUsedInTheStudio() {
        val hits = studioSources().filter { "ConveyScrubField" in code(it) }.map { it.name }
        assertEquals(emptyList(), hits, "Use SliderField (Convey's slider)")
    }

    @Test fun noPlainMaterialControlsAreUsedInTheStudio() {
        val banned = setOf("Button", "OutlinedButton", "TextButton", "IconButton", "Switch", "Checkbox", "RadioButton",
            "FilterChip", "AssistChip", "FloatingActionButton")
        val hits = studioSources().filter { it.name != "ConveyBindings.kt" }.flatMap { materialCalls(it, banned) }
        assertEquals(emptyList(), hits, "Use ConveyAction (SecondaryAction, TextAction), ConveyChip or ConveySwitch")
    }

    /** The library's own elements look these up by name; a custom grammar missing one throws the first time it is needed. */
    @Test fun theGrammarRegistersEveryMeaningTheConveyLibraryRequires() {
        val required = listOf("navigate", "reveal", "confirm", "dismiss", "morph", "delight", "refuse", "yield", "tell")
        val src = studioSources().map(::code).first { "rememberConveyGrammar" in it && "fun rememberStencilGrammar" in it }
        val missing = required.filterNot { Regex("""meaning\(\s*"$it"""").containsMatchIn(src) }
        assertEquals(emptyList(), missing, "rememberStencilGrammar must register these Convey meanings")
    }

    /** The scanner itself must catch what it claims to, or the two tests above prove nothing. */
    @Test fun theScannerSeesWildcardAliasAndSpacedCalls() {
        fun scan(text: String): List<String> {
            val f = File.createTempFile("convey", ".kt"); f.writeText(text)
            return try { materialCalls(f, setOf("Slider")) } finally { f.delete() }
        }
        assertEquals(1, scan("import androidx.compose.material3.*\nfun a() { Slider (value = 1f) }").size)
        assertEquals(1, scan("import androidx.compose.material3.Slider as M3Slider\nfun a() { M3Slider(1f) }").size)
        assertEquals(1, scan("fun a() { androidx.compose.material3.Slider(1f) }").size)
        assertEquals(0, scan("import androidx.compose.material3.*\n// Slider(1f)\nfun a() { SliderField() }").size)
    }

    /** A screen is audited only if its audit call runs in code and the same screen declares exactly one Hero. */
    @Test fun everyScreenIsAuditedForItsOneHero() {
        val sources = studioSources().map { it to code(it) }
        for (screen in listOf("Start", "Projects", "Menu")) {
            val call = "HeroAudit(\"$screen\")"
            val (file, src) = sources.firstOrNull { call in it.second } ?: error("no HeroAudit for $screen in executable code")
            val at = src.indexOf(call)
            val start = Regex("""\n(private |internal )?fun """).findAll(src.substring(0, at)).lastOrNull()?.range?.first ?: 0
            val end = Regex("""\n(private |internal )?fun """).find(src, at)?.range?.first ?: src.length
            val heroes = Regex("""weight\s*=\s*ConveyWeight\.Hero""").findAll(src.substring(start, end)).count()
            assertEquals(1, heroes, "$screen (${file.name}) must declare exactly one Hero next to its audit")
        }
    }
}
