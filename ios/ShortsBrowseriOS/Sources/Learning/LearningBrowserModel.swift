import Combine
import Foundation
import WebKit

@MainActor
final class LearningBrowserModel: ObservableObject {
    @Published private(set) var title = "Learning Portal"
    @Published private(set) var currentURL: URL?
    @Published private(set) var isLoading = false
    @Published private(set) var canGoBack = false
    @Published private(set) var canGoForward = false
    @Published private(set) var lastError: String?
    @Published var downloadedFile: DownloadedLearningFile?

    weak var webView: WKWebView?

    func attach(_ webView: WKWebView) {
        self.webView = webView
        refreshState()
    }

    func load(_ url: URL) { webView?.load(URLRequest(url: url, cachePolicy: .useProtocolCachePolicy, timeoutInterval: 45)) }
    func goBack() { if webView?.canGoBack == true { webView?.goBack() } }
    func goForward() { if webView?.canGoForward == true { webView?.goForward() } }
    func reload() { webView?.reload() }

    func refreshState() {
        currentURL = webView?.url
        title = webView?.title?.isEmpty == false ? (webView?.title ?? "Learning Portal") : "Learning Portal"
        canGoBack = webView?.canGoBack ?? false
        canGoForward = webView?.canGoForward ?? false
    }

    func didStart() { isLoading = true; lastError = nil; refreshState() }
    func didFinish() { isLoading = false; refreshState() }
    func didFail(_ error: Error) { isLoading = false; lastError = error.localizedDescription; refreshState() }
}

struct DownloadedLearningFile: Identifiable {
    let id = UUID()
    let url: URL
}
