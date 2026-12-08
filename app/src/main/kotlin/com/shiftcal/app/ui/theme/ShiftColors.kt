package com.shiftcal.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

data class ShiftColorOption(
    val name: String,
    val argb: Long,
)

object ShiftPalette {
    val options: List<ShiftColorOption> = listOf(
        ShiftColorOption("Sky Blue", 0xFF3B82F6L),
        ShiftColorOption("Mint Green", 0xFF10B981L),
        ShiftColorOption("Lavender", 0xFF8B5CF6L),
        ShiftColorOption("Warm Amber", 0xFFF59E0BL),
        ShiftColorOption("Coral Rose", 0xFFF43F5EL),
        ShiftColorOption("Ocean Teal", 0xFF06B6D4L),
        ShiftColorOption("Indigo", 0xFF6366F1L),
        ShiftColorOption("Peach", 0xFFFB923CL),
        ShiftColorOption("Sage", 0xFF65A30DL),
        ShiftColorOption("Plum", 0xFFD946EFL),
        ShiftColorOption("Slate", 0xFF64748BL),
        ShiftColorOption("Berry", 0xFFEC4899L),
    )

    val secondaryTagColors: List<Long> = listOf(
        0xFFE65100L, // Deep Orange
        0xFFD81B60L, // Crimson
        0xFF6A1B9AL, // Deep Purple
        0xFF00838FL, // Dark Cyan
        0xFF2E7D32L, // Forest
        0xFF1565C0L, // Royal Blue
    )

    fun colorFromArgb(argb: Long): Color = Color(argb.toInt())

    /**
     * Soft pastel tint for the entire day cell in Light mode, and a rich muted wash in Dark mode.
     */
    fun pastelCellBackground(baseArgb: Long, isDarkTheme: Boolean, surface: Color): Color {
        val base = colorFromArgb(baseArgb)
        val alpha = if (isDarkTheme) 0.28f else 0.20f
        return base.copy(alpha = alpha).compositeOver(surface)
    }

    /**
     * Subtle border / header tint matching the shift color.
     */
    fun pastelCellBorder(baseArgb: Long, isDarkTheme: Boolean): Color {
        val base = colorFromArgb(baseArgb)
        return base.copy(alpha = if (isDarkTheme) 0.45f else 0.35f)
    }

    /**
     * Shift short-code badge background & text color with guaranteed legibility.
     */
    fun shiftBadgeContainer(baseArgb: Long, isDarkTheme: Boolean): Color {
        val base = colorFromArgb(baseArgb)
        return if (isDarkTheme) base.copy(alpha = 0.85f) else base.copy(alpha = 0.90f)
    }

    fun readableOnColor(background: Color): Color {
        return if (background.luminance() > 0.48f) Color(0xFF111827) else Color.White
    }

    /**
     * Vibrant high-contrast event tab colors for Google Calendar events stacked inside a cell.
     */
    fun eventPillBackground(eventColorArgb: Long, isDarkTheme: Boolean): Color {
        val base = colorFromArgb(eventColorArgb)
        return if (isDarkTheme) base.copy(alpha = 0.90f) else base.copy(alpha = 0.92f)
    }
}
