import XCTest
@testable import ShortsBrowseriOS

final class LAMPPortalConfigurationTests: XCTestCase {
    private let configuration = LAMPPortalConfiguration()

    func testCandidateURLUsesHTTPSAndExpectedHost() {
        XCTAssertEqual(configuration.startURL.scheme, "https")
        XCTAssertEqual(configuration.startURL.host, LAMPPortalConfiguration.candidateHost)
    }

    func testTrustedHostAllowsExactHostAndSubdomains() {
        XCTAssertTrue(configuration.isTrustedHost("lamp.wususoft.net"))
        XCTAssertTrue(configuration.isTrustedHost("classroom.lamp.wususoft.net"))
    }

    func testLookalikeHostIsRejected() {
        XCTAssertFalse(configuration.isTrustedHost("lamp.wususoft.net.attacker.example"))
        XCTAssertFalse(configuration.isTrustedHost("wususoft.net"))
    }

    func testHTTPIsRejected() {
        XCTAssertFalse(configuration.isTrustedHTTPSURL(URL(string: "http://lamp.wususoft.net/student/")!))
    }

    func testMediaPermissionIsLimitedToTrustedHTTPSOrigin() {
        XCTAssertTrue(configuration.permitsMediaCapture(host: "lamp.wususoft.net", scheme: "https"))
        XCTAssertFalse(configuration.permitsMediaCapture(host: "evil.example", scheme: "https"))
        XCTAssertFalse(configuration.permitsMediaCapture(host: "lamp.wususoft.net", scheme: "http"))
    }

    func testLocationPermissionIsLimitedToTrustedHTTPSOrigin() {
        XCTAssertTrue(configuration.permitsLocation(host: "lamp.wususoft.net", scheme: "https"))
        XCTAssertFalse(configuration.permitsLocation(host: "lamp.wususoft.net.attacker.example", scheme: "https"))
        XCTAssertFalse(configuration.permitsLocation(host: "class.lamp.wususoft.net", scheme: "https"))
        XCTAssertFalse(configuration.permitsLocation(host: "lamp.wususoft.net", scheme: "http"))
    }

    func testAdditionalMeetingHostMustBeExplicitlyConfigured() {
        let expanded = LAMPPortalConfiguration(mediaCaptureHosts: ["lamp.wususoft.net", "classroom.vendor.example"])
        XCTAssertTrue(expanded.permitsMediaCapture(host: "classroom.vendor.example", scheme: "https"))
        XCTAssertFalse(expanded.permitsMediaCapture(host: "sub.classroom.vendor.example", scheme: "https"))
        XCTAssertFalse(configuration.permitsMediaCapture(host: "classroom.vendor.example", scheme: "https"))
    }
}
