import EventKit
import EventKitUI
import SwiftUI

/// One event: what, when and where, the listing's own description, and its page on the site it
/// was listed on. "Add to calendar" puts it in the phone's calendar.
struct EventDetailView: View {
    let eventID: LocalEvent.ID

    @Environment(EventsStore.self) private var store

    /// The last copy shown, so the page stays put if the event leaves the list while it's open.
    @State private var shown: LocalEvent?

    private var event: LocalEvent? {
        store.event(withID: eventID) ?? shown
    }

    var body: some View {
        ScrollView {
            Group {
                if let event {
                    EventContent(event: event)
                } else if store.events != nil {
                    EmptyNote(text: "This event is no longer listed.")
                } else {
                    ProgressView()
                        .frame(maxWidth: .infinity)
                        .padding(.top, 80)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 32)
        }
        .hidingTopScrollEdgeEffect()
        .overlay { StatusBarFade() }
        .background(Palette.paper.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackgroundVisibility(.hidden, for: .navigationBar)
        .onChange(of: store.event(withID: eventID), initial: true) { _, latest in
            if let latest { shown = latest }
        }
        .task(id: eventID) {
            store.start()   // opened from a link before the Events tab was
            if let event { ReaderAnalytics.openedEvent(event) }
        }
    }
}

private struct EventContent: View {
    let event: LocalEvent

    @Environment(\.openURL) private var openURL

    @State private var isAddingToCalendar = false
    @State private var isSharing = false
    /// The reader added it to their calendar from this screen.
    @State private var isAdded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                EventBadge(kind: event.kind, diameter: 28, iconSize: 18)
                Text(event.kind.label.uppercased())
                    .monoLabel()
            }

            Text(event.title)
                .appFont(.newsreader(600), size: 26, relativeTo: .title1, tracking: -0.015, lineHeight: 1.15)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)

            VStack(spacing: 0) {
                fact("WHEN", event.whenLine, note: event.timesAreOnItsPage ? "times on the event page" : nil)
                if !event.whereLines.isEmpty {
                    fact("WHERE", event.whereLines.joined(separator: "\n"))
                }
                if let price = event.price {
                    fact("PRICE", price)
                }
            }
            .overlay(alignment: .top) { Rectangle().fill(Palette.rule).frame(height: 1) }

            if !event.details.isEmpty {
                Text(event.details)
                    .appFont(.publicSans(400), size: 16, relativeTo: .body, lineHeight: 1.55)
                    .foregroundStyle(Palette.body)
            }

            if let location = event.location {
                SpotMap(location: location, color: event.kind.color, label: event.venue.isEmpty ? event.title : event.venue)
                    .frame(height: 220)
                    .clipShape(.rect(cornerRadius: 12))
            }

            if !event.source.isEmpty {
                SourceBlock(heading: "LISTED BY", text: event.source)
            }

            VStack(spacing: 10) {
                if let url = event.url {
                    OutboundLink(kind: "event_page", url: url, about: ReaderAnalytics.eventParameters(event)) { Text("Event page") }
                        .buttonStyle(ActionButtonStyle(kind: .filled))
                }
                Button {
                    isAddingToCalendar = true
                } label: {
                    HStack(spacing: 8) {
                        Image("tab-events")
                            .resizable()
                            .frame(width: 16, height: 16)
                        Text(isAdded ? "Added to calendar" : "Add to calendar")
                    }
                }
                .buttonStyle(ActionButtonStyle(kind: .outlined))
                .sensoryFeedback(.success, trigger: isAdded) { _, added in added }

                Button("Share") { isSharing = true }
                    .buttonStyle(ActionButtonStyle(kind: .quiet))

                if let maps = event.mapsURL {
                    Button("Open in Maps") {
                        ReaderAnalytics.openedLink(kind: "map", url: maps)
                        openURL(maps)
                    }
                    .buttonStyle(ActionButtonStyle(kind: .quiet))
                }
            }
            .padding(.top, 2)

            Text("Times and prices can change. Check the event’s page before you go.")
                .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
                .foregroundStyle(Palette.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sheet(isPresented: $isAddingToCalendar) {
            CalendarSheet(event: event) {
                isAdded = true
                ReaderAnalytics.addedToCalendar(event)
            }
                .ignoresSafeArea()
        }
        .sheet(isPresented: $isSharing) {
            // The event on the website, as a story's Share sends the story there.
            ActivitySheet(items: [event.title, event.siteURL]) { ReaderAnalytics.shared(event) }
                .presentationDetents([.medium, .large])
                .ignoresSafeArea()
        }
    }

    /// "WHEN / Saturday, November 21 · 7:00 PM", with a rule under it. A note follows the value
    /// in a lighter color ("· times on the event page").
    private func fact(_ label: String, _ value: String, note: String? = nil) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .monoLabel()
            (Text(value).foregroundStyle(Palette.ink)
                + Text(note.map { " · \($0)" } ?? "").foregroundStyle(Palette.secondary))
                .appFont(.publicSans(600), size: 15, relativeTo: .subheadline, lineHeight: 1.35)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .accessibilityElement(children: .combine)
    }
}

/// The system's "New Event" screen, filled in. It runs outside the app, so the app never asks to
/// read the reader's calendar: the reader looks it over and taps Add.
private struct CalendarSheet: UIViewControllerRepresentable {
    let event: LocalEvent
    let onAdded: () -> Void

    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator {
        Coordinator(onAdded: onAdded) { dismiss() }
    }

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let store = EKEventStore()
        let controller = EKEventEditViewController()
        controller.eventStore = store
        controller.event = Self.calendarEvent(for: event, in: store)
        controller.editViewDelegate = context.coordinator
        return controller
    }

    func updateUIViewController(_ controller: EKEventEditViewController, context: Context) {}

    static func calendarEvent(for event: LocalEvent, in store: EKEventStore) -> EKEvent {
        let entry = EKEvent(eventStore: store)
        entry.title = event.title
        entry.startDate = event.isAllDay ? SpokaneTime.startOfDay(for: event.start) : event.start
        entry.endDate = event.calendarEnd
        entry.isAllDay = event.isAllDay
        entry.timeZone = event.isAllDay ? nil : SpokaneTime.timeZone
        entry.location = event.whereLines.isEmpty ? nil : event.whereLines.joined(separator: ", ")
        entry.url = event.url
        entry.notes = event.details.isEmpty ? nil : event.details
        return entry
    }

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let onAdded: () -> Void
        let close: () -> Void

        init(onAdded: @escaping () -> Void, close: @escaping () -> Void) {
            self.onAdded = onAdded
            self.close = close
        }

        func eventEditViewController(_ controller: EKEventEditViewController, didCompleteWith action: EKEventEditViewAction) {
            if action == .saved { onAdded() }
            close()
        }
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        EventDetailView(eventID: SampleData.events.events.first?.id ?? "")
    }
    .environment(EventsStore.preview)
    .environment(AppRouter())
}
#endif
