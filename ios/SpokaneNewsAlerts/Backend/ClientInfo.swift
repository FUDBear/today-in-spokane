import Foundation
import UIKit

/// What `registerClient` is told about this install: platform, app version and build, iOS
/// version, phone model ("iPhone17,2"), language and time zone. Nothing that identifies the phone.
enum ClientInfo {
    @MainActor
    static var current: [String: String] {
        let bundle = Bundle.main
        return [
            "platform": "ios",
            "appVersion": bundle.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "",
            "build": bundle.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "",
            "osVersion": "iOS \(UIDevice.current.systemVersion)",
            "deviceModel": deviceModel,
            "locale": Locale.current.identifier(.bcp47),
            "timeZone": TimeZone.current.identifier,
        ]
    }

    /// The hardware model, e.g. "iPhone17,2" (the simulator reports the phone it imitates).
    static var deviceModel: String {
        if let simulated = ProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] { return simulated }
        var info = utsname()
        uname(&info)
        return withUnsafeBytes(of: &info.machine) { raw in
            String(decoding: raw.prefix { $0 != 0 }, as: UTF8.self)
        }
    }
}
