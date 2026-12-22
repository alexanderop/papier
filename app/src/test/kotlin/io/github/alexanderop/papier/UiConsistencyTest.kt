package io.github.alexanderop.papier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Shared controls stay shared: a raw Material one beside them would save, cancel or look different. See DESIGN.md. */
class UiConsistencyTest {
    private val root = File("src/main/kotlin/io/github/alexanderop/papier")

    /** Comments and texts out, line numbers kept. */
    private fun code(source: String) = Regex("""(?s)/\*.*?\*/|//[^\n]*|"[^"\n]*"""").replace(source) { it.value.map { c -> if (c == '\n') c else ' ' }.joinToString("") }

    private data class Rule(val pattern: String, val owner: String, val instead: String, val section: String)

    private val rules = listOf(
        Rule("""\b(?:DatePicker(?:Dialog)?\s*\(|(?:remember)?DatePickerState\b)""", "core/ui/DayPicker.kt", "DayPickerDialog or HistoricalDay", "dates"),
        Rule("""\bModalBottomSheet\s*\(""", "core/ui/Kit.kt", "AppSheet", "sheets"),
        Rule("""\b(?:OutlinedTextField|TextField)\s*\(""", "core/ui/Kit.kt", "TextInput", "text-and-numbers"),
        Rule("""\bSlider\s*\(""", "", "IntStepper", "text-and-numbers"),
        Rule("""\bBitmapFactory\b""", "core/ui/Covers.kt", "BookCover", "covers"),
    )
    /** Drawn outside Compose, or a sheet that belongs to the button that opens it. */
    private val exceptions = setOf("feature/stats/ui/RecapPicture.kt" to "covers", "feature/home/platform/ReadingWidget.kt" to "covers", "feature/shell/ui/QuickActions.kt" to "sheets")

    private fun violations(path: String, source: String): List<String> = rules.filter { path != it.owner && (path to it.section) !in exceptions }.flatMap { rule ->
        val text = code(source)
        Regex(rule.pattern).findAll(text).filterNot { "import " in text.substring(text.lastIndexOf('\n', it.range.first) + 1, it.range.first) }
            .map { "$path:${text.take(it.range.first).count { c -> c == '\n' } + 1} use ${rule.instead} (DESIGN.md#${rule.section})" }
    }

    @Test fun `screens use the shared controls`() {
        val files = root.walk().filter { it.extension == "kt" }.toList()
        assertTrue(files.size > 40)
        val broken = files.flatMap { violations(it.relativeTo(root).invariantSeparatorsPath, it.readText()) }
        assertEquals(broken.joinToString("\n"), 0, broken.size)
    }

    @Test fun `the rules see a call and not a comment or an owner`() {
        assertEquals("use AppSheet" in violations("a.kt", "\nModalBottomSheet({})").single(), true)
        assertTrue(violations("a.kt", "// ModalBottomSheet(\nval a = \"Slider(\"\nimport x.BitmapFactory").isEmpty())
        assertTrue(violations("core/ui/Kit.kt", "ModalBottomSheet({})").isEmpty())
    }

    @Test fun `every section the rules name is in DESIGN`() {
        val headings = File("../DESIGN.md").readLines().filter { it.startsWith("#") }.map { it.trimStart('#').trim().lowercase().replace(' ', '-') }
        for (rule in rules) assertTrue("DESIGN.md has no #${rule.section}", rule.section in headings)
    }
}
