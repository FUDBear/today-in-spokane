import SwiftUI

/// The website's Settings tab (account, what appears in the feed, about), plus the app's push
/// notification choices.
struct SettingsView: View {
    @Environment(AccountStore.self) private var accounts
    @Environment(PrefsStore.self) private var prefs
    @Environment(AlertPreferences.self) private var pushPreferences
    @Environment(PushManager.self) private var push
    @Environment(LocationReader.self) private var locations
    @Environment(AppRouter.self) private var router
    @Environment(SchoolsStore.self) private var schools
    @Environment(\.openURL) private var openURL

    // Shared with the notification extension, which applies them to each incoming push.
    @AppStorage(NotificationSettings.Key.quietHoursOn, store: NotificationSettings.defaults)
    private var quietHoursOn = false
    @AppStorage(NotificationSettings.Key.quietHoursStart, store: NotificationSettings.defaults)
    private var quietHoursStart = QuietHours.defaultStart
    @AppStorage(NotificationSettings.Key.quietHoursEnd, store: NotificationSettings.defaults)
    private var quietHoursEnd = QuietHours.defaultEnd

    @State private var isConfirmingDelete = false
    @State private var isDeleting = false
    @State private var accountMessage: String?
    @State private var isPickingSpot = false
    @State private var isDraggingRange = false

    var body: some View {
        ScreenScroll(title: "Settings", section: "ACCOUNT", isNewsScreen: false) {
            VStack(alignment: .leading, spacing: 0) {
                account
                    .padding(.horizontal, 20)

                SubRule(leading: "ALERTS",
                        trailing: "\(prefs.prefs.shownCategoryCount) OF \(AlertCategory.allCases.count) CATEGORIES")
                    .padding(.top, 32)
                Group {
                    note("Choose what appears in your feed.")
                    ForEach(AlertCategory.allCases) { category in
                        SettingsToggle(label: category.label, color: category.color, isOn: Binding {
                            prefs.prefs.shows(category)
                        } set: { isOn in
                            prefs.update { $0.categories[category.rawValue] = isOn }
                            ReaderAnalytics.changedSetting("category_\(category.rawValue)", isOn: isOn)
                        })
                    }
                }
                .padding(.horizontal, 20)

                SubRule(leading: "PUSH NOTIFICATIONS").padding(.top, 32)
                Group {
                    if push.authorization == .denied {
                        notificationsOffNotice
                    }
                    SettingsToggle(label: "Daily summary",
                                   note: "The day’s top 3 stories, at 7 PM.",
                                   isOn: Binding {
                        pushPreferences.summariesOn
                    } set: { isOn in
                        pushPreferences.setSummaries(on: isOn)
                        pushChanged("daily_summaries", isOn: isOn)
                    })
                    SettingsToggle(label: "Morning weather", note: "The day’s forecast, every day at 6:00 AM.",
                                   isOn: Binding {
                        pushPreferences.forecastOn
                    } set: { isOn in
                        pushPreferences.setForecast(on: isOn)
                        pushChanged("morning_forecast", isOn: isOn)
                    })
                    // Whose lunch follows the picked schools: an elementary and a high school picked
                    // means both menus, in the timeline and (with this on) as notifications.
                    SettingsToggle(label: "School lunch",
                                   note: "Today’s lunch at 6:30 AM on school days, for the schools you picked.",
                                   isOn: Binding {
                        pushPreferences.lunchOn
                    } set: { isOn in
                        pushPreferences.setLunch(on: isOn)
                        pushChanged("notify_school_lunch", isOn: isOn)
                        // Nothing to notify about until schools are picked.
                        if isOn && prefs.prefs.schools.isEmpty { router.isPickingSchools = true }
                    })
                    // A switch per team: a Gonzaga basketball fan may not want EWU football.
                    note("Game day: when these teams play on TV, at 8 AM that day.")
                        .padding(.top, 8)
                    ForEach(GameDayTeam.allCases) { team in
                        SettingsToggle(label: team.label, color: AlertCategory.sports.color, isOn: Binding {
                            pushPreferences.isOn(team)
                        } set: { isOn in
                            pushPreferences.set(team, on: isOn)
                            pushChanged("game_day_\(team.rawValue)", isOn: isOn)
                        })
                    }
                    note("Breaking news in these categories, as it happens.")
                        .padding(.top, 8)
                    ForEach(AlertCategory.pushable) { category in
                        SettingsToggle(label: category.label, color: category.color, isOn: pushBinding(for: category))
                    }
                    SettingsToggle(label: "Only alerts near me",
                                   note: "Breaking alerts within a range you pick, plus ones for the whole area. Your location stays on this phone.",
                                   isOn: Binding {
                        pushPreferences.nearMe.isOn
                    } set: { isOn in
                        pushPreferences.updateNearMe { $0.isOn = isOn }
                        push.syncTopics()
                        ReaderAnalytics.changedSetting("near_me", isOn: isOn)
                        if isOn { refreshLocation() }
                    })
                    .padding(.top, 12)
                    if pushPreferences.nearMe.isOn {
                        nearMeOptions
                    }
                    SettingsToggle(label: "Quiet hours", note: "Summaries and routine alerts arrive silently. Breaking alerts still make a sound.",
                                   isOn: $quietHoursOn)
                        .padding(.top, 12)
                    if quietHoursOn {
                        quietHoursTimes
                    }
                }
                .padding(.horizontal, 20)

                SubRule(leading: "SCHOOLS", trailing: prefs.prefs.schools.isEmpty ? nil : "\(prefs.prefs.schools.count) PICKED")
                    .padding(.top, 32)
                schoolSettings
                    .padding(.horizontal, 20)

                SubRule(leading: "APPEARANCE").padding(.top, 32)
                Picker("Appearance", selection: Binding {
                    prefs.prefs.appTheme
                } set: { theme in
                    prefs.update { $0.theme = theme.rawValue }
                    ReaderAnalytics.changedSetting("theme", value: theme.rawValue)
                }) {
                    ForEach(AppTheme.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 20)
                .padding(.vertical, 16)

                SubRule(leading: "ABOUT").padding(.top, 32)
                note("Short summaries of what is being reported around Spokane. Spot a mistake? Use Report error on the story.")
                    .padding(.horizontal, 20)
                OutboundLink(kind: "privacy_policy", url: Backend.privacyURL) {
                    Text("Privacy policy")
                        .underline()
                        .appFont(.publicSans(400), size: 15, relativeTo: .body)
                        .foregroundStyle(Palette.body)
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityHint("Opens the privacy policy in Safari")
                .padding(.horizontal, 20)
                .padding(.bottom, 32)
            }
        }
        .sheet(isPresented: $isPickingSpot) {
            NearMeMapPicker(start: pushPreferences.nearMe.pinned ?? pushPreferences.nearMe.lastLocation,
                            miles: pushPreferences.nearMe.miles) { spot in
                pushPreferences.updateNearMe { $0.pinned = spot }
                push.syncTopics()
            }
        }
        .confirmationDialog("Delete your account and saved stories?", isPresented: $isConfirmingDelete, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { deleteAccount() }
            Button("Cancel", role: .cancel) {}
        }
    }

    @ViewBuilder
    private var account: some View {
        if let account = accounts.account {
            VStack(alignment: .leading, spacing: 14) {
                (Text("Signed in as ") + Text(account.email ?? "your Apple ID").bold()
                    + Text(". Your saved stories and these settings follow you to any device."))
                    .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                    .foregroundStyle(Palette.body)
                    .padding(.top, 14)
                HStack(spacing: 10) {
                    Button("Sign out") {
                        accountMessage = nil
                        try? accounts.signOut()
                    }
                    .buttonStyle(ActionButtonStyle(kind: .outlined))
                    Button(isDeleting ? "Deleting…" : "Delete account") { isConfirmingDelete = true }
                        .buttonStyle(ActionButtonStyle(kind: .quiet))
                        .foregroundStyle(Palette.accent)
                        .disabled(isDeleting)
                }
                if let accountMessage {
                    Text(accountMessage)
                        .appFont(.publicSans(400), size: 14, relativeTo: .footnote)
                        .foregroundStyle(Palette.accent)
                }
            }
        } else {
            VStack(alignment: .leading, spacing: 14) {
                note("Sign in to save stories and keep these settings on all your devices. Reading the news never needs an account.")
                Button("Sign in or create an account") { router.isSigningIn = true }
                    .buttonStyle(ActionButtonStyle(kind: .filled))
                    .disabled(accounts.isChecking)
            }
        }
    }

    /// The schools whose calendars feed the timeline, and the button that opens the picker.
    private var schoolSettings: some View {
        let picked = prefs.prefs.schools
        let names = Dictionary((schools.schools ?? []).map { ($0.id, $0.name) }, uniquingKeysWith: { first, _ in first })
        return VStack(alignment: .leading, spacing: 12) {
            note("Games, no-school days, dances and other events from Spokane Public Schools calendars appear in your timeline at 6 AM on the day, and today’s school lunch at 6:30.")
            if !picked.isEmpty {
                Text(picked.map { names[$0] ?? "School" }.joined(separator: " · "))
                    .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.5)
                    .foregroundStyle(Palette.body)
            }
            Button {
                router.isPickingSchools = true
            } label: {
                HStack(spacing: 8) {
                    Image(AlertCategory.schools.iconName)
                        .resizable()
                        .frame(width: 16, height: 16)
                    Text(picked.isEmpty ? "Pick schools" : "Change schools")
                }
            }
            .buttonStyle(ActionButtonStyle(kind: .outlined))
        }
        .padding(.top, 14)
    }

    /// A notification switch changed: follow or unfollow its topic, and ask for permission when turned on.
    private func pushChanged(_ setting: String, isOn: Bool) {
        push.syncTopics()
        ReaderAnalytics.changedSetting(setting, isOn: isOn)
        if isOn { Task { await push.requestAuthorizationIfNeeded() } }
    }

    private func deleteAccount() {
        isDeleting = true
        accountMessage = nil
        Task {
            do {
                try await accounts.deleteAccount()
            } catch {
                accountMessage = AccountStore.message(for: error).map {
                    $0 == "Something went wrong. Please try again." ? "Couldn't delete the account. Please try again." : $0
                }
            }
            isDeleting = false
        }
    }

    private func note(_ text: String) -> some View {
        Text(text)
            .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
            .foregroundStyle(Palette.body)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 14)
    }

    private var quietHoursTimes: some View {
        VStack(spacing: 0) {
            timeRow("From", minutes: $quietHoursStart)
            timeRow("Until", minutes: $quietHoursEnd)
        }
    }

    private func timeRow(_ label: String, minutes: Binding<Int>) -> some View {
        DatePicker(selection: Binding {
            Calendar.current.date(bySettingHour: minutes.wrappedValue / 60, minute: minutes.wrappedValue % 60, second: 0, of: .now) ?? .now
        } set: { date in
            let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
            minutes.wrappedValue = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
        }, displayedComponents: .hourAndMinute) {
            Text(label)
                .appFont(.publicSans(600), size: 16, relativeTo: .body)
                .foregroundStyle(Palette.ink)
        }
        .tint(Palette.ink)
        .padding(.vertical, 8)
        .padding(.leading, 22)
        .overlay(alignment: .bottom) {
            Rectangle().fill(Palette.rule).frame(height: 1)
        }
    }

    // MARK: Only alerts near me

    private var nearMeOptions: some View {
        let nearMe = pushPreferences.nearMe
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                optionLabel("RANGE")
                Spacer()
                Text(NearMeSettings.label(miles: nearMe.miles))
                    .appFont(.publicSans(600), size: 15, relativeTo: .subheadline)
                    .foregroundStyle(Palette.ink)
                    .monospacedDigit()
            }
            // Whole miles. The topics follow when the reader lets go, not on every step of a drag.
            Slider(value: Binding {
                Double(nearMe.miles)
            } set: { value in
                let miles = Int(value.rounded())
                if miles != pushPreferences.nearMe.miles {
                    pushPreferences.updateNearMe { $0.miles = miles }
                    UISelectionFeedbackGenerator().selectionChanged()
                    // VoiceOver's adjust gesture changes the value without a drag.
                    if !isDraggingRange { push.syncTopics() }
                }
            }, in: Double(NearMeSettings.ranges.lowerBound)...Double(NearMeSettings.ranges.upperBound), step: 1) {
                Text("Range")
            } minimumValueLabel: {
                Text("1").monoLabel()
            } maximumValueLabel: {
                Text("5").monoLabel()
            } onEditingChanged: { isEditing in
                isDraggingRange = isEditing
                if !isEditing { push.syncTopics() }
            }
            .tint(Palette.ink)
            .accessibilityValue(NearMeSettings.label(miles: nearMe.miles))

            optionLabel("MEASURED FROM")
            Picker("Measured from", selection: Binding {
                nearMe.source
            } set: { source in
                pushPreferences.updateNearMe { $0.source = source }
                push.syncTopics()
                if source == .current { refreshLocation() }
                if source == .pinned && pushPreferences.nearMe.pinned == nil { isPickingSpot = true }
            }) {
                Text("My location").tag(NearMeSettings.Source.current)
                Text("A spot on the map").tag(NearMeSettings.Source.pinned)
            }
            .pickerStyle(.segmented)

            nearMeStatus
        }
        .padding(.leading, 22)
        .padding(.vertical, 14)
        .overlay(alignment: .bottom) {
            Rectangle().fill(Palette.rule).frame(height: 1)
        }
    }

    @ViewBuilder
    private var nearMeStatus: some View {
        let nearMe = pushPreferences.nearMe
        switch nearMe.source {
        case .current:
            if locations.isDenied {
                VStack(alignment: .leading, spacing: 10) {
                    statusText("Location is off for this app, so you'll get every breaking alert. Turn it on, or pick a spot on the map.")
                    Button("Open Settings") {
                        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                    }
                    .buttonStyle(ActionButtonStyle(kind: .outlined))
                }
            } else if nearMe.lastLocation == nil {
                statusText("Finding your location…")
            } else {
                statusText("Your location is checked each time you open the app, while you use it.")
            }
        case .pinned:
            VStack(alignment: .leading, spacing: 10) {
                statusText(nearMe.pinned == nil ? "Pick a spot, such as your home." : "Alerts are measured from the spot you picked.")
                Button(nearMe.pinned == nil ? "Pick a spot" : "Change spot") { isPickingSpot = true }
                    .buttonStyle(ActionButtonStyle(kind: .outlined))
            }
        }
    }

    private func optionLabel(_ text: String) -> some View {
        Text(text).monoLabel()
    }

    private func statusText(_ text: String) -> some View {
        Text(text)
            .appFont(.publicSans(400), size: 14, relativeTo: .footnote, lineHeight: 1.4)
            .foregroundStyle(Palette.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func refreshLocation() {
        Task { await pushPreferences.refreshNearMeLocation(using: locations, push: push) }
    }

    private func pushBinding(for category: AlertCategory) -> Binding<Bool> {
        Binding {
            pushPreferences.isOn(category)
        } set: { isOn in
            pushPreferences.set(category, on: isOn)
            pushChanged("notify_\(category.rawValue)", isOn: isOn)
        }
    }

    private var notificationsOffNotice: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Notifications are turned off for this app, so these alerts won’t reach you.")
                .appFont(.publicSans(400), size: 14, relativeTo: .subheadline, lineHeight: 1.4)
                .foregroundStyle(Palette.body)
            Button("Open Settings") {
                if let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                    openURL(url)
                }
            }
            .buttonStyle(ActionButtonStyle(kind: .outlined))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(Palette.card, in: .rect(cornerRadius: 12))
        .padding(.vertical, 14)
    }
}

/// A labelled switch, with an optional category dot and note (the site's Toggle).
/// A labeled switch in the site's settings style (also the Schools tab's picker).
struct SettingsToggle: View {
    let label: String
    var note: String?
    var color: Color?
    @Binding var isOn: Bool

    var body: some View {
        Toggle(isOn: $isOn) {
            HStack(spacing: 12) {
                if let color {
                    Circle()
                        .fill(color)
                        .frame(width: 10, height: 10)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                        .appFont(.publicSans(600), size: 16, relativeTo: .body)
                        .foregroundStyle(Palette.ink)
                    if let note {
                        Text(note)
                            .appFont(.publicSans(400), size: 13, relativeTo: .footnote)
                            .foregroundStyle(Palette.secondary)
                    }
                }
            }
        }
        .toggleStyle(InkSwitchStyle())
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            Rectangle().fill(Palette.rule).frame(height: 1)
        }
    }
}
