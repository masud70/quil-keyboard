package com.masud.keyboard.core.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Validates every layout file shipped in the APK. The app's preBuild depends on this test,
 * so a missing or misspelled key in any bundled layout fails the build (FR-14, NFR-60).
 */
class BundledLayoutsTest {

    private val dir: File = System.getProperty("bundledAssetsDir")?.let { File(it, "layouts") }
        ?: fail("System property 'bundledAssetsDir' is not set; run this test through Gradle")

    @Test
    fun `every bundled layout file is valid`() {
        val files = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue(files.isNotEmpty(), "No layout files found in $dir")

        val failures = files.sortedBy { it.name }.mapNotNull { file ->
            try {
                LayoutLoader.load(file.readText(), expectedId = file.nameWithoutExtension)
                null
            } catch (e: LayoutException) {
                "${file.name}: ${e.message}"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n\n"))
    }

    @Test
    fun `layouts the app relies on are present`() {
        for (id in BundledLayouts.all) {
            assertTrue(File(dir, "$id.json").isFile, "Missing bundled layout $id.json")
        }
    }

    @Test
    fun `text layouts link every sheet back to letters`() {
        for (id in BundledLayouts.all) {
            val layout = LayoutLoader.load(File(dir, "$id.json").readText(), expectedId = id)
            if (layout.kind != LayoutKind.TEXT) continue
            val reachable = mutableSetOf(KeyboardLayout.SHEET_LETTERS)
            var frontier = listOf(KeyboardLayout.SHEET_LETTERS)
            while (frontier.isNotEmpty()) {
                frontier = frontier.flatMap { sheetId ->
                    layout.sheet(sheetId).rows.flatten().mapNotNull { it.target }.filter(reachable::add)
                }
            }
            assertTrue(reachable == layout.sheets.keys, "$id: unreachable sheets ${layout.sheets.keys - reachable}")
        }
    }
}
