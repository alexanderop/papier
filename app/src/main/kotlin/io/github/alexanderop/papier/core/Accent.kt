package io.github.alexanderop.papier.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The one loud colour of the app, which the reader picks in Settings. Buttons, rings, the selected tab and the
 * share card follow it. Paper is the default: a neutral, so the covers are the colourful thing on screen.
 *
 * Colours are ARGB. [container] and [onContainer] are the tinted ground and text of chips and the tab
 * indicator, [subtle] the faint ground of a selected row. Each set is tuned for the dark background.
 */
@Serializable
enum class Accent(
    val label: String,
    val color: Long,
    val onColor: Long,
    val container: Long,
    val onContainer: Long,
    val subtle: Long,
) {
    @SerialName("paper") PAPER("Paper", 0xFFF3DFB8, 0xFF1C1508, 0xFF4D4229, 0xFFFBEED3, 0xFF332C1C),
    @SerialName("lime") LIME("Lime", 0xFFC8F031, 0xFF11140A, 0xFF3A4610, 0xFFE4F99A, 0xFF2E3713),
    @SerialName("mint") MINT("Mint", 0xFF5EEBA5, 0xFF06170E, 0xFF1E4A33, 0xFFB8F7D5, 0xFF173A28),
    @SerialName("violet") VIOLET("Violet", 0xFFA99BFF, 0xFF0E0A24, 0xFF3B3473, 0xFFE2DDFF, 0xFF2A2550),
    @SerialName("pink") PINK("Pink", 0xFFFF7EC2, 0xFF24091A, 0xFF5E2547, 0xFFFFD8EC, 0xFF4A1E37),
    @SerialName("sky") SKY("Sky", 0xFF7CC8FF, 0xFF04131F, 0xFF1D4460, 0xFFCDE9FF, 0xFF163247),
}
