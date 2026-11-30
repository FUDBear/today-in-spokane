import XCTest
@testable import SpokaneNewsAlerts

/// Sections 9n and 9o: the site lives at todayinspokane.com, with the privacy policy at /privacy.
final class SiteAddressTests: XCTestCase {
    func testSiteAddress() {
        XCTAssertEqual(Backend.siteURL.absoluteString, "https://todayinspokane.com/")
    }

    /// Also App Store Connect's Privacy Policy URL; the sign-in sheet links the same page.
    func testPrivacyPolicyAddress() {
        XCTAssertEqual(Backend.privacyURL.absoluteString, "https://todayinspokane.com/privacy")
    }
}
