import Foundation
import ShiftCalCore

public struct ShiftCalSnapshot: Codable, Sendable {
    public var presets: [ShiftPreset]
    public var assignments: [String: ShiftAssignment] // keyed by CalendarDay.key
    public var secondaryTags: [SecondaryTag]
    public var preferences: AppPreferences

    public init(
        presets: [ShiftPreset] = [],
        assignments: [String: ShiftAssignment] = [:],
        secondaryTags: [SecondaryTag] = [],
        preferences: AppPreferences = AppPreferences()
    ) {
        self.presets = presets
        self.assignments = assignments
        self.secondaryTags = secondaryTags
        self.preferences = preferences
    }
}

public final class LocalStore {
    public static let appGroupId = "group.com.shiftcal.app"
    private static let fileName = "shiftcal_store.json"

    private let fileURL: URL
    private let encoder: JSONEncoder
    private let decoder: JSONDecoder

    public init() {
        let fm = FileManager.default
        let baseDir = fm.containerURL(forSecurityApplicationGroupIdentifier: Self.appGroupId)
            ?? fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        try? fm.createDirectory(at: baseDir, withIntermediateDirectories: true)
        self.fileURL = baseDir.appendingPathComponent(Self.fileName)

        let enc = JSONEncoder()
        enc.dateEncodingStrategy = .millisecondsSince1970
        self.encoder = enc

        let dec = JSONDecoder()
        dec.dateDecodingStrategy = .millisecondsSince1970
        self.decoder = dec
    }

    public func load() -> ShiftCalSnapshot {
        guard let data = try? Data(contentsOf: fileURL),
              let decoded = try? decoder.decode(ShiftCalSnapshot.self, from: data) else {
            return ShiftCalSnapshot()
        }
        return decoded
    }

    public func save(_ snapshot: ShiftCalSnapshot) {
        guard let data = try? encoder.encode(snapshot) else { return }
        try? data.write(to: fileURL, options: [.atomic])
    }
}
