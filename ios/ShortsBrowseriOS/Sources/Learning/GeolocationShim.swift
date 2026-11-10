import Foundation

/// Injected only into the main frame. Hosts are rendered from the trusted location allowlist.
enum GeolocationShim {
    static func source(approvedHosts: [String]) -> String {
        let cleanHosts = approvedHosts.map { $0.lowercased() }.sorted()
        let encoded = (try? JSONSerialization.data(withJSONObject: cleanHosts, options: [.fragmentsAllowed]))
            .flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
        return #"""
        (function () {
          const approvedHosts = \#(encoded);
          const host = String(location.hostname || "").toLowerCase();
          if (!approvedHosts.includes(host)) return;
          const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.shortsLocation;
          if (!bridge) return;
          const callbacks = new Map();
          let nextId = 1;
          function errorFor(callback, error) {
            if (typeof callback === "function") callback({ code: error.code || 2, message: error.message || "Location unavailable." });
          }
          function send(id, action, options) {
            const source = options || {};
            bridge.postMessage({ id: String(id), action: action, options: {
              enableHighAccuracy: source.enableHighAccuracy === true,
              timeout: Number(source.timeout || 0),
              maximumAge: Number(source.maximumAge || 0)
            }});
          }
          const geolocation = {
            getCurrentPosition(success, error, options) {
              const id = String(nextId++); callbacks.set(id, { success: success, error: error, watch: false }); send(id, "get", options);
            },
            watchPosition(success, error, options) {
              const id = String(nextId++); callbacks.set(id, { success: success, error: error, watch: true }); send(id, "watch", options); return Number(id);
            },
            clearWatch(id) {
              const key = String(id); callbacks.delete(key); send(key, "clear");
            }
          };
          Object.defineProperty(navigator, "geolocation", { configurable: true, value: geolocation });
          window.__shortsLocationResult = function (id, result) {
            const callback = callbacks.get(String(id)); if (!callback) return;
            if (!result || !result.ok) { errorFor(callback.error, (result && result.error) || {}); if (!callback.watch) callbacks.delete(String(id)); return; }
            const p = result.position;
            const position = { coords: { latitude: p.latitude, longitude: p.longitude, accuracy: p.accuracy, altitude: null, altitudeAccuracy: null, heading: null, speed: null }, timestamp: p.timestamp };
            if (typeof callback.success === "function") callback.success(position);
            if (!callback.watch) callbacks.delete(String(id));
          };
        })();
        """#
    }
}
