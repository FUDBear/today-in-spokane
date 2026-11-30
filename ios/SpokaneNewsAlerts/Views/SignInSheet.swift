import AuthenticationServices
import SwiftUI

/// Sign in, create an account, or reset a password (the site's sign-in window): Sign in with
/// Apple, the site's Sign in with Google, or email and password.
struct SignInSheet: View {
    private enum Mode { case signIn, create, reset }

    /// Opened from the school picker: about keeping schools, not saving stories.
    var forSchools = false

    @Environment(AccountStore.self) private var accounts
    @Environment(SavedStore.self) private var saved
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var mode = Mode.signIn
    @State private var firstName = ""
    @State private var lastName = ""
    @State private var email = ""
    @State private var password = ""
    @State private var isBusy = false
    @State private var error: String?
    @State private var note: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(forSchools ? "YOUR SCHOOLS" : "SAVE STORIES")
                        .monoLabel()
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
                Text(title)
                    .appFont(.newsreader(600), size: 30, relativeTo: .title1, tracking: -0.015)
                    .foregroundStyle(Palette.ink)
                Text(mode == .reset ? "Enter your email and we'll send you a link."
                     : forSchools ? "Sign in to keep your schools and settings on all your devices."
                     : "Sign in to save stories and read them later on any device.")
                    .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                    .foregroundStyle(Palette.body)

                if mode != .reset {
                    SignInWithAppleButton(mode == .create ? .signUp : .signIn) { request in
                        accounts.prepare(request)
                    } onCompletion: { result in
                        switch result {
                        case .success(let authorization):
                            run { try await accounts.signInWithApple(authorization) }
                        case .failure(let failure):
                            error = AccountStore.message(for: failure)
                        }
                    }
                    // Apple's rule: the white button on dark backgrounds.
                    .signInWithAppleButtonStyle(colorScheme == .dark ? .white : .black)
                    .frame(height: 48)
                    .clipShape(.rect(cornerRadius: 8))
                    .disabled(isBusy)

                    // The same Google account as on the website reaches the same saved stories.
                    Button {
                        run { try await accounts.signInWithGoogle() }
                    } label: {
                        HStack(spacing: 10) {
                            Image("google-g")
                                .resizable()
                                .frame(width: 18, height: 18)
                                .accessibilityHidden(true)
                            Text(mode == .create ? "Sign up with Google" : "Sign in with Google")
                                .font(.system(size: 18, weight: .medium))
                                .foregroundStyle(Palette.ink)
                        }
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(Palette.field, in: .rect(cornerRadius: 8))
                        .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1) }
                        .contentShape(.rect(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                    .disabled(isBusy)

                    HStack(spacing: 12) {
                        Rectangle().fill(Palette.rule).frame(height: 1)
                        Text("OR").monoLabel(color: Palette.tertiary)
                        Rectangle().fill(Palette.rule).frame(height: 1)
                    }
                }

                if mode == .create {
                    // Optional, as on the site: they go to the reader's profile.
                    HStack(spacing: 12) {
                        field("First name") {
                            TextField("", text: $firstName)
                                .textContentType(.givenName)
                        }
                        field("Last name") {
                            TextField("", text: $lastName)
                                .textContentType(.familyName)
                        }
                    }
                }
                field("Email") {
                    TextField("", text: $email)
                        .textContentType(.emailAddress)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                }
                if mode != .reset {
                    field("Password") {
                        SecureField("", text: $password)
                            .textContentType(mode == .create ? .newPassword : .password)
                    }
                }

                if let error {
                    Text(error)
                        .appFont(.publicSans(400), size: 14, relativeTo: .footnote)
                        .foregroundStyle(Palette.accent)
                }
                if let note {
                    Text(note)
                        .appFont(.publicSans(400), size: 14, relativeTo: .footnote)
                        .foregroundStyle(AlertCategory.community.color)
                }

                Button(isBusy ? "One moment…" : primaryLabel) { submit() }
                    .buttonStyle(ActionButtonStyle(kind: .filled))
                    .disabled(isBusy || email.isEmpty || (mode != .reset && password.count < 6))

                links

                // As on the site's sign-in window.
                Text(Self.privacyNote)
                    .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
                    .foregroundStyle(Palette.secondary)
                    .tint(Palette.secondary)
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
        }
        .background(Palette.paper.ignoresSafeArea())
        .onAppear {
            // Why sign-in opened, for usage statistics.
            accounts.signInReason = forSchools ? "schools" : saved.pendingSave != nil ? "save" : nil
        }
        .onChange(of: accounts.account, initial: true) { _, account in
            // Already signed in (or just signed in): there's nothing for this sheet to do.
            if account != nil { dismiss() }
        }
    }

    /// "How we handle your information: Privacy policy", the link underlined as on the site.
    private static let privacyNote: AttributedString = {
        var note = (try? AttributedString(markdown: "How we handle your information: [Privacy policy](\(Backend.privacyURL.absoluteString))"))
            ?? AttributedString("How we handle your information: Privacy policy")
        for run in note.runs where run.link != nil {
            note[run.range].underlineStyle = .single
        }
        return note
    }()

    private var title: String {
        switch mode {
        case .signIn: "Sign in"
        case .create: "Create an account"
        case .reset: "Reset your password"
        }
    }

    private var primaryLabel: String {
        switch mode {
        case .signIn: "Sign in"
        case .create: "Create account"
        case .reset: "Send reset link"
        }
    }

    @ViewBuilder
    private var links: some View {
        HStack {
            switch mode {
            case .signIn:
                Button("Create an account") { switchTo(.create) }
                Spacer()
                Button("Forgot password?") { switchTo(.reset) }
            case .create:
                Text("Already have an account?").foregroundStyle(Palette.secondary)
                Button("Sign in") { switchTo(.signIn) }
                Spacer()
            case .reset:
                Button("Back to sign in") { switchTo(.signIn) }
                Spacer()
            }
        }
        .appFont(.publicSans(600), size: 14, relativeTo: .footnote)
        .foregroundStyle(Palette.ink)
        .frame(minHeight: 44)
    }

    private func field(_ label: String, @ViewBuilder input: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .appFont(.publicSans(600), size: 14, relativeTo: .footnote)
                .foregroundStyle(Palette.ink)
            input()
                .appFont(.publicSans(400), size: 16, relativeTo: .body)
                .padding(.horizontal, 12)
                .frame(minHeight: 44)
                .background(Palette.field, in: .rect(cornerRadius: 8))
                .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1) }
        }
    }

    private func switchTo(_ next: Mode) {
        mode = next
        error = nil
        note = nil
    }

    private func submit() {
        let email = email.trimmingCharacters(in: .whitespaces)
        switch mode {
        case .reset:
            run {
                try await accounts.sendPasswordReset(email: email)
                note = "If there's an account for that email, a link to reset the password is on its way."
            }
        case .create:
            let first = String(firstName.trimmingCharacters(in: .whitespaces).prefix(60))
            let last = String(lastName.trimmingCharacters(in: .whitespaces).prefix(60))
            run { try await accounts.createAccount(email: email, password: password, firstName: first, lastName: last) }
        case .signIn:
            run { try await accounts.signIn(email: email, password: password) }
        }
    }

    private func run(_ action: @escaping () async throws -> Void) {
        isBusy = true
        error = nil
        note = nil
        Task {
            do {
                try await action()
                if accounts.account != nil { dismiss() }
            } catch {
                self.error = AccountStore.message(for: error)
            }
            isBusy = false
        }
    }
}
