import Foundation

/// Reports heard on public safety radio, from `meta/reports` (written by the PC's scanner step,
/// scanner_alerts.py). Unconfirmed by nature: the wording is built by code from a fixed set of
/// incident types and checked streets, never the radio transcript. They are shown in the Now
/// timeline among the stories, filed under a real category with a SCANNER tag (reportsByDay in data.js).
struct ScannerReports: Equatable {
    var reports: [ScannerReport]

    static let empty = ScannerReports(reports: [])

    /// Shown when a report is opened (REPORT_NOTE in data.js).
    static let note = "Heard on police, fire and State Patrol dispatch radio and transcribed by software. "
        + "Unconfirmed: a call can be cancelled, misheard or turn out to be nothing."

    init(fields: [String: Any]) {
        let entries = fields["reports"] as? [[String: Any]] ?? []
        reports = entries.compactMap(ScannerReport.init(fields:))
    }

    init(reports: [ScannerReport]) {
        self.reports = reports
    }

    /// The reports as timeline entries, by Spokane day ID.
    var entriesByDay: [String: [NewsAlert]] {
        Dictionary(grouping: reports.map(\.timelineEntry)) { $0.day ?? "" }
    }
}

struct ScannerReport: Identifiable, Equatable {
    let id: String
    var time: Date
    var type: String
    var text: String
    /// "Spokane", "Spokane County", "Spokane area".
    var area: String
    /// Where it is, when the PC could place the corner or block it names.
    var location: RoadAlert.Location?
    /// The PC's fixed-wording summary line, e.g. "Near The Y · Heard on fire dispatch · Avoid the
    /// area so crews can work" (neighborhood, which dispatch, radio calls, advice). May be empty.
    var details: String
    /// The whole street as encoded polylines when no exact spot was given (see `StreetLine`).
    var line: [String]

    init(id: String, time: Date, type: String, text: String, area: String = "", location: RoadAlert.Location? = nil,
         details: String = "", line: [String] = []) {
        self.id = id
        self.time = time
        self.type = type
        self.text = text
        self.area = area
        self.location = location
        self.details = details
        self.line = line
    }

    init?(fields: [String: Any]) {
        guard let text = (fields["text"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty,
              let time = (fields["ts"] as? String).flatMap(SpokaneTime.parseISO) ?? (fields["ts"] as? Date)
        else { return nil }
        self.text = text
        self.time = time
        id = fields["id"] as? String ?? "\(time.timeIntervalSince1970)-\(text)"
        type = fields["type"] as? String ?? ""
        area = (fields["area"] as? String) ?? ""
        location = RoadAlert.Location(latitude: (fields["lat"] as? NSNumber)?.doubleValue,
                                      longitude: (fields["lng"] as? NSNumber)?.doubleValue)
        details = (fields["details"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        line = (fields["line"] as? [Any] ?? []).compactMap { $0 as? String }.filter { !$0.isEmpty }
    }

    /// The story screen's text: the summary line, a blank line, then the radio note (reportsByDay).
    var summary: String {
        details.isEmpty ? ScannerReports.note : "\(details)\n\n\(ScannerReports.note)"
    }

    /// How the report appears in the timeline: under its real category (a crash under Traffic),
    /// with its summary line as the preview under the headline.
    var timelineEntry: NewsAlert {
        let category = AlertCategory(reportType: type)
        return NewsAlert(id: id, category: category, time: time, label: category.label, title: text, pushText: nil,
                         summary: summary, source: "Heard on dispatch radio", sourceNote: nil,
                         sourceURL: nil, isBreaking: false, imageURL: nil, location: area.isEmpty ? nil : area,
                         isUpdate: false, day: Backend.dayID(for: time), tag: .scanner, coordinate: location,
                         streetLine: location == nil && !line.isEmpty ? line : nil, icon: EntryIcon.report(type: type))
    }
}
