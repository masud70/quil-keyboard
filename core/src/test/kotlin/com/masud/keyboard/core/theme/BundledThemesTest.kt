package com.masud.keyboard.core.theme

import com.masud.keyboard.core.settings.BuiltInThemes
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Validates every built-in theme (FR-40). The app build depends on this test, so a broken
 * theme file fails the build.
 */
class BundledThemesTest {

    private val dir: File = System.getProperty("bundledAssetsDir")?.let { File(it, "themes") }
        ?: fail("System property 'bundledAssetsDir' is not set; run this test through Gradle")

    private fun files() = dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }

    private fun load(file: File) = ThemeLoader.load(file.readText(), expectedId = file.nameWithoutExtension)

    @Test
    fun `every bundled theme is valid`() {
        val failures = files().mapNotNull { file ->
            try {
                load(file)
                null
            } catch (e: ThemeException) {
                "${file.name}: ${e.message}"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n\n"))
    }

    @Test
    fun `bundled themes are exactly the listed built-ins`() {
        assertEquals(BuiltInThemes.all.sorted(), files().map { it.nameWithoutExtension }.sorted())
    }

    @Test
    fun `theme files round-trip unchanged through load and save`() {
        for (file in files()) {
            assertEquals(file.readText(), ThemeLoader.write(load(file)), "${file.name} is not in canonical form")
        }
    }

    @Test
    fun `built-in themes keep labels readable (WCAG AA, NFR-40)`() {
        for (file in files()) {
            val c = load(file).colors
            val checks = mapOf(
                "label on key" to ThemeColor.contrast(c.label, c.key),
                "label on functionKey" to ThemeColor.contrast(c.label, c.functionKey),
                "label on popupBackground" to ThemeColor.contrast(c.label, c.popupBackground),
                "accentLabel on accent" to ThemeColor.contrast(c.accentLabel, c.accent),
            )
            for ((what, ratio) in checks) {
                assertTrue(ratio >= 4.5, "${file.name}: $what contrast is %.2f, needs 4.5".format(ratio))
            }
            val hint = ThemeColor.contrast(c.hint, c.key)
            assertTrue(hint >= 3.0, "${file.name}: hint on key contrast is %.2f, needs 3.0".format(hint))
        }
    }

    @Test
    fun `high contrast theme meets WCAG AAA`() {
        val c = load(File(dir, "${BuiltInThemes.HIGH_CONTRAST}.json")).colors
        assertTrue(ThemeColor.contrast(c.label, c.key) >= 7.0)
        assertTrue(ThemeColor.contrast(c.accentLabel, c.accent) >= 7.0)
    }
}
