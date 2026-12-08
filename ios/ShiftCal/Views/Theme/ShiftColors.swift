import SwiftUI

struct ShiftColorOption: Identifiable, Hashable {
    let id: UInt32
    let name: String
    var hex: UInt32 { id }

    init(name: String, hex: UInt32) {
        self.id = hex
        self.name = name
    }
}

enum ShiftPalette {
    static let brandPrimaryLight = Color(argb: 0xFF005B7F)
    static let brandPrimaryDark = Color(argb: 0xFF87CFF9)

    static let options: [ShiftColorOption] = [
        ShiftColorOption(name: "Sky Blue", hex: 0xFF3B82F6),
        ShiftColorOption(name: "Mint Green", hex: 0xFF10B981),
        ShiftColorOption(name: "Lavender", hex: 0xFF8B5CF6),
        ShiftColorOption(name: "Warm Amber", hex: 0xFFF59E0B),
        ShiftColorOption(name: "Coral Rose", hex: 0xFFF43F5E),
        ShiftColorOption(name: "Ocean Teal", hex: 0xFF06B6D4),
        ShiftColorOption(name: "Indigo", hex: 0xFF6366F1),
        ShiftColorOption(name: "Peach", hex: 0xFFFB923C),
        ShiftColorOption(name: "Sage", hex: 0xFF65A30D),
        ShiftColorOption(name: "Plum", hex: 0xFFD946EF),
        ShiftColorOption(name: "Slate", hex: 0xFF64748B),
        ShiftColorOption(name: "Berry", hex: 0xFFEC4899)
    ]

    static let secondaryTagColors: [UInt32] = [
        0xFFE65100,
        0xFFD81B60,
        0xFF6A1B9A,
        0xFF00838F,
        0xFF2E7D32,
        0xFF1565C0
    ]

    static func brandPrimary(isDark: Bool) -> Color {
        isDark ? brandPrimaryDark : brandPrimaryLight
    }

    static func pastelCellBackground(hex: UInt32, isDark: Bool) -> Color {
        let base = Color(argb: hex)
        return base.opacity(isDark ? 0.28 : 0.20)
    }

    static func pastelCellBorder(hex: UInt32, isDark: Bool) -> Color {
        Color(argb: hex).opacity(isDark ? 0.48 : 0.36)
    }

    static func shiftBadgeBackground(hex: UInt32, isDark: Bool) -> Color {
        Color(argb: hex).opacity(isDark ? 0.88 : 0.92)
    }

    static func eventPillBackground(hex: UInt32, isDark: Bool) -> Color {
        Color(argb: hex).opacity(isDark ? 0.90 : 0.94)
    }

    static func readableOnColor(hex: UInt32) -> Color {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        let luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luminance > 0.56 ? Color(argb: 0xFF111827) : .white
    }
}

extension Color {
    init(argb: UInt32) {
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}
