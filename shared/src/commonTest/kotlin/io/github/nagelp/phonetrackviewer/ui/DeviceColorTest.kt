package io.github.nagelp.phonetrackviewer.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceColorTest {
    private val lightMap = Color(0xFFF8F4F0)
    private val darkMap = Color(0xFF45516E)
    private val lightBlue = Color(0xFFA8C8F0)
    private val navy = Color(0xFF1A237E)

    @Test
    fun faintColoursAreAdjusted() {
        assertTrue(contrast(lightBlue, lightMap) < 3f)
        assertTrue(contrast(onMap(lightBlue, darkMap = false), lightMap) >= 3f)
        assertTrue(contrast(navy, darkMap) < 3f)
        assertTrue(contrast(onMap(navy, darkMap = true), darkMap) >= 3f)
    }

    @Test
    fun goodColoursStayAsTheyAre() {
        assertEquals(navy, onMap(navy, darkMap = false))
        assertEquals(lightBlue, onMap(lightBlue, darkMap = true))
    }

    @Test
    fun contrastRatio() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
        assertEquals(1f, contrast(navy, navy), 0.01f)
    }
}
