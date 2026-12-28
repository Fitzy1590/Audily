package com.fitzy.audily

import com.fitzy.audily.audio.dsp.TestSound
import com.fitzy.audily.audio.engine.RecentPeak
import com.fitzy.audily.ui.gainAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeLogicTest {

    @Test
    fun `every sound has rising band edges and leaves bass alone`() {
        for (sound in TestSound.entries) {
            val edges = sound.bands.map { it.upperHz }
            assertEquals(edges.sorted().distinct(), edges)
            assertEquals(0f, sound.bands.first().gainDb)
            assertTrue(sound.bands.first().upperHz >= 250f)
        }
    }

    @Test
    fun `curve shows the lift at the speech band and nothing in the bass`() {
        val bands = TestSound.SPEECH_LIFT.bands
        assertEquals(6.5f, gainAt(bands, 2_000f), 0.05f)
        assertEquals(0f, gainAt(bands, 60f), 0f)
        assertEquals(0f, gainAt(emptyList(), 2_000f), 0f)
    }

    @Test
    fun `recent peak keeps the loudest reading for a minute and ignores silence`() {
        val peak = RecentPeak()
        assertNull(peak.add(0, -96f))
        assertEquals(-12f, peak.add(1_000, -12f))
        assertEquals(-12f, peak.add(30_000, -40f))
        assertEquals(-40f, peak.add(61_001, -96f))
        assertNull(peak.add(90_001, -96f))
    }
}
