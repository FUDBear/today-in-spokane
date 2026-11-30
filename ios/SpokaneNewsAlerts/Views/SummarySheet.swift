import SwiftUI

/// The stories in a tapped summary notification ("Spokane this morning"), top first. Each opens its
/// story, as in the timeline.
struct SummarySheet: View {
    let summary: AppRouter.Summary

    @Environment(AlertsStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    @State private var alerts: [NewsAlert] = []
    @State private var isLoading = true

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text("SUMMARY").monoLabel()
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
                    .padding(.horizontal, 20)
                    Text(summary.title)
                        .appFont(.newsreader(600), size: 30, relativeTo: .title1, tracking: -0.015)
                        .foregroundStyle(Palette.ink)
                        .padding(.horizontal, 20)
                    Rectangle().fill(Palette.ink).frame(height: 2)
                        .padding(.horizontal, 20)
                        .padding(.top, 12)
                        .padding(.bottom, 18)

                    if isLoading {
                        ProgressView().frame(maxWidth: .infinity).padding(.top, 40)
                    } else if alerts.isEmpty {
                        EmptyNote(text: "These stories are no longer available.")
                            .padding(.horizontal, 20)
                    } else {
                        TimelineList(alerts: alerts)
                            .padding(.horizontal, 20)
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .background(Palette.paper.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: NewsAlert.ID.self) { alertID in
                StoryDetailView(alertID: alertID)
                    .toolbar(.visible, for: .navigationBar)
                    .environment(\.storyOpenSource, .notification)   // opened from the summary notification
            }
        }
        .task(id: summary.id) {
            var found: [NewsAlert] = []
            for id in summary.alertIDs {
                if let alert = await store.alert(withID: id) { found.append(alert) }
            }
            alerts = found
            isLoading = false
        }
    }
}
