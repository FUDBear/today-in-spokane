import SwiftUI

/// Things to do in Spokane, as on the website: the kinds of event, a List / Calendar switch, then
/// either a strip of the coming days over the events day by day, or a month with the picked day's
/// events beneath it.
struct EventsView: View {
    @Environment(EventsStore.self) private var store
    @Environment(BrowseState.self) private var browse
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// A list, or a month calendar; remembered on the phone.
    @AppStorage("eventsLayout") private var layout = EventsLayout.list
    /// "Show later events" was tapped: the list runs past the first two weeks.
    @State private var showsLater = false
    /// The month the reader turned the calendar to. Nil shows the picked day's month.
    @State private var turnedMonth: Date?
    @State private var places = Places()

    private static let calendarID = "events-calendar"

    var body: some View {
        @Bindable var browse = browse
        let now = Date.now
        let today = SpokaneTime.startOfDay(for: now)
        let isCalendar = layout == .calendar
        let picked = selectedDay(today: today)
        let day = isCalendar ? picked ?? today : picked   // the calendar always has a day picked
        let kind = browse.selectedEventKind
        let searched = (store.events?.events ?? []).filter { $0.isCurrent(now: now) && $0.matches(browse.needle) }
        let ofKind = searched.filter { kind == nil || $0.kind == kind }
        // Everything the day and search let through: the kind filters count against it.
        let scoped = day.map { LocalEvents.on($0, in: searched, now: now) } ?? searched
        let groups = day.map { [EventDay(day: $0, events: LocalEvents.on($0, in: ofKind, now: now))] }
            ?? LocalEvents.byDay(ofKind, now: now)
        let shown = shownDays(groups, isOneDay: day != nil, today: today)
        let count = shown.reduce(0) { $0 + $1.events.count }
        let lastDay = LocalEvents.lastListedDay(store.events?.events ?? [], today: today)

        ScrollViewReader { scroll in
            ScreenScroll(title: "Events", section: kind?.label.uppercased() ?? "THINGS TO DO",
                         status: store.events.map { status(count: count, updatedAt: $0.updatedAt) }) {
                VStack(spacing: 0) {
                    FilterChips(allLabel: "All events", total: scoped.count,
                                items: EventKind.allCases.map { kind in
                                    FilterItem(key: kind.rawValue, label: kind.label, color: kind.color,
                                               count: scoped.filter { $0.kind == kind }.count)
                                },
                                selection: $browse.eventKind)

                    LayoutSwitch(selection: Binding { layout } set: { switchLayout(to: $0, today: today) })
                        .padding(.horizontal, 20)
                        .padding(.top, 14)

                    if isCalendar {
                        if store.events != nil, let day {
                            EventMonth(events: ofKind, today: today, lastDay: lastDay,
                                       month: Binding { month(showing: day, today: today, lastDay: lastDay) } set: { turnedMonth = $0 },
                                       picked: day) { tapped in
                                let isNewDay = !SpokaneTime.isSameDay(tapped, day) || picked == nil
                                browse.eventDay = tapped
                                guard isNewDay else { return }
                                ReaderAnalytics.filteredEvents(day: tapped)
                                bringDayIntoView(scroll)
                            }
                            .padding(.horizontal, 20)
                            .id(Self.calendarID)
                        }
                    } else {
                        DayStrip(today: today, selection: $browse.eventDay, busyDays: busyDays(ofKind, today: today))
                    }

                    Group {
                        if store.events == nil {
                            VStack(spacing: 0) {
                                ForEach(0..<3, id: \.self) { _ in SkeletonRow() }
                            }
                            .padding(.top, 18)
                        } else {
                            VStack(spacing: 0) {
                                if count == 0 {
                                    EmptyNote(text: emptyText(isOneDay: day != nil))
                                }
                                ForEach(shown.filter { !$0.events.isEmpty }) { day in
                                    VStack(spacing: 0) {
                                        DayHeading(title: LocalEvents.heading(for: day.day, today: today), count: day.events.count)
                                        EventList(events: day.events)
                                            .padding(.top, 18)
                                    }
                                    .padding(.top, 8)
                                }
                                if shown.count < groups.count {
                                    Button("Show later events") {
                                        showsLater = true
                                        ReaderAnalytics.showedLaterEvents(days: groups.count - shown.count)
                                    }
                                    .buttonStyle(ActionButtonStyle(kind: .quiet))
                                    .padding(.top, 20)
                                }
                            }
                            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).minY } action: { places.dayListTop = $0 }
                        }
                    }
                    .padding(.horizontal, 20)

                    Text("Listed from venues’ and organizers’ own pages. Times and prices can change, so check the event’s page before you go.")
                        .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
                        .foregroundStyle(Palette.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20)
                        .padding(.top, 20)
                }
            }
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { places.screenBottom = $0 }
        }
        .refreshable {
            ReaderAnalytics.refreshed()
            await store.refresh()
        }
    }

    /// The picked day, unless it has passed (the app was left open overnight).
    private func selectedDay(today: Date) -> Date? {
        browse.eventDay.flatMap { $0 >= today ? $0 : nil }
    }

    /// "12 EVENTS · 9:14 AM": how many are showing, and when the list was last read.
    private func status(count: Int, updatedAt: Date?) -> String {
        LocalEvents.plural(count) + (updatedAt.map { " · \(SpokaneTime.clockWithPeriod($0))" } ?? "")
    }

    private func emptyText(isOneDay: Bool) -> String {
        if !browse.needle.isEmpty || browse.selectedEventKind != nil { return "No events match." }
        return isOneDay ? "Nothing listed for this day." : "No events listed right now."
    }

    /// The strip's days that have something on, for its dots.
    private func busyDays(_ events: [LocalEvent], today: Date) -> Set<Date> {
        Set(DayStrip.days(from: today).filter { day in events.contains { $0.covers(day) } })
    }

    /// One picked day shows whole; the list of days shows the first two weeks, then "Show later
    /// events". Searching looks through everything.
    private func shownDays(_ days: [EventDay], isOneDay: Bool, today: Date) -> [EventDay] {
        let cutoff = SpokaneTime.calendar.date(byAdding: .day, value: LocalEvents.nearDays, to: today) ?? today
        let near = days.filter { $0.day < cutoff }
        return isOneDay || showsLater || !browse.needle.isEmpty || near.isEmpty ? days : near
    }

    /// The calendar's month: the one the reader turned to, else the picked day's, kept between
    /// this month and the last one with a listing.
    private func month(showing day: Date, today: Date, lastDay: Date) -> Date {
        let wanted = turnedMonth ?? SpokaneTime.startOfMonth(for: day)
        return min(max(wanted, SpokaneTime.startOfMonth(for: today)), SpokaneTime.startOfMonth(for: lastDay))
    }

    private func switchLayout(to new: EventsLayout, today: Date) {
        guard new != layout else { return }
        layout = new
        turnedMonth = nil
        // A day picked on the calendar that the strip does not have.
        if new == .list, let day = browse.eventDay, !DayStrip.days(from: today).contains(where: { SpokaneTime.isSameDay($0, day) }) {
            browse.eventDay = nil
        }
        ReaderAnalytics.changedEventsLayout(new)
    }

    /// A day picked on the calendar: when its events are below the screen, bring the calendar to
    /// the top so they show beneath it.
    private func bringDayIntoView(_ scroll: ScrollViewProxy) {
        guard places.dayListTop > places.screenBottom - 240 else { return }
        withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.3)) {
            scroll.scrollTo(Self.calendarID, anchor: .top)
        }
    }
}

/// Where things sit on screen. Not view state: it changes with every scroll.
private final class Places {
    var dayListTop = CGFloat.zero
    var screenBottom = CGFloat.zero
}

/// List / Calendar: the site's small segmented switch.
private struct LayoutSwitch: View {
    @Binding var selection: EventsLayout

    var body: some View {
        HStack(spacing: 2) {
            ForEach(EventsLayout.allCases) { layout in
                let isOn = layout == selection
                Button {
                    selection = layout
                } label: {
                    Text(layout.label)
                        .appFont(.publicSans(600), size: 13, relativeTo: .footnote)
                        .foregroundStyle(isOn ? Palette.onInk : Palette.secondary)
                        .padding(.horizontal, 14)
                        .frame(minHeight: 38)
                        .background(isOn ? Palette.ink : Color.clear, in: .rect(cornerRadius: 7))
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isOn ? .isSelected : [])
            }
        }
        .padding(3)
        .background(Palette.field, in: .rect(cornerRadius: 10))
        .overlay {
            RoundedRectangle(cornerRadius: 10).strokeBorder(Palette.timelineLine, lineWidth: 1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Layout")
        .sensoryFeedback(.selection, trigger: selection)
    }
}

/// A month of days (EventMonth on the site, its phone layout): each day shows a dot per kind of
/// event on and how many. Tapping a day picks it; its events are listed beneath the month.
struct EventMonth: View {
    /// The listed events the filters let through.
    let events: [LocalEvent]
    let today: Date
    /// The last day anything is listed on: later days can't be picked.
    let lastDay: Date
    /// The first of the month shown.
    @Binding var month: Date
    let picked: Date
    let onPick: (Date) -> Void

    private static let weekdays = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]

    /// The month's weeks, Sunday first; nil pads the first and last.
    static func weeks(of month: Date) -> [[Date?]] {
        let calendar = SpokaneTime.calendar
        let length = calendar.range(of: .day, in: .month, for: month)?.count ?? 30
        var cells = [Date?](repeating: nil, count: calendar.component(.weekday, from: month) - 1)
        cells += (0..<length).map { calendar.date(byAdding: .day, value: $0, to: month) }
        cells += [Date?](repeating: nil, count: (7 - cells.count % 7) % 7)
        return stride(from: 0, to: cells.count, by: 7).map { Array(cells[$0..<$0 + 7]) }
    }

    var body: some View {
        let weeks = Self.weeks(of: month)
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                turn(by: -1, isOff: month <= SpokaneTime.startOfMonth(for: today))
                Text(SpokaneTime.monthYear(month))
                    .appFont(.newsreader(600), size: 22, relativeTo: .title2)
                    .foregroundStyle(Palette.ink)
                    .frame(maxWidth: .infinity)
                    .accessibilityAddTraits(.isHeader)
                turn(by: 1, isOff: month >= SpokaneTime.startOfMonth(for: lastDay))
            }
            .padding(.horizontal, -4)
            .padding(.top, 12)
            .padding(.bottom, 6)

            VStack(spacing: 0) {
                HStack(spacing: 0) {
                    ForEach(Self.weekdays, id: \.self) { weekday in
                        Text(weekday)
                            .appFont(.plexMono, size: 10, relativeTo: .caption2, tracking: 0.08)
                            .foregroundStyle(Palette.secondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                            .modifier(CellRules())
                    }
                }
                .accessibilityHidden(true)
                ForEach(weeks.indices, id: \.self) { week in
                    HStack(spacing: 0) {
                        ForEach(0..<7, id: \.self) { column in
                            cell(weeks[week][column])
                                .modifier(CellRules())
                        }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
            .overlay(alignment: .top) { Rectangle().fill(Palette.ink).frame(height: 1) }
            .overlay(alignment: .leading) { Rectangle().fill(Palette.rule).frame(width: 1) }

            if SpokaneTime.isSameDay(month, SpokaneTime.startOfMonth(for: lastDay)) {
                Text("Events are listed through \(SpokaneTime.weekdayDate(lastDay)).")
                    .appFont(.publicSans(400), size: 12, relativeTo: .caption1)
                    .foregroundStyle(Palette.tertiary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.top, 10)
            }
        }
        .sensoryFeedback(.selection, trigger: picked)
    }

    private func turn(by months: Int, isOff: Bool) -> some View {
        Button {
            month = SpokaneTime.startOfMonth(for: month, shiftedBy: months)
        } label: {
            Image(systemName: months < 0 ? "chevron.left" : "chevron.right")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(Palette.ink)
                .frame(width: 36, height: 36)
                .overlay {
                    RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1)
                }
                .frame(width: 44, height: 44)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .disabled(isOff)
        .opacity(isOff ? 0.3 : 1)
        .accessibilityLabel(months < 0 ? "Earlier month" : "Later month")
    }

    @ViewBuilder
    private func cell(_ day: Date?) -> some View {
        if let day {
            // Before today is over; after the last listing is not listed yet.
            let isListed = day >= today && day <= lastDay
            let on = isListed ? LocalEvents.sorted(events.filter { $0.covers(day) }, on: day) : []
            let isToday = SpokaneTime.isSameDay(day, today)
            let isPicked = SpokaneTime.isSameDay(day, picked)
            Button {
                onPick(day)
            } label: {
                VStack(spacing: 5) {
                    Text(SpokaneTime.dayNumber(day))
                        .appFont(.publicSans(600), size: 13, relativeTo: .footnote)
                        .monospacedDigit()
                        .foregroundStyle(isToday ? Palette.onInk : isListed ? Palette.ink : Palette.tertiary.opacity(0.6))
                        .frame(minWidth: 24, minHeight: 24)
                        .background(isToday ? Palette.ink : Color.clear, in: .capsule)
                    if !on.isEmpty {
                        KindDots(kinds: on.map(\.kind).reduce(into: []) { if !$0.contains($1) { $0.append($1) } }, count: on.count)
                    }
                }
                .padding(.top, 5)
                .padding(.bottom, 6)
                .padding(.horizontal, 2)
                // A week already over is a short row.
                .frame(maxWidth: .infinity, minHeight: isListed ? 58 : 0, maxHeight: .infinity, alignment: .top)
                .background(isPicked ? Palette.card : Color.clear)
                .overlay {
                    if isPicked { Rectangle().strokeBorder(Palette.ink, lineWidth: 2) }
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .disabled(!isListed)
            .accessibilityLabel("\(SpokaneTime.weekdayDate(day))\(isToday ? ", today" : ""), \(LocalEvents.plural(on.count).lowercased())")
            .accessibilityAddTraits(isPicked ? .isSelected : [])
        } else {
            Palette.card.opacity(0.5)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .accessibilityHidden(true)
        }
    }
}

/// A rule on the right and bottom of each cell of the month (the grid draws its own top and left).
private struct CellRules: ViewModifier {
    func body(content: Content) -> some View {
        content
            .overlay(alignment: .trailing) { Rectangle().fill(Palette.rule).frame(width: 1) }
            .overlay(alignment: .bottom) { Rectangle().fill(Palette.rule).frame(height: 1) }
    }
}

/// A dot for each kind of event on a day (as many as fit, four at most) and how many events.
private struct KindDots: View {
    let kinds: [EventKind]
    let count: Int

    var body: some View {
        ViewThatFits(in: .horizontal) {
            ForEach(Array(stride(from: min(kinds.count, 4), through: 1, by: -1)), id: \.self) { shown in
                HStack(spacing: 3) {
                    ForEach(kinds.prefix(shown)) { kind in
                        Circle()
                            .fill(kind.color)
                            .frame(width: 6, height: 6)
                    }
                    Text("\(count)")
                        .appFont(.publicSans(600), size: 11, relativeTo: .caption2)
                        .monospacedDigit()
                        .foregroundStyle(Palette.secondary)
                        .padding(.leading, 1)
                }
                .fixedSize()
            }
        }
    }
}

/// "SATURDAY, NOVEMBER 21 … 6 EVENTS" over a day's events (the sub-rule, inside the list's margins).
struct DayHeading: View {
    let title: String
    let count: Int

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(title)
                Spacer(minLength: 12)
                Text(LocalEvents.plural(count))
            }
            .monoLabel()
            .lineLimit(1)
            .padding(.vertical, 9)
            Rectangle()
                .fill(Palette.ink)
                .frame(height: 1)
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

/// The next two weeks, a day per cell. Tapping one shows only that day; tapping it again shows them all.
struct DayStrip: View {
    let today: Date
    @Binding var selection: Date?
    /// Days with at least one event get a dot.
    let busyDays: Set<Date>

    static func days(from today: Date) -> [Date] {
        (0..<LocalEvents.nearDays).compactMap { SpokaneTime.calendar.date(byAdding: .day, value: $0, to: today) }
    }

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                ForEach(Self.days(from: today), id: \.self) { day in
                    cell(day)
                }
            }
            .padding(.horizontal, 16)
        }
        .padding(.top, 12)
        .sensoryFeedback(.selection, trigger: selection)
    }

    private func cell(_ day: Date) -> some View {
        let isSelected = selection.map { SpokaneTime.isSameDay($0, day) } ?? false
        let isToday = SpokaneTime.isSameDay(day, today)
        let isBusy = busyDays.contains(day)
        return Button {
            selection = isSelected ? nil : day
            ReaderAnalytics.filteredEvents(day: isSelected ? nil : day)
        } label: {
            VStack(spacing: 5) {
                Text(SpokaneTime.weekdayShort(day))
                    .appFont(.plexMono, size: 10, relativeTo: .caption2, tracking: 0.06)
                    .foregroundStyle(isToday ? Palette.ink : Palette.secondary)
                Text(SpokaneTime.dayNumber(day))
                    .appFont(.newsreader(isSelected || isToday ? 600 : 500), size: 18, relativeTo: .title3)
                    .foregroundStyle(isSelected ? Palette.onInk : (isBusy ? Palette.ink : Palette.tertiary))
                    .frame(width: 38, height: 38)
                    .background(isSelected ? Palette.ink : Color.clear, in: .circle)
                    .overlay {
                        if isToday && !isSelected {
                            Circle().strokeBorder(Palette.ink, lineWidth: 1.5)
                        }
                    }
                Circle()
                    .fill(isBusy ? Palette.ink : Color.clear)
                    .frame(width: 4, height: 4)
            }
            .frame(width: 46)
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(SpokaneTime.weekdayDate(day) + (isToday ? ", today" : ""))
        .accessibilityValue(isBusy ? "Has events" : "Nothing listed")
        .accessibilityHint(isSelected ? "Shows every day again" : "Shows only this day")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// Rows that open the event's screen when tapped.
struct EventList: View {
    let events: [LocalEvent]

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(events) { event in
                NavigationLink(value: event.id) {
                    EventRow(event: event)
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// An event kind's icon in white on a circle of its color.
struct EventBadge: View {
    let kind: EventKind
    var diameter: CGFloat = 38
    var iconSize: CGFloat = 23

    var body: some View {
        Circle()
            .fill(kind.color)
            .frame(width: diameter, height: diameter)
            .overlay {
                Image(kind.iconName)
                    .resizable()
                    .renderingMode(.template)
                    .frame(width: iconSize, height: iconSize)
                    .foregroundStyle(.white)
            }
            .accessibilityHidden(true)
    }
}

/// A timeline row for an event: when and what kind, its name, then where and the price.
struct EventRow: View {
    let event: LocalEvent

    /// The time as VoiceOver should say it; nothing for a date-only listing of one day.
    private var spokenTime: String {
        if event.isAllDay { return event.isMultiDay ? "Through \(SpokaneTime.weekdayDate(event.lastDay))" : "" }
        let start = SpokaneTime.clockWithPeriod(event.start)
        return event.end.map { "\(start) to \(SpokaneTime.clockWithPeriod($0))" } ?? start
    }

    var body: some View {
        HStack(alignment: .top, spacing: TimelineMetrics.railGap) {
            Color.clear
                .frame(width: TimelineMetrics.railWidth, height: TimelineMetrics.railWidth)

            VStack(alignment: .leading, spacing: 6) {
                Text(event.metaLine)
                    .monoLabel()
                Text(event.title)
                    .appFont(.newsreader(500), size: 19, relativeTo: .title3, tracking: -0.01, lineHeight: 1.22)
                    .foregroundStyle(Palette.ink)
                    .lineLimit(2)
                if !event.placeLine.isEmpty {
                    Text(event.placeLine)
                        .appFont(.publicSans(400), size: 13, relativeTo: .footnote)
                        .foregroundStyle(Palette.secondary)
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
            }
            .multilineTextAlignment(.leading)
            .padding(.top, 7)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(alignment: .topLeading) {
            TimelineRail { EventBadge(kind: event.kind) }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
        .accessibilityLabel([event.kind.label, event.title, event.placeLine, spokenTime]
            .filter { !$0.isEmpty }.joined(separator: ". "))
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        EventsView()
    }
    .environment(EventsStore.preview)
    .environment(AlertsStore.preview)
    .environment(BrowseState())
    .environment(AppRouter())
}

extension EventsStore {
    static var preview: EventsStore {
        let store = EventsStore(source: .fixed(SampleData.events))
        store.start()
        return store
    }
}
#endif
