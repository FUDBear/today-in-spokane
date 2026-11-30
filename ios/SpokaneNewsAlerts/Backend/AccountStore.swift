import AuthenticationServices
import CryptoKit
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import FirebaseFunctions
import Foundation
import GoogleSignIn
import Observation
import UIKit

/// The optional reader account (Firebase Authentication), shared with the website. Reading never
/// needs one; saving stories and keeping settings across devices do. Sign in with Apple, Sign in
/// with Google (as on the website) or email and password.
@MainActor @Observable
final class AccountStore {
    struct Account: Equatable {
        let uid: String
        let email: String?
        let usesApple: Bool
        let usesGoogle: Bool
    }

    /// nil when signed out.
    private(set) var account: Account?
    /// True until Firebase has restored any saved sign-in.
    private(set) var isChecking = true

    @ObservationIgnored private var listener: AuthStateDidChangeListenerHandle?
    @ObservationIgnored private var appleNonce: String?
    @ObservationIgnored private let isEnabled: Bool
    /// Names to send with the next registerClient call: from the sign-up form, or Sign in with
    /// Apple's first sign-in (the only time Apple gives them).
    @ObservationIgnored private var pendingNames: (first: String, last: String)?
    /// The account already registered since the app started.
    @ObservationIgnored private var registeredUID: String?
    /// Why sign-in was opened ("save" or "schools"), for usage statistics; set by the sign-in sheet.
    @ObservationIgnored var signInReason: String?

    /// `isEnabled` false (sample data) never touches Firebase Authentication.
    init(isEnabled: Bool = true) {
        self.isEnabled = isEnabled
        if !isEnabled { isChecking = false }
    }

    func start() {
        guard isEnabled, listener == nil else { return }
        listener = Auth.auth().addStateDidChangeListener { [weak self] _, user in
            let account = user.map { user in
                Account(uid: user.uid, email: user.email,
                        usesApple: user.providerData.contains { $0.providerID == "apple.com" },
                        usesGoogle: user.providerData.contains { $0.providerID == "google.com" })
            }
            Task { @MainActor in
                self?.account = account
                self?.isChecking = false
                if let account { self?.registerClient(uid: account.uid) }
            }
        }
    }

    // MARK: Email and password

    func signIn(email: String, password: String) async throws {
        try await Auth.auth().signIn(withEmail: email, password: password)
        ReaderAnalytics.account(.login, method: "password", reason: signInReason)
    }

    /// Names are optional (blank ones are never sent).
    func createAccount(email: String, password: String, firstName: String = "", lastName: String = "") async throws {
        pendingNames = (firstName, lastName)
        do {
            let result = try await Auth.auth().createUser(withEmail: email, password: password)
            // As the site does: the account's display name from the form (optional).
            let displayName = "\(firstName) \(lastName)".trimmingCharacters(in: .whitespaces)
            if !displayName.isEmpty {
                let change = result.user.createProfileChangeRequest()
                change.displayName = displayName
                try? await change.commitChanges()
            }
            ReaderAnalytics.account(.signUp, method: "password", reason: signInReason)
        } catch {
            pendingNames = nil
            throw error
        }
    }

    func sendPasswordReset(email: String) async throws {
        try await Auth.auth().sendPasswordReset(withEmail: email)
    }

    func signOut() throws {
        try Auth.auth().signOut()
        GIDSignIn.sharedInstance.signOut()
        registeredUID = nil
        ReaderAnalytics.account(.logout)
    }

    // MARK: Sign in with Apple

    /// Configures the request made by `SignInWithAppleButton`.
    func prepare(_ request: ASAuthorizationAppleIDRequest) {
        let nonce = Self.randomNonce()
        appleNonce = nonce
        // The name comes only on the first sign-in with Apple; it goes to the reader's profile.
        request.requestedScopes = [.fullName, .email]
        request.nonce = Self.sha256(nonce)
    }

    /// Finishes a Sign in with Apple started by `SignInWithAppleButton`.
    func signInWithApple(_ authorization: ASAuthorization) async throws {
        if let name = (authorization.credential as? ASAuthorizationAppleIDCredential)?.fullName,
           name.givenName != nil || name.familyName != nil {
            pendingNames = (name.givenName ?? "", name.familyName ?? "")
        }
        let result = try await Auth.auth().signIn(with: credential(from: authorization))
        // Sign in with Apple is both: Firebase says whether it made a new account.
        ReaderAnalytics.account(result.additionalUserInfo?.isNewUser == true ? .signUp : .login, method: "apple",
                                reason: signInReason)
    }

    // MARK: Sign in with Google

    /// Opens Google's sign-in page and signs in with the account picked there. It reaches the same
    /// account as "Continue with Google" on the website.
    func signInWithGoogle() async throws {
        let (credential, profile) = try await googleCredential()
        let result = try await Auth.auth().signIn(with: credential)
        let isNew = result.additionalUserInfo?.isNewUser == true
        if isNew, let profile, profile.givenName != nil || profile.familyName != nil {
            pendingNames = (profile.givenName ?? "", profile.familyName ?? "")
        }
        ReaderAnalytics.account(isNew ? .signUp : .login, method: "google", reason: signInReason)
    }

    /// Whether a link opened in the app is Google's sign-in page handing back.
    @discardableResult
    func handle(_ url: URL) -> Bool {
        GIDSignIn.sharedInstance.handle(url)
    }

    /// Runs Google's sign-in and turns the result into a Firebase credential.
    private func googleCredential() async throws -> (AuthCredential, GIDProfileData?) {
        guard let clientID = FirebaseApp.app()?.options.clientID,
              let presenter = Self.topViewController
        else { throw AccountError.googleSignInFailed }
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: presenter)
        guard let token = result.user.idToken?.tokenString else { throw AccountError.googleSignInFailed }
        return (GoogleAuthProvider.credential(withIDToken: token, accessToken: result.user.accessToken.tokenString),
                result.user.profile)
    }

    /// The screen on top (the sign-in sheet, or Settings), which Google's page is shown over.
    private static var topViewController: UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.keyWindow?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }

    // MARK: Reader profile

    /// Tells the server this reader uses the iOS app, which version and on what phone, once per
    /// launch and after each sign-in (`registerClient` in the site's Cloud Functions keeps
    /// `profiles/{uid}` the same for every platform). No location, IP or device identifier is sent.
    /// Failures (offline, the function not deployed yet) are ignored: it never blocks the app.
    private func registerClient(uid: String) {
        guard isEnabled, registeredUID != uid else { return }
        registeredUID = uid
        var data = ClientInfo.current
        if let names = pendingNames {
            if !names.first.trimmingCharacters(in: .whitespaces).isEmpty { data["firstName"] = names.first }
            if !names.last.trimmingCharacters(in: .whitespaces).isEmpty { data["lastName"] = names.last }
        }
        pendingNames = nil
        Task {
            _ = try? await Functions.functions().httpsCallable("registerClient").call(data)
        }
    }

    // MARK: Deleting the account

    /// Deletes the reader's saved stories and settings, then the account. Apple accounts are
    /// re-confirmed with Apple first and their Sign in with Apple token is revoked, as Apple requires.
    /// Google accounts are re-confirmed with Google and the app's access to them is removed.
    func deleteAccount() async throws {
        guard let user = Auth.auth().currentUser else { return }
        if account?.usesApple == true {
            let authorization = try await AppleAuthorization.request { self.prepare($0) }
            try await user.reauthenticate(with: credential(from: authorization))
            if let appleCredential = authorization.credential as? ASAuthorizationAppleIDCredential,
               let code = appleCredential.authorizationCode.flatMap({ String(data: $0, encoding: .utf8) }) {
                // Needs the Apple key set up under Firebase's Apple provider; the account is
                // deleted either way.
                do {
                    try await Auth.auth().revokeToken(withAuthorizationCode: code)
                } catch {
                    print("Couldn't revoke the Sign in with Apple token: \(error)")
                }
            }
        }
        let usesGoogle = account?.usesApple != true && account?.usesGoogle == true
        if usesGoogle {
            // Firebase deletes only after a recent sign-in.
            try await user.reauthenticate(with: googleCredential().0)
        }
        let method = account?.usesApple == true ? "apple" : usesGoogle ? "google" : "password"
        try await Self.deleteData(uid: user.uid)
        try await user.delete()
        if usesGoogle { try? await GIDSignIn.sharedInstance.disconnect() }
        ReaderAnalytics.account(.deleteAccount, method: method)
    }

    /// Everything stored for an account: the saved list `users/{uid}/lists/saved`, any saves left in
    /// the old `users/{uid}/saved/*` documents, and `users/{uid}` (settings).
    private static func deleteData(uid: String) async throws {
        let db = Firestore.firestore()
        let userDocument = db.collection("users").document(uid)
        let oldSaves = try await userDocument.collection("saved").getDocuments()
        let batch = db.batch()
        oldSaves.documents.forEach { batch.deleteDocument($0.reference) }
        batch.deleteDocument(userDocument.collection("lists").document("saved"))
        batch.deleteDocument(userDocument)
        try await batch.commit()
    }

    private func credential(from authorization: ASAuthorization) throws -> AuthCredential {
        guard let apple = authorization.credential as? ASAuthorizationAppleIDCredential,
              let tokenData = apple.identityToken, let token = String(data: tokenData, encoding: .utf8),
              let nonce = appleNonce
        else { throw AccountError.appleSignInFailed }
        return OAuthProvider.appleCredential(withIDToken: token, rawNonce: nonce, fullName: apple.fullName)
    }

    private static func randomNonce(length: Int = 32) -> String {
        let characters = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        var generator = SystemRandomNumberGenerator()
        return String((0..<length).map { _ in characters.randomElement(using: &generator)! })
    }

    private static func sha256(_ input: String) -> String {
        SHA256.hash(data: Data(input.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    // MARK: Messages

    enum AccountError: Error { case appleSignInFailed, googleSignInFailed }

    /// The site's wording for sign-in problems (AUTH_ERRORS in App.jsx); nil when the reader cancelled.
    static func message(for error: Error) -> String? {
        if let appleError = error as? ASAuthorizationError, appleError.code == .canceled { return nil }
        // Closing Google's page is not an error either.
        if let googleError = error as? GIDSignInError, googleError.code == .canceled { return nil }
        let nsError = error as NSError
        guard nsError.domain == AuthErrors.domain, let code = AuthErrorCode(rawValue: nsError.code) else {
            return "Something went wrong. Please try again."
        }
        switch code {
        case .invalidCredential, .wrongPassword: return "That email and password don't match an account."
        case .invalidEmail: return "That doesn't look like an email address."
        case .userNotFound: return "There's no account with that email."
        case .emailAlreadyInUse: return "There's already an account with that email. Sign in instead."
        case .weakPassword: return "Use a password of at least 6 characters."
        case .tooManyRequests: return "Too many tries. Wait a minute and try again."
        case .networkError: return "Couldn't reach the server. Check your connection."
        case .operationNotAllowed: return "This way of signing in isn't turned on yet."
        case .requiresRecentLogin: return "For your security, sign out, sign back in, and then delete the account."
        default: return "Something went wrong. Please try again."
        }
    }
}

/// Runs one Sign in with Apple request outside `SignInWithAppleButton` (re-confirming before delete).
@MainActor
private final class AppleAuthorization: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    private var continuation: CheckedContinuation<ASAuthorization, Error>?

    static func request(configure: (ASAuthorizationAppleIDRequest) -> Void) async throws -> ASAuthorization {
        let request = ASAuthorizationAppleIDProvider().createRequest()
        configure(request)
        let delegate = AppleAuthorization()
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = delegate
        controller.presentationContextProvider = delegate
        return try await withCheckedThrowingContinuation { continuation in
            delegate.continuation = continuation
            controller.performRequests()
            // The controller holds its delegate weakly; keep it alive until Apple answers.
            objc_setAssociatedObject(controller, "delegate", delegate, .OBJC_ASSOCIATION_RETAIN)
            objc_setAssociatedObject(delegate, "controller", controller, .OBJC_ASSOCIATION_RETAIN)
        }
    }

    nonisolated func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        MainActor.assumeIsolated {
            continuation?.resume(returning: authorization)
            continuation = nil
        }
    }

    nonisolated func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        MainActor.assumeIsolated {
            continuation?.resume(throwing: error)
            continuation = nil
        }
    }

    nonisolated func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
        }
    }
}
