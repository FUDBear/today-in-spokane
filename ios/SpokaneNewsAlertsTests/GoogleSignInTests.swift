import XCTest
@testable import SpokaneNewsAlerts

/// Sign in with Google needs the app to answer to the address Google's sign-in page hands back to.
final class GoogleSignInTests: XCTestCase {
    /// The URL scheme in Info.plist must be the REVERSED_CLIENT_ID of GoogleService-Info.plist, or
    /// Google Sign-In stops the app when the button is tapped.
    func testURLSchemeMatchesTheFirebaseConfiguration() throws {
        let path = try XCTUnwrap(Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"))
        let config = try XCTUnwrap(NSDictionary(contentsOfFile: path))
        let reversed = try XCTUnwrap(config["REVERSED_CLIENT_ID"] as? String)
        XCTAssertNotNil(config["CLIENT_ID"] as? String, "the iOS OAuth client Google Sign-In is configured with")

        let types = Bundle.main.object(forInfoDictionaryKey: "CFBundleURLTypes") as? [[String: Any]] ?? []
        let schemes = types.flatMap { $0["CFBundleURLSchemes"] as? [String] ?? [] }
        XCTAssertTrue(schemes.contains(reversed), "Info.plist is missing the Google sign-in URL scheme")
    }

    func testGoogleLogoDraws() throws {
        XCTAssertNotNil(UIImage(named: "google-g"))
    }

    /// Closing Google's page (or Apple's) shows no error.
    @MainActor
    func testCancellingIsNotAnError() {
        XCTAssertNil(AccountStore.message(for: NSError(domain: "com.google.GIDSignIn", code: -5)))
        XCTAssertNotNil(AccountStore.message(for: NSError(domain: "com.google.GIDSignIn", code: -4)))
    }
}
