package io.github.alexanderop.papier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What the architecture promises and the compiler does not check: the domain is pure. It reads no
 * clock, rolls no dice, touches no file and no Android, and it has no way to blow up on a null.
 * Time, ids and randomness come in through `Env` and seeds; everything else is a `Cmd`.
 */
class RulesTest {
    private val root = File("src/main/kotlin/io/github/alexanderop/papier")

    /** The pure packages: `core`, `feature` and `app` without their `ui`, `platform` and `runtime` parts (see `ArchitectureTest`). */
    private val domain = root.walk().filter { file ->
        val dirs = file.parentFile.relativeTo(root).invariantSeparatorsPath.split("/")
        file.extension == "kt" && dirs.first() in setOf("core", "feature", "app") && dirs.none { it in setOf("ui", "platform", "runtime") }
    }.toList()

    private val forbidden = listOf(
        Regex("!!") to "asserts a value is not null: say what happens when it is",
        Regex("""^import (android|androidx)\.""") to "imports Android: that belongs in runtime or ui",
        Regex("""^import java\.(io|net|nio\.file|nio\.channels)\.""") to "does input or output: that is a Cmd",
        Regex("""System\.(currentTimeMillis|nanoTime)|Instant\.now|LocalDate(Time)?\.now""") to "reads the clock: take the time from Env",
        Regex("""ZoneId\.systemDefault|TimeZone\.getDefault""") to "reads the phone's time zone: take the zone from Env",
        Regex("""Math\.random|\bRandom\(\)|UUID\.randomUUID""") to "rolls dice of its own: take a seed or an id from Env",
        Regex("""\bthrow [A-Z]""") to "throws: give the failure back as a value",
    )

    @Test fun `only the launcher belongs outside the package rules`() {
        val rootFiles = sources.filter { it.parentFile == root }.map { it.name }
        assertEquals("Put cross-feature screens in feature/shell/ui and declare their dependencies", listOf("MainActivity.kt"), rootFiles)
    }

    @Test fun `views get wall time from the model`() {
        val reads = Regex("""System\s*\.\s*currentTimeMillis|\b(?:Instant|LocalDate|LocalDateTime|ZonedDateTime)\s*\.\s*now\b""")
        val broken = sources.filter { "/ui/" in it.invariantSeparatorsPath || it.parentFile == root }.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (reads.containsMatchIn(line.substringBefore("//"))) "${file.relativeTo(root)}:${index + 1}" else null
            }
        }
        assertTrue("Read model.now and subscribe in Sub.kt instead: $broken", broken.isEmpty())
    }

    @Test fun `the domain stays pure`() {
        val files = domain
        assertTrue("no domain files under ${root.absolutePath}", files.size > 10)
        val broken = files.flatMap { file ->
            file.readLines().flatMapIndexed { index, line ->
                forbidden.filter { (rule) -> rule.containsMatchIn(line) }.map { (_, why) -> "${file.relativeTo(root)}:${index + 1} $why\n    ${line.trim()}" }
            }
        }
        assertEquals("The domain has to stay pure:\n${broken.joinToString("\n")}\n", 0, broken.size)
    }

    private val sources = root.walk().filter { it.extension == "kt" }.toList()

    /**
     * A row that scrolls sideways hides what does not fit, so it owes two things: the chosen chip in view and an edge
     * that says there is more. `ChipRow` gives both and `scrollFade` the second. A row built by hand forgets them.
     */
    @Test fun `every row that scrolls sideways is a ChipRow or fades its edges`() {
        val owner = File(root, "core/ui/ChipRow.kt")
        val broken = sources.filter { it != owner }.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val bare = "LazyRow(" in line || ("horizontalScroll(" in line && "scrollFade(" !in line)
                if (bare && !line.trimStart().startsWith("import ")) "${file.relativeTo(root)}:${index + 1}\n    ${line.trim()}" else null
            }
        }
        assertEquals("Use ChipRow, or put scrollFade(state) before horizontalScroll(state):\n${broken.joinToString("\n")}\n", 0, broken.size)
    }

    /** The text of the call that starts at [open], the index of its "(", up to its matching ")". */
    private fun callAt(text: String, open: Int): String {
        var depth = 0
        for (at in open until text.length) {
            when (text[at]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return text.substring(open, at + 1)
            }
        }
        return text.substring(open)
    }

    private fun lineOf(text: String, at: Int) = text.substring(0, at).count { it == '\n' } + 1

    /**
     * A number without a limit (9999999 pages typed into the log).
     * Every stepper says how far it goes: the default of none lets any number through to the model.
     */
    @Test fun `every number entry names its maximum`() {
        val call = Regex("""(?<![\w.])(IntStepper|Stepper)\(""")
        val broken = sources.flatMap { file ->
            val text = file.readText()
            call.findAll(text).filterNot { text.substring(maxOf(0, it.range.first - 4), it.range.first) == "fun " }.mapNotNull { match ->
                val args = callAt(text, match.range.last)
                if (Regex("""\bmax\s*=""").containsMatchIn(args)) null else "${file.relativeTo(root)}:${lineOf(text, match.range.first)} ${match.value} without max ="
            }.toList()
        }
        assertEquals("Give each of these a max (a constant of the domain):\n${broken.joinToString("\n")}\n", 0, broken.size)
    }


    /**
     * A count with a fixed plural (TalkBack would say "1 pages"). A number of a value
     * goes through `counted`, unless the line itself tells 1 apart.
     */
    @Test fun `a count in a text says 1 page, not 1 pages`() {
        val fixed = Regex(""""[^"\n]*\$\{?([a-z][\w.!]*(\([^)]*\))?)\}? (pages|books|days|minutes|quotes|notes|entries|stars|medals)\b""")
        val broken = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (fixed.containsMatchIn(line) && !line.contains("== 1") && !line.contains("> 1 ->")) "${file.relativeTo(root)}:${index + 1}\n    ${line.trim()}" else null
            }
        }
        assertEquals("Say these counts with counted(n, \"page\"):\n${broken.joinToString("\n")}\n", 0, broken.size)
    }
}
