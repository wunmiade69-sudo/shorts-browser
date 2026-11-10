import CoreLocation
import Foundation
import WebKit

/// Narrow, on-demand bridge for the LAMP origin. It does not request location at app launch.
final class LocationBridge: NSObject, WKScriptMessageHandler, CLLocationManagerDelegate {
    private weak var webView: WKWebView?
    private let configuration: LAMPPortalConfiguration
    private let manager = CLLocationManager()
    private var requests: [String: Bool] = [:] // id -> isWatch
    private var wantsPreciseLocation = false
    private var preciseRequestInFlight = false

    init(configuration: LAMPPortalConfiguration) {
        self.configuration = configuration
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        manager.distanceFilter = 50
    }

    func attach(to webView: WKWebView) { self.webView = webView }

    /// Stop all location work when Learning Mode closes so a page cannot leave
    /// a watchPosition request running after its WebView is removed.
    func stopAll() {
        requests.removeAll()
        wantsPreciseLocation = false
        manager.stopUpdatingLocation()
        webView = nil
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard message.name == "shortsLocation",
              message.frameInfo.isMainFrame,
              configuration.permitsLocation(host: message.frameInfo.securityOrigin.host, scheme: message.frameInfo.securityOrigin.protocol),
              let body = message.body as? [String: Any],
              let id = body["id"] as? String,
              let action = body["action"] as? String else { return }

        let options = body["options"] as? [String: Any] ?? [:]
        wantsPreciseLocation = options["enableHighAccuracy"] as? Bool == true
        manager.desiredAccuracy = wantsPreciseLocation ? kCLLocationAccuracyBest : kCLLocationAccuracyHundredMeters

        switch action {
        case "get":
            requests[id] = false
            requestWhenNeeded()
        case "watch":
            requests[id] = true
            requestWhenNeeded()
        case "clear":
            requests.removeValue(forKey: id)
            stopIfIdle()
        default:
            break
        }
    }

    private func requestWhenNeeded() {
        switch manager.authorizationStatus {
        case .notDetermined:
            manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse:
            requestPreciseAccuracyIfNeeded()
        case .denied, .restricted:
            failAll(code: 1, message: "Location permission was denied.")
        @unknown default:
            failAll(code: 2, message: "Location permission is unavailable.")
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        requestWhenNeededAfterAuthorization()
    }

    private func requestWhenNeededAfterAuthorization() {
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse:
            requestPreciseAccuracyIfNeeded()
        case .denied, .restricted:
            failAll(code: 1, message: "Location permission was denied.")
        case .notDetermined:
            break
        @unknown default:
            failAll(code: 2, message: "Location permission is unavailable.")
        }
    }

    private func requestPreciseAccuracyIfNeeded() {
        guard wantsPreciseLocation,
              manager.accuracyAuthorization == .reducedAccuracy,
              !preciseRequestInFlight else {
            startIfNeeded()
            return
        }
        preciseRequestInFlight = true
        manager.requestTemporaryFullAccuracyAuthorization(withPurposeKey: "LearningAttendance") { [weak self] _ in
            guard let self else { return }
            self.preciseRequestInFlight = false
            self.startIfNeeded() // Continue with the best accuracy the user permits.
        }
    }

    private func startIfNeeded() {
        guard !requests.isEmpty else { return }
        if requests.values.contains(true) {
            manager.startUpdatingLocation()
        } else {
            manager.requestLocation()
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        let payload: [String: Any] = [
            "latitude": location.coordinate.latitude,
            "longitude": location.coordinate.longitude,
            "accuracy": location.horizontalAccuracy,
            "timestamp": location.timestamp.timeIntervalSince1970 * 1000
        ]
        let ids = Array(requests.keys)
        for id in ids {
            send(id: id, payload: ["ok": true, "position": payload])
            if requests[id] == false { requests.removeValue(forKey: id) }
        }
        stopIfIdle()
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        failAll(code: 2, message: "The device could not determine its location.")
    }

    private func failAll(code: Int, message: String) {
        let ids = Array(requests.keys)
        requests.removeAll()
        for id in ids {
            send(id: id, payload: ["ok": false, "error": ["code": code, "message": message]])
        }
        stopIfIdle()
    }

    private func stopIfIdle() {
        if requests.values.contains(true) {
            manager.startUpdatingLocation()
        } else {
            manager.stopUpdatingLocation()
        }
    }

    private func send(id: String, payload: [String: Any]) {
        guard let webView,
              JSONSerialization.isValidJSONObject(payload),
              let data = try? JSONSerialization.data(withJSONObject: payload),
              let json = String(data: data, encoding: .utf8),
              let encodedID = try? JSONSerialization.data(withJSONObject: id),
              let idLiteral = String(data: encodedID, encoding: .utf8) else { return }
        let script = "window.__shortsLocationResult && window.__shortsLocationResult(\(idLiteral), \(json));"
        DispatchQueue.main.async { webView.evaluateJavaScript(script, completionHandler: nil) }
    }
}
