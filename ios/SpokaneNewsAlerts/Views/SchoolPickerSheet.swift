import SwiftUI

/// The school picker (the site's SchoolsModal), opened from Settings, the Schools category and
/// Scores. Schools are chips grouped by level; tapping one picks it or drops it, saved as you go.
/// Only the list scrolls: the heading and search stay at the top, the count and Done at the bottom.
struct SchoolPickerSheet: View {
    @Environment(SchoolsStore.self) private var schools
    @Environment(PrefsStore.self) private var prefs
    @Environment(AccountStore.self) private var accounts
    @Environment(AppRouter.self) private var router
    @Environment(\.dismiss) private var dismiss

    @State private var find = ""

    var body: some View {
        let picked = prefs.prefs.schools
        VStack(alignment: .leading, spacing: 0) {
            header
                .padding(.horizontal, 20)
                .padding(.bottom, 14)
            Rectangle().fill(Palette.rule).frame(height: 1)
            ScrollView {
                list(picked: picked)
                    .padding(.horizontal, 20)
                    .padding(.bottom, 16)
            }
            .scrollDismissesKeyboard(.immediately)
            Rectangle().fill(Palette.rule).frame(height: 1)
            HStack {
                Text(picked.isEmpty ? "NONE PICKED" : "\(picked.count) PICKED")
                    .monoLabel()
                Spacer()
                Button("Done") { dismiss() }
                    .buttonStyle(ActionButtonStyle(kind: .filled))
                    .frame(width: 110)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
        }
        .padding(.top, 12)
        .background(Palette.paper.ignoresSafeArea())
        .sensoryFeedback(.selection, trigger: picked)
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("YOUR SCHOOLS").monoLabel()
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
            Text("Pick your schools")
                .appFont(.newsreader(600), size: 30, relativeTo: .title1, tracking: -0.015)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)
            Text("Their games, no-school days, dances and other events appear in your timeline at 6 AM on the day.")
                .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                .foregroundStyle(Palette.body)
            if accounts.account == nil {
                // Signed out, picks stay on this phone; signing in keeps them everywhere.
                Button {
                    router.signInAfterPickingSchools = true
                    dismiss()
                } label: {
                    (Text("Sign in").bold().foregroundStyle(Palette.ink)
                     + Text(" to keep your schools on all your devices.").foregroundStyle(Palette.body))
                        .appFont(.publicSans(400), size: 14, relativeTo: .footnote, lineHeight: 1.45)
                        .multilineTextAlignment(.leading)
                }
                .buttonStyle(.plain)
                .frame(minHeight: 44, alignment: .leading)
            }
            TextField("Find a school", text: $find)
                .appFont(.publicSans(400), size: 16, relativeTo: .body)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .padding(.horizontal, 12)
                .frame(minHeight: 44)
                .background(Palette.field, in: .rect(cornerRadius: 8))
                .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1) }
        }
    }

    @ViewBuilder
    private func list(picked: [Int]) -> some View {
        if let list = schools.schools {
            let needle = find.trimmingCharacters(in: .whitespaces).lowercased()
            let shown = list.filter { needle.isEmpty || $0.name.lowercased().contains(needle) }
            VStack(alignment: .leading, spacing: 0) {
                if shown.isEmpty {
                    EmptyNote(text: list.isEmpty ? "The school list isn't available yet." : "No school matches “\(find)”.")
                }
                ForEach(School.Level.allCases, id: \.self) { level in
                    let group = shown.filter { $0.level == level }
                    if !group.isEmpty {
                        Text(level.rawValue.uppercased())
                            .monoLabel(color: Palette.tertiary)
                            .padding(.top, 16)
                            .padding(.bottom, 8)
                        ChipFlow(spacing: 8) {
                            ForEach(group) { school in
                                SchoolChip(name: school.shortName, isPicked: picked.contains(school.id)) {
                                    toggle(school.id)
                                }
                                .accessibilityLabel(school.name)
                            }
                        }
                        .accessibilityElement(children: .contain)
                        .accessibilityLabel("\(level.rawValue) schools")
                    }
                }
            }
        } else {
            VStack(spacing: 0) {
                ForEach(0..<3, id: \.self) { _ in SkeletonRow() }
            }
        }
    }

    private func toggle(_ id: Int) {
        prefs.update { prefs in
            if prefs.schools.contains(id) {
                prefs.schools.removeAll { $0 == id }
            } else {
                prefs.schools.append(id)
            }
        }
    }
}

/// A tap-to-pick school: filled in ink when picked.
private struct SchoolChip: View {
    let name: String
    let isPicked: Bool
    let toggle: () -> Void

    var body: some View {
        Button(action: toggle) {
            Text(name)
                .appFont(.publicSans(600), size: 14, relativeTo: .subheadline)
                .foregroundStyle(isPicked ? Palette.onInk : Palette.body)
                .lineLimit(1)
                .padding(.horizontal, 13)
                .frame(minHeight: 34)
                .background(isPicked ? Palette.ink : Palette.field, in: .capsule)
                .overlay { Capsule().strokeBorder(isPicked ? Palette.ink : Palette.timelineLine, lineWidth: 1) }
                .frame(minHeight: 44)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isPicked ? [.isButton, .isSelected] : .isButton)
    }
}
