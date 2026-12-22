package io.github.alexanderop.papier.screens

import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The steps of `bin/release-journey` on the JVM: what the signed APK is walked with in CI has to work here first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReleaseJourneyScreenTest {
    @get:Rule val app = AppRule()
    private val screen get() = app.screen

    @Test fun `the release journey reaches every screen it names`() {
        val steps = File("../bin/release-journey").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue("found only ${steps.size} steps", steps.size > 40)
        for (step in steps) runCatching { take(step) }.onFailure { throw AssertionError("at: $step\n${it.message}", it) }
    }

    @Test fun `every phone block is one papierctl has`() {
        val script = File("../bin/papierctl").readText()
        for (block in Regex("(?m)^phone (\\w+)").findAll(File("../bin/release-journey").readText())) assertTrue(block.value, "def phone_${block.groupValues[1]}()" in script)
    }

    private fun take(step: String) {
        val verb = step.substringBefore(' ')
        val args = Regex("\"([^\"]*)\"").findAll(step).map { it.groupValues[1] }.toList()
        when (verb) {
            "tap" -> if (args[0] in setOf("Today", "Library", "Journal", "Stats")) screen.tab(args[0]) else screen.tap(Regex(args[0]))
            "wait", "has", "reach" -> args.forEach { screen.await(Regex(it)); screen.find(Regex(it)) }
            "type" -> screen.type(args[0])
            "back" -> screen.back()
            "shot", "phone" -> Unit
            else -> error("unknown step")
        }
    }
}
