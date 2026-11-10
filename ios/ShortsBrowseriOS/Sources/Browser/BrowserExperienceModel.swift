import Combine
import Foundation
import WebKit

@MainActor
enum BrowserSheet: Identifiable {
    case learning
    case library(section: String)
    case diagnostics
    case unavailable(title: String, detail: String)
    case websiteData

    var id: String {
        switch self {
        case .learning: return "learning"
        case .library(let section): return "library-\(section)"
        case .diagnostics: return "diagnostics"
        case .unavailable(let title, _): return "unavailable-\(title)"
        case .websiteData: return "website-data"
        }
    }
}

@MainActor
final class BrowserExperienceModel: ObservableObject {
    @Published private(set) var title = "Shorts Browser"
    @Published private(set) var currentURL: URL?
    @Published private(set) var isLoading = false
    @Published private(set) var canGoBack = false
    @Published private(set) var canGoForward = false
    @Published private(set) var isAppPage = true
    @Published private(set) var lastError: String?
    @Published private(set) var downloadedFiles: [URL] = []
    @Published var addressText = ""
    @Published var presentedSheet: BrowserSheet?

    weak var webView: WKWebView?
    private(set) var browserAssetsRoot: URL?
    private(set) var localAssetBaseURL: URL?
    private let downloadFolderName = "ShortsDownloads"

    func attach(_ webView: WKWebView, assetsRoot: URL) {
        self.webView = webView
        self.browserAssetsRoot = assetsRoot
        refreshDownloads()
        refreshState()
    }

    func attachAssetServer(baseURL: URL) {
        localAssetBaseURL = baseURL
    }

    func isBundledAssetURL(_ url: URL) -> Bool {
        guard let base = localAssetBaseURL else { return false }
        return url.scheme?.lowercased() == base.scheme?.lowercased()
            && url.host?.lowercased() == base.host?.lowercased()
            && url.port == base.port
    }

    func loadHome() { loadLocalAsset("browser.html") }

    func loadLocalAsset(_ relativePath: String) {
        guard let root = browserAssetsRoot else {
            lastError = "The bundled browser interface is unavailable."
            return
        }
        let candidate = root.appendingPathComponent(relativePath).standardizedFileURL
        let rootPath = root.standardizedFileURL.path + "/"
        guard candidate.path.hasPrefix(rootPath), FileManager.default.fileExists(atPath: candidate.path) else {
            lastError = "This section is not included in this iOS build yet."
            return
        }
        guard let baseURL = localAssetBaseURL else {
            lastError = "The local browser interface is still starting. Please try again."
            return
        }
        let normalized = relativePath.split(separator: "/").map(String.init).joined(separator: "/")
        guard var components = URLComponents(url: baseURL, resolvingAgainstBaseURL: false) else {
            lastError = "This local section could not be opened."
            return
        }
        components.path = "/" + normalized
        guard let localURL = components.url else {
            lastError = "This local section could not be opened."
            return
        }
        isAppPage = true
        lastError = nil
        addressText = ""
        webView?.load(URLRequest(url: localURL, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 15))
    }

    func navigate(to url: URL) {
        guard let scheme = url.scheme?.lowercased(), ["http", "https"].contains(scheme),
              url.host != nil, url.user == nil, url.password == nil else {
            presentedSheet = .unavailable(title: "Address not supported", detail: "Enter a valid HTTP or HTTPS website address.")
            return
        }
        isAppPage = false
        lastError = nil
        addressText = url.absoluteString
        webView?.load(URLRequest(url: url, cachePolicy: .useProtocolCachePolicy, timeoutInterval: 45))
    }

    func search(_ rawQuery: String) {
        let query = rawQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return }
        if let direct = Self.directURL(from: query) {
            navigate(to: direct)
            return
        }
        let engine = UserDefaults.standard.string(forKey: "shorts-ios-search-engine") ?? "google"
        let base: String
        let parameter: String
        switch engine {
        case "bing": base = "https://www.bing.com/search"; parameter = "q"
        case "brave": base = "https://search.brave.com/search"; parameter = "q"
        case "duckduckgo": base = "https://duckduckgo.com/"; parameter = "q"
        case "yahoo": base = "https://search.yahoo.com/search"; parameter = "p"
        case "ecosia": base = "https://www.ecosia.org/search"; parameter = "q"
        case "startpage": base = "https://www.startpage.com/sp/search"; parameter = "query"
        case "youtube": base = "https://www.youtube.com/results"; parameter = "search_query"
        case "wikipedia": base = "https://en.wikipedia.org/w/index.php"; parameter = "search"
        default: base = "https://www.google.com/search"; parameter = "q"
        }
        if var components = URLComponents(string: base) {
            components.queryItems = [URLQueryItem(name: parameter, value: query)]
            if let url = components.url { navigate(to: url) }
        }
    }

    func goBack() { if webView?.canGoBack == true { webView?.goBack() } }
    func goForward() { if webView?.canGoForward == true { webView?.goForward() } }
    func reload() { webView?.reload() }

    func refreshState() {
        guard let webView else { return }
        currentURL = webView.url
        title = webView.title?.isEmpty == false ? (webView.title ?? "Shorts Browser") : "Shorts Browser"
        canGoBack = webView.canGoBack
        canGoForward = webView.canGoForward
        addressText = webView.url?.absoluteString ?? addressText
        if let url = webView.url {
            isAppPage = isBundledAssetURL(url)
        }
    }

    func didStart() { isLoading = true; lastError = nil; refreshState() }
    func didFinish() { isLoading = false; refreshState() }
    func didFail(_ error: Error) { isLoading = false; lastError = error.localizedDescription; refreshState() }

    func handleCommand(_ command: URL) {
        let action = (command.host ?? "").lowercased()
        let components = URLComponents(url: command, resolvingAgainstBaseURL: false)
        func value(_ key: String) -> String? { components?.queryItems?.first(where: { $0.name == key })?.value }

        switch action {
        case "screen":
            // The shared browser JavaScript owns home/search/settings panel visibility.
            break
        case "searchscreen", "focussearch":
            webView?.evaluateJavaScript("window.ShortsBrowser && window.ShortsBrowser.showSearchPanel(true, true)", completionHandler: nil)
        case "search":
            search(value("q") ?? "")
        case "open":
            guard let raw = value("url"), let target = URL(string: raw) else { return }
            navigate(to: target)
        case "home":
            loadHome()
        case "reading":
            loadLocalAsset("reading/index.html")
        case "games":
            loadLocalAsset("games/index.html")
        case "library":
            presentedSheet = .library(section: value("section") ?? "all")
        case "setsearch":
            let allowed = ["google", "bing", "brave", "duckduckgo", "yahoo", "ecosia", "startpage", "youtube", "wikipedia"]
            if let engine = value("engine"), allowed.contains(engine) {
                UserDefaults.standard.set(engine, forKey: "shorts-ios-search-engine")
            }
        case "diagnostics":
            presentedSheet = .diagnostics
        case "sitesettings", "cleardata":
            presentedSheet = .websiteData
        case "clearhistory":
            webView?.evaluateJavaScript("localStorage.removeItem('shorts-browser-recent-sites-v1'); localStorage.removeItem('shorts-browser-search-history-v1'); window.ShortsBrowser && window.ShortsBrowser.setNativeRecents([]);", completionHandler: nil)
        case "cookiepolicy", "trackerpolicy":
            presentedSheet = .unavailable(title: "Privacy setting", detail: "This control is not yet mapped to an iOS WebKit setting. iOS uses WebKit's built-in tracking protections; Android-specific tracker and cookie controls are not reported as active here.")
        case "downloadpolicy":
            UserDefaults.standard.set(value("wifi") == "1", forKey: "shorts-ios-wifi-only-downloads")
            presentedSheet = .unavailable(title: "Download preference saved", detail: "The Wi-Fi-only preference is saved. Per-download network enforcement is part of the next iOS download-manager milestone.")
        case "private", "vault", "backup", "nearby", "cleaner", "studio", "updates", "defaultbrowser", "hymns":
            let title = action == "studio" ? "Media Studio" : action == "nearby" ? "Send & Receive" : action.capitalized
            presentedSheet = .unavailable(title: title, detail: "This capability exists in the Android edition but its native iOS equivalent has not yet been ported. The rest of Shorts Browser remains available.")
        default:
            presentedSheet = .unavailable(title: "Feature not yet available", detail: "This Android-specific action does not have an iOS implementation in this milestone.")
        }
    }

    func downloadDirectory() throws -> URL {
        let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let folder = documents.appendingPathComponent(downloadFolderName, isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder
    }

    func refreshDownloads() {
        guard let folder = try? downloadDirectory() else { downloadedFiles = []; return }
        let files = (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.contentModificationDateKey], options: [.skipsHiddenFiles])) ?? []
        downloadedFiles = files.sorted { lhs, rhs in
            let left = (try? lhs.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            let right = (try? rhs.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            return left > right
        }
    }

    private static func directURL(from input: String) -> URL? {
        let candidate = input.contains("://") ? input : (input.contains(".") && !input.contains(" ") ? "https://" + input : "")
        guard !candidate.isEmpty, let url = URL(string: candidate),
              ["http", "https"].contains(url.scheme?.lowercased() ?? ""), url.host != nil,
              url.user == nil, url.password == nil else { return nil }
        return url
    }
}
