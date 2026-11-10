import AVFoundation
import UIKit
import SwiftUI
import WebKit

struct LearningWebView: UIViewRepresentable {
    let configuration: LAMPPortalConfiguration
    @ObservedObject var model: LearningBrowserModel

    func makeCoordinator() -> Coordinator { Coordinator(configuration: configuration, model: model) }

    func makeUIView(context: Context) -> WKWebView {
        let contentController = WKUserContentController()
        let bridge = context.coordinator.locationBridge
        contentController.add(bridge, name: "shortsLocation")
        contentController.addUserScript(WKUserScript(source: GeolocationShim.source(approvedHosts: Array(configuration.locationHosts)), injectionTime: .atDocumentStart, forMainFrameOnly: true))

        let webConfiguration = WKWebViewConfiguration()
        webConfiguration.userContentController = contentController
        webConfiguration.allowsInlineMediaPlayback = true
        webConfiguration.mediaTypesRequiringUserActionForPlayback = [.audio, .video]

        let webView = WKWebView(frame: .zero, configuration: webConfiguration)
        webView.navigationDelegate = context.coordinator
        webView.uiDelegate = context.coordinator
        webView.allowsBackForwardNavigationGestures = true
        webView.scrollView.contentInsetAdjustmentBehavior = .automatic
        bridge.attach(to: webView)
        model.attach(webView)
        context.coordinator.webView = webView
        model.load(configuration.startURL)
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.stopLoading()
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: "shortsLocation")
        coordinator.locationBridge.stopAll()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate, WKDownloadDelegate {
        let configuration: LAMPPortalConfiguration
        let model: LearningBrowserModel
        let locationBridge: LocationBridge
        weak var webView: WKWebView?
        private var pendingDestinations: [ObjectIdentifier: URL] = [:]

        init(configuration: LAMPPortalConfiguration, model: LearningBrowserModel) {
            self.configuration = configuration
            self.model = model
            self.locationBridge = LocationBridge(configuration: configuration)
        }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) { model.didStart() }
        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { model.didFinish() }
        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { model.didFail(error) }
        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { model.didFail(error) }

        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            guard let url = navigationAction.request.url else { decisionHandler(.cancel); return }
            if navigationAction.targetFrame?.isMainFrame == false {
                // Embedded class/video frames may use HTTPS, but never allow an
                // iframe to downgrade to HTTP or navigate to a custom app scheme.
                let subframeScheme = url.scheme?.lowercased() ?? ""
                decisionHandler(subframeScheme == "https" || subframeScheme == "about" ? .allow : .cancel)
                return
            }
            if configuration.isTrustedHTTPSURL(url) {
                decisionHandler(.allow)
                return
            }
            if ["mailto", "tel"].contains(url.scheme?.lowercased() ?? "") {
                UIApplication.shared.open(url)
                decisionHandler(.cancel)
                return
            }
            if isGoogleAuthenticationURL(url) {
                // Google OAuth must not run inside an embedded WKWebView. LAMP's owner must provide
                // an iOS-native OAuth callback for a seamless return to the portal.
                UIApplication.shared.open(url)
                decisionHandler(.cancel)
                return
            }
            if url.scheme?.lowercased() == "https" {
                UIApplication.shared.open(url)
            }
            decisionHandler(.cancel)
        }


        func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
            guard let url = navigationAction.request.url else { return nil }
            if self.configuration.isTrustedHTTPSURL(url) {
                webView.load(URLRequest(url: url))
            } else if isGoogleAuthenticationURL(url) {
                UIApplication.shared.open(url)
            } else if url.scheme?.lowercased() == "https" {
                UIApplication.shared.open(url)
            }
            return nil
        }

        func webView(_ webView: WKWebView, decidePolicyFor navigationResponse: WKNavigationResponse, decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void) {
            if !navigationResponse.canShowMIMEType, configuration.isTrustedHTTPSURL(navigationResponse.response.url ?? URL(fileURLWithPath: "/")) {
                decisionHandler(.download)
            } else {
                decisionHandler(.allow)
            }
        }

        func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) {
            download.delegate = self
        }

        func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
            download.delegate = self
        }

        func download(_ download: WKDownload, decideDestinationUsing response: URLResponse, suggestedFilename: String, completionHandler: @escaping (URL?) -> Void) {
            do {
                let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
                let directory = documents.appendingPathComponent("ShortsDownloads", isDirectory: true)
                try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
                let safeName = URL(fileURLWithPath: suggestedFilename).lastPathComponent.replacingOccurrences(of: "/", with: "-")
                let destination = uniqueURL(in: directory, name: safeName.isEmpty ? "download" : safeName)
                pendingDestinations[ObjectIdentifier(download)] = destination
                completionHandler(destination)
            } catch {
                pendingDestinations.removeValue(forKey: ObjectIdentifier(download))
                completionHandler(nil)
            }
        }

        func downloadDidFinish(_ download: WKDownload) {
            guard let destination = pendingDestinations.removeValue(forKey: ObjectIdentifier(download)) else { return }
            Task { @MainActor in model.downloadedFile = DownloadedLearningFile(url: destination) }
        }

        func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
            pendingDestinations.removeValue(forKey: ObjectIdentifier(download))
            Task { @MainActor in model.didFail(error) }
        }

        func webView(_ webView: WKWebView, requestMediaCapturePermissionFor origin: WKSecurityOrigin, initiatedByFrame frame: WKFrameInfo, type: WKMediaCaptureType, decisionHandler: @escaping (WKPermissionDecision) -> Void) {
            guard configuration.permitsMediaCapture(host: origin.host, scheme: origin.protocol) else {
                decisionHandler(.deny)
                return
            }
            let statuses: [AVAuthorizationStatus]
            switch type {
            case .camera: statuses = [AVCaptureDevice.authorizationStatus(for: .video)]
            case .microphone: statuses = [AVCaptureDevice.authorizationStatus(for: .audio)]
            case .cameraAndMicrophone:
                statuses = [AVCaptureDevice.authorizationStatus(for: .video), AVCaptureDevice.authorizationStatus(for: .audio)]
            @unknown default:
                decisionHandler(.deny)
                return
            }
            if statuses.contains(.denied) || statuses.contains(.restricted) {
                decisionHandler(.deny)
            } else {
                // Configure two-way class audio only after an allowlisted portal requests media.
                // This is not activated when the app launches or during ordinary browsing.
                do {
                    let session = AVAudioSession.sharedInstance()
                    try session.setCategory(.playAndRecord, mode: .videoChat, options: [.defaultToSpeaker, .allowBluetooth])
                    try session.setActive(true)
                } catch {
                    // Permission can still be requested; WebKit and iOS determine actual capture access.
                }
                if statuses.allSatisfy({ $0 == .authorized }) {
                    decisionHandler(.grant)
                } else {
                    // Ask only after the portal itself requests camera or microphone access.
                    decisionHandler(.prompt)
                }
            }
        }

        func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
            let alert = UIAlertController(title: "Learning Portal", message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completionHandler() })
            guard let presenter = topViewController() else { completionHandler(); return }
            presenter.present(alert, animated: true)
        }

        func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
            let alert = UIAlertController(title: "Learning Portal", message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { _ in completionHandler(false) })
            alert.addAction(UIAlertAction(title: "Continue", style: .default) { _ in completionHandler(true) })
            guard let presenter = topViewController() else { completionHandler(false); return }
            presenter.present(alert, animated: true)
        }

        private func isGoogleAuthenticationURL(_ url: URL) -> Bool {
            let host = (url.host ?? "").lowercased()
            return host == "accounts.google.com" || host == "oauth2.googleapis.com"
        }

        private func uniqueURL(in directory: URL, name: String) -> URL {
            let base = URL(fileURLWithPath: name).deletingPathExtension().lastPathComponent
            let ext = URL(fileURLWithPath: name).pathExtension
            var candidate = directory.appendingPathComponent(name)
            var counter = 1
            while FileManager.default.fileExists(atPath: candidate.path) {
                let next = ext.isEmpty ? "\(base)-\(counter)" : "\(base)-\(counter).\(ext)"
                candidate = directory.appendingPathComponent(next)
                counter += 1
            }
            return candidate
        }

        private func topViewController() -> UIViewController? {
            let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            let root = scenes.flatMap { $0.windows }.first(where: \.isKeyWindow)?.rootViewController
            var current = root
            while let presented = current?.presentedViewController { current = presented }
            return current
        }
    }
}
