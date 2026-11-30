import SwiftUI

/// "Report error" on a story or road closure (the site's ReportError window): what's wrong, as
/// chips (several allowed), an optional note, then Send report and a thank-you.
struct ReportErrorSheet: View {
    let report: ErrorReport
    /// The story it is about, for usage statistics (nil for road closures).
    var alert: NewsAlert? = nil

    @Environment(\.dismiss) private var dismiss
    @State private var picked: Set<String> = []
    @State private var message = ""
    @State private var state = SendState.editing
    @FocusState private var isWriting: Bool

    private enum SendState { case editing, sending, sent, failed }

    private var canSend: Bool { ErrorReport.canSend(reasons: picked, message: message) && state != .sending }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text("REPORT AN ERROR").monoLabel()
                    Spacer()
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 16, weight: .medium))
                            .foregroundStyle(Palette.secondary)
                            .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Close")
                }
                if state == .sent {
                    thanks
                } else {
                    form
                }
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Palette.paper.ignoresSafeArea())
        .sensoryFeedback(.success, trigger: state == .sent)
    }

    private var thanks: some View {
        VStack(alignment: .leading, spacing: 16) {
            title("Thanks")
            Text("We'll take a look and fix it.")
                .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                .foregroundStyle(Palette.body)
            Button("Done") { dismiss() }
                .buttonStyle(ActionButtonStyle(kind: .filled))
        }
    }

    private var form: some View {
        VStack(alignment: .leading, spacing: 16) {
            title("What's wrong?")
            Text(report.headline)
                .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                .foregroundStyle(Palette.secondary)
                .lineLimit(3)

            ChipFlow(spacing: 8) {
                ForEach(report.reasons) { reason in
                    let isOn = picked.contains(reason.key)
                    Button(reason.label) {
                        if isOn { picked.remove(reason.key) } else { picked.insert(reason.key) }
                    }
                    // One weight either way, so picking a chip never re-wraps the rows.
                    .appFont(.publicSans(500), size: 14, relativeTo: .subheadline)
                    .foregroundStyle(isOn ? Palette.onInk : Palette.ink)
                    .padding(.horizontal, 14)
                    .frame(minHeight: 36)
                    .background(isOn ? Palette.ink : Color.clear, in: .capsule)
                    .overlay { Capsule().strokeBorder(isOn ? Color.clear : Palette.timelineLine) }
                    .contentShape(.capsule)
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(isOn ? .isSelected : [])
                    .sensoryFeedback(.selection, trigger: isOn)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityLabel("What's wrong")

            VStack(alignment: .leading, spacing: 6) {
                Text("Anything else? (optional)")
                    .appFont(.publicSans(600), size: 14, relativeTo: .footnote)
                    .foregroundStyle(Palette.ink)
                TextField("What should it say?", text: $message, axis: .vertical)
                    .lineLimit(4...8)
                    .focused($isWriting)
                    .appFont(.publicSans(400), size: 16, relativeTo: .body)
                    .foregroundStyle(Palette.ink)
                    .padding(12)
                    .background(Palette.field, in: .rect(cornerRadius: 8))
                    .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1) }
                    .onChange(of: message) { _, text in
                        if text.count > ErrorReport.messageLimit { message = String(text.prefix(ErrorReport.messageLimit)) }
                    }
            }

            if state == .failed {
                Text("Couldn't send the report. Please try again.")
                    .appFont(.publicSans(400), size: 14, relativeTo: .footnote)
                    .foregroundStyle(Palette.accent)
            }

            Button(state == .sending ? "Sending…" : "Send report") { send() }
                .buttonStyle(ActionButtonStyle(kind: .filled))
                .disabled(!canSend)
                .opacity(canSend ? 1 : 0.5)
        }
    }

    private func title(_ text: String) -> some View {
        Text(text)
            .appFont(.newsreader(600), size: 30, relativeTo: .title1, tracking: -0.015)
            .foregroundStyle(Palette.ink)
            .accessibilityAddTraits(.isHeader)
    }

    private func send() {
        guard canSend else { return }
        isWriting = false
        state = .sending
        Task {
            do {
                try await report.send(reasons: picked, message: message)
                ReaderAnalytics.reportedError(report, reasons: report.reasons.map(\.key).filter(picked.contains), alert: alert)
                state = .sent
            } catch {
                state = .failed
            }
        }
    }
}

/// Lays chips out left to right, wrapping onto new lines (the site's flex-wrap).
struct ChipFlow: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let rows = rows(width: proposal.width ?? .infinity, subviews: subviews)
        let height = rows.reduce(0) { $0 + $1.height } + spacing * CGFloat(max(rows.count - 1, 0))
        let width = rows.map(\.width).max() ?? 0
        return CGSize(width: proposal.width ?? width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for row in rows(width: bounds.width, subviews: subviews) {
            var x = bounds.minX
            for index in row.indices {
                let size = subviews[index].sizeThatFits(.unspecified)
                subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
                x += size.width + spacing
            }
            y += row.height + spacing
        }
    }

    private struct Row { var indices: [Int] = []; var width: CGFloat = 0; var height: CGFloat = 0 }

    private func rows(width: CGFloat, subviews: Subviews) -> [Row] {
        var rows = [Row()]
        for index in subviews.indices {
            let size = subviews[index].sizeThatFits(.unspecified)
            let needed = rows[rows.count - 1].indices.isEmpty ? size.width : rows[rows.count - 1].width + spacing + size.width
            if needed > width, !rows[rows.count - 1].indices.isEmpty {
                rows.append(Row())
            }
            var row = rows[rows.count - 1]
            row.width = row.indices.isEmpty ? size.width : row.width + spacing + size.width
            row.height = max(row.height, size.height)
            row.indices.append(index)
            rows[rows.count - 1] = row
        }
        return rows
    }
}
