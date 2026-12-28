package com.fitzy.audily.audio.dsp

/** An EQ band. [upperHz] is its top edge; it starts where the previous band ends. */
data class Band(val upperHz: Float, val gainDb: Float)

/** Settings used to find out whether a device lets Audily change other apps' sound. */
enum class TestSound(val bands: List<Band>) {
    MUFFLED(listOf(Band(500f, 0f), Band(1_000f, -12f), Band(20_000f, -36f))),
    SPEECH_LIFT(
        listOf(Band(500f, 0f), Band(1_000f, 2f), Band(4_000f, 6.5f), Band(8_000f, 0f), Band(20_000f, 0f)),
    ),
}
