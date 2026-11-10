import Foundation

struct LAMPPortalConfiguration {
    /// Public student login page discovered during research. Confirm with the user/vendor before production.
    static let candidateStartURL = URL(string: "https://lamp.wususoft.net/student/")!
    static let candidateHost = "lamp.wususoft.net"

    /// Keep the trusted origin narrow. Add meeting/media subdomains only after the portal owner confirms them.
    let startURL: URL
    let trustedHosts: Set<String>
    let mediaCaptureHosts: Set<String>
    let locationHosts: Set<String>

    init(
        startURL: URL = Self.candidateStartURL,
        trustedHosts: Set<String> = [Self.candidateHost],
        mediaCaptureHosts: Set<String> = [Self.candidateHost],
        locationHosts: Set<String> = [Self.candidateHost]
    ) {
        self.startURL = startURL
        self.trustedHosts = Set(trustedHosts.map { $0.lowercased() })
        self.mediaCaptureHosts = Set(mediaCaptureHosts.map { $0.lowercased() })
        self.locationHosts = Set(locationHosts.map { $0.lowercased() })
    }

    func isTrustedHTTPSURL(_ url: URL) -> Bool {
        guard url.scheme?.lowercased() == "https",
              let host = url.host?.lowercased() else { return false }
        return isTrustedHost(host)
    }

    func isTrustedHost(_ host: String) -> Bool {
        let candidate = host.lowercased()
        return trustedHosts.contains { trusted in
            candidate == trusted || candidate.hasSuffix("." + trusted)
        }
    }

    func permitsMediaCapture(host: String, scheme: String) -> Bool {
        guard scheme.lowercased() == "https" else { return false }
        return mediaCaptureHosts.contains(host.lowercased())
    }

    func permitsLocation(host: String, scheme: String) -> Bool {
        scheme.lowercased() == "https" && locationHosts.contains(host.lowercased())
    }
}
