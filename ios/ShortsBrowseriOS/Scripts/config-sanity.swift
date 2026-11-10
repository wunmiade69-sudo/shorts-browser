import Foundation

@main
struct ConfigSanity {
    static func main() {
        let config = LAMPPortalConfiguration()
        precondition(config.startURL.scheme == "https")
        precondition(config.isTrustedHTTPSURL(config.startURL))
        precondition(config.permitsMediaCapture(host: LAMPPortalConfiguration.candidateHost, scheme: "https"))
        precondition(config.permitsLocation(host: LAMPPortalConfiguration.candidateHost, scheme: "https"))
        precondition(!config.isTrustedHost("lamp.wususoft.net.attacker.example"))
        precondition(!config.permitsLocation(host: "attacker.example", scheme: "https"))
        precondition(!config.permitsMediaCapture(host: LAMPPortalConfiguration.candidateHost, scheme: "http"))
        print("PASS: LAMP origin, HTTPS and permission allowlist sanity checks")
    }
}
