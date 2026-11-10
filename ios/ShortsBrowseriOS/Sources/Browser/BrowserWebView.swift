import SwiftUI
import UIKit
import WebKit

struct BrowserWebView: UIViewRepresentable {
    @ObservedObject var model: BrowserExperienceModel

    func makeCoordinator() -> Coordinator { Coordinator(model: model) }

    func makeUIView(context: Context) -> WKWebView {
        guard let root = Bundle.main.resourceURL?.appendingPathComponent("BrowserAssets", isDirectory: true),
              FileManager.default.fileExists(atPath: root.appendingPathComponent("browser.html").path) else {
            let fallback = WKWebView(frame: .zero)
            model.didFail(NSError(domain: "ShortsBrowser", code: 10, userInfo: [NSLocalizedDescriptionKey: "Shared browser interface assets are missing from this iOS build."]))
            return fallback
        }

        let configuration = WKWebViewConfiguration()
        let assetServer = LocalBrowserAssetServer()
        context.coordinator.assetServer = assetServer
        configuration.allowsInlineMediaPlayback = true
        configuration.mediaTypesRequiringUserActionForPlayback = [.audio, .video]
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false

        let view = WKWebView(frame: .zero, configuration: configuration)
        view.navigationDelegate = context.coordinator
        view.uiDelegate = context.coordinator
        view.allowsBackForwardNavigationGestures = true
        view.scrollView.contentInsetAdjustmentBehavior = .automatic
        view.isOpaque = false
        view.backgroundColor = UIColor(red: 0.055, green: 0.067, blue: 0.086, alpha: 1)

        model.attach(view, assetsRoot: root)
        assetServer.start(rootURL: root) { result in
            Task { @MainActor in
                switch result {
                case .success(let baseURL):
                    model.attachAssetServer(baseURL: baseURL)
                    model.loadHome()
                case .failure(let error):
                    model.didFail(error)
                }
            }
        }
        return view
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.stopLoading()
        coordinator.assetServer?.stop()
        coordinator.assetServer = nil
        uiView.navigationDelegate = nil
        uiView.uiDelegate = nil
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate, WKDownloadDelegate {
        private let model: BrowserExperienceModel
        var assetServer: LocalBrowserAssetServer?
        private var pendingDownloads: [ObjectIdentifier: URL] = [:]

        init(model: BrowserExperienceModel) { self.model = model }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) { model.didStart() }
        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { model.didFinish() }
        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { model.didFail(error) }
        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { model.didFail(error) }

        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            guard let url = navigationAction.request.url else { decisionHandler(.cancel); return }
            let scheme = url.scheme?.lowercased() ?? ""
            if scheme == "shorts" {
                Task { @MainActor in model.handleCommand(url) }
                decisionHandler(.cancel)
                return
            }
            if scheme == "http" || scheme == "https" {
                if isLoopbackURL(url) {
                    let isBundledAsset = url.scheme?.lowercased() == "http"
                        && url.host == "127.0.0.1"
                        && url.port == 38471
                    decisionHandler(isBundledAsset ? .allow : .cancel)
                } else {
                    decisionHandler(.allow)
                }
                return
            }
            if ["mailto", "tel"].contains(scheme) { UIApplication.shared.open(url) }
            decisionHandler(.cancel)
        }

        func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
            guard navigationAction.targetFrame == nil, let url = navigationAction.request.url,
                  ["http", "https"].contains(url.scheme?.lowercased() ?? ""), navigationAction.navigationType == .linkActivated else { return nil }
            model.navigate(to: url)
            return nil
        }

        func webView(_ webView: WKWebView, decidePolicyFor navigationResponse: WKNavigationResponse, decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void) {
            if !navigationResponse.canShowMIMEType,
               let url = navigationResponse.response.url,
               ["http", "https"].contains(url.scheme?.lowercased() ?? "") {
                decisionHandler(.download)
            } else {
                decisionHandler(.allow)
            }
        }

        func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) { download.delegate = self }
        func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) { download.delegate = self }

        func download(_ download: WKDownload, decideDestinationUsing response: URLResponse, suggestedFilename: String, completionHandler: @escaping (URL?) -> Void) {
            do {
                let folder = try model.downloadDirectory()
                let safeName = URL(fileURLWithPath: suggestedFilename).lastPathComponent
                let destination = uniqueURL(in: folder, filename: safeName.isEmpty ? "download" : safeName)
                pendingDownloads[ObjectIdentifier(download)] = destination
                completionHandler(destination)
            } catch {
                completionHandler(nil)
                Task { @MainActor in model.didFail(error) }
            }
        }

        func downloadDidFinish(_ download: WKDownload) {
            pendingDownloads.removeValue(forKey: ObjectIdentifier(download))
            Task { @MainActor in model.refreshDownloads() }
        }

        func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
            pendingDownloads.removeValue(forKey: ObjectIdentifier(download))
            Task { @MainActor in model.didFail(error) }
        }

        func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
            presentAlert(title: "Website message", message: message, completion: completionHandler)
        }

        func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
            let alert = UIAlertController(title: "Website confirmation", message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { _ in completionHandler(false) })
            alert.addAction(UIAlertAction(title: "Continue", style: .default) { _ in completionHandler(true) })
            guard let presenter = topViewController() else { completionHandler(false); return }
            presenter.present(alert, animated: true)
        }

        private func isLoopbackURL(_ url: URL) -> Bool {
            let host = (url.host ?? "").lowercased()
            return host == "127.0.0.1" || host == "localhost" || host == "::1"
        }

        private func presentAlert(title: String, message: String, completion: @escaping () -> Void) {
            let alert = UIAlertController(title: title, message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completion() })
            guard let presenter = topViewController() else { completion(); return }
            presenter.present(alert, animated: true)
        }

        private func uniqueURL(in directory: URL, filename: String) -> URL {
            let clean = URL(fileURLWithPath: filename).lastPathComponent
            let base = URL(fileURLWithPath: clean).deletingPathExtension().lastPathComponent
            let ext = URL(fileURLWithPath: clean).pathExtension
            var candidate = directory.appendingPathComponent(clean)
            var index = 1
            while FileManager.default.fileExists(atPath: candidate.path) {
                let name = ext.isEmpty ? "\(base)-\(index)" : "\(base)-\(index).\(ext)"
                candidate = directory.appendingPathComponent(name)
                index += 1
            }
            return candidate
        }

        private func topViewController() -> UIViewController? {
            let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            var current = scenes.flatMap { $0.windows }.first(where: \.isKeyWindow)?.rootViewController
            while let presented = current?.presentedViewController { current = presented }
            return current
        }
    }
}
