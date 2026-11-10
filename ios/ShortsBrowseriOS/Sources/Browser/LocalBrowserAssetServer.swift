import Foundation
import Network

/// Serves the app-owned HTML/CSS/JS/JSON assets over a loopback-only HTTP origin.
/// A stable localhost origin is required by shared pages that use fetch() and localStorage.
/// The listener is explicitly bound to 127.0.0.1 and never to a LAN interface.
final class LocalBrowserAssetServer {
    private let queue = DispatchQueue(label: "com.shorts.downloader.local-assets", qos: .userInitiated)
    private let port: NWEndpoint.Port = NWEndpoint.Port(rawValue: 38471)!
    private var listener: NWListener?
    private var didCompleteStart = false
    private var startCompletion: ((Result<URL, Error>) -> Void)?
    private var rootURL: URL?
    private var rootPath = ""
    private(set) var baseURL: URL?

    init() {}

    func start(rootURL: URL, completion: @escaping (Result<URL, Error>) -> Void) {
        if let baseURL {
            DispatchQueue.main.async { completion(.success(baseURL)) }
            return
        }
        if listener != nil {
            startCompletion = completion
            return
        }
        self.startCompletion = completion
        let resolvedRoot = rootURL.standardizedFileURL.resolvingSymlinksInPath()
        self.rootURL = resolvedRoot
        self.rootPath = resolvedRoot.path.hasSuffix("/") ? resolvedRoot.path : resolvedRoot.path + "/"

        do {
            let parameters = NWParameters.tcp
            parameters.requiredLocalEndpoint = .hostPort(host: NWEndpoint.Host("127.0.0.1"), port: port)
            parameters.acceptLocalOnly = true
            let listener = try NWListener(using: parameters, on: port)
            self.listener = listener
            listener.stateUpdateHandler = { [weak self] state in
                guard let self else { return }
                switch state {
                case .ready:
                    guard !self.didCompleteStart else { return }
                    self.didCompleteStart = true
                    guard let address = URL(string: "http://127.0.0.1:\(self.port.rawValue)/") else {
                        let callback = self.startCompletion
                        self.startCompletion = nil
                        DispatchQueue.main.async { callback?(.failure(self.serverError(2, "Could not create the local browser origin."))) }
                        return
                    }
                    self.baseURL = address
                    let callback = self.startCompletion
                    self.startCompletion = nil
                    DispatchQueue.main.async { callback?(.success(address)) }
                case .failed(let error):
                    guard !self.didCompleteStart else { return }
                    self.didCompleteStart = true
                    let callback = self.startCompletion
                    self.startCompletion = nil
                    self.listener?.cancel()
                    self.listener = nil
                    DispatchQueue.main.async { callback?(.failure(error)) }
                case .cancelled:
                    break
                default:
                    break
                }
            }
            listener.newConnectionHandler = { [weak self] connection in
                self?.handle(connection)
            }
            listener.start(queue: queue)
        } catch {
            didCompleteStart = true
            startCompletion = nil
            DispatchQueue.main.async { completion(.failure(error)) }
        }
    }

    func stop() {
        listener?.cancel()
        listener = nil
        baseURL = nil
        didCompleteStart = false
        startCompletion = nil
    }

    private func handle(_ connection: NWConnection) {
        connection.start(queue: queue)
        receiveRequest(on: connection, accumulated: Data())
    }

    private func receiveRequest(on connection: NWConnection, accumulated: Data) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 16 * 1024) { [weak self] data, _, isComplete, error in
            guard let self else { connection.cancel(); return }
            var buffer = accumulated
            if let data { buffer.append(data) }
            let delimiter = Data([13, 10, 13, 10])
            if let range = buffer.range(of: delimiter) {
                let header = Data(buffer[..<range.lowerBound])
                self.route(header: header, connection: connection)
            } else if buffer.count > 64 * 1024 {
                self.respond(status: 431, reason: "Request Header Fields Too Large", mime: "text/plain", body: Data("Request too large".utf8), headOnly: false, on: connection)
            } else if let error {
                connection.cancel()
                _ = error
            } else if isComplete {
                self.respond(status: 400, reason: "Bad Request", mime: "text/plain", body: Data("Incomplete request".utf8), headOnly: false, on: connection)
            } else {
                self.receiveRequest(on: connection, accumulated: buffer)
            }
        }
    }

    private func route(header: Data, connection: NWConnection) {
        guard let rawHeader = String(data: header, encoding: .utf8),
              let firstLine = rawHeader.components(separatedBy: "\r\n").first else {
            respond(status: 400, reason: "Bad Request", mime: "text/plain", body: Data("Invalid request".utf8), headOnly: false, on: connection)
            return
        }
        let parts = firstLine.split(whereSeparator: { $0 == " " || $0 == "\t" })
        guard parts.count >= 2 else {
            respond(status: 400, reason: "Bad Request", mime: "text/plain", body: Data("Invalid request line".utf8), headOnly: false, on: connection)
            return
        }
        let method = String(parts[0]).uppercased()
        guard method == "GET" || method == "HEAD" else {
            respond(status: 405, reason: "Method Not Allowed", mime: "text/plain", body: Data("Only GET and HEAD are supported".utf8), headOnly: method == "HEAD", on: connection)
            return
        }
        let target = String(parts[1])
        let targetPath = target.split(separator: "?", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? target
        guard targetPath.hasPrefix("/"),
              let decoded = targetPath.removingPercentEncoding,
              !decoded.contains("\\"),
              !decoded.unicodeScalars.contains(where: { $0.value == 0 }),
              !decoded.split(separator: "/").contains("."),
              !decoded.split(separator: "/").contains("..") else {
            respond(status: 400, reason: "Bad Request", mime: "text/plain", body: Data("Invalid asset path".utf8), headOnly: method == "HEAD", on: connection)
            return
        }

        let relative = String(decoded.dropFirst())
        guard !relative.isEmpty, let rootURL else {
            respond(status: 404, reason: "Not Found", mime: "text/plain", body: Data("Asset not found".utf8), headOnly: method == "HEAD", on: connection)
            return
        }
        let fileURL = rootURL.appendingPathComponent(relative).standardizedFileURL.resolvingSymlinksInPath()
        guard fileURL.path.hasPrefix(rootPath) else {
            respond(status: 403, reason: "Forbidden", mime: "text/plain", body: Data("Asset path rejected".utf8), headOnly: method == "HEAD", on: connection)
            return
        }
        var isDirectory: ObjCBool = false
        guard FileManager.default.fileExists(atPath: fileURL.path, isDirectory: &isDirectory), !isDirectory.boolValue,
              let body = try? Data(contentsOf: fileURL, options: [.mappedIfSafe]) else {
            respond(status: 404, reason: "Not Found", mime: "text/plain", body: Data("Asset not found".utf8), headOnly: method == "HEAD", on: connection)
            return
        }
        respond(status: 200, reason: "OK", mime: mimeType(for: fileURL), body: body, headOnly: method == "HEAD", on: connection)
    }

    private func respond(status: Int, reason: String, mime: String, body: Data, headOnly: Bool, on connection: NWConnection) {
        let headers = [
            "HTTP/1.1 \(status) \(reason)",
            "Content-Type: \(mime)",
            "Content-Length: \(body.count)",
            "Cache-Control: no-cache",
            "X-Content-Type-Options: nosniff",
            "Connection: close",
            "\r\n"
        ].joined(separator: "\r\n")
        var response = Data(headers.utf8)
        if !headOnly { response.append(body) }
        connection.send(content: response, completion: .contentProcessed { _ in connection.cancel() })
    }

    private func mimeType(for url: URL) -> String {
        switch url.pathExtension.lowercased() {
        case "html", "htm": return "text/html; charset=utf-8"
        case "css": return "text/css; charset=utf-8"
        case "js", "mjs": return "application/javascript; charset=utf-8"
        case "json", "map": return "application/json; charset=utf-8"
        case "svg": return "image/svg+xml"
        case "png": return "image/png"
        case "jpg", "jpeg": return "image/jpeg"
        case "webp": return "image/webp"
        case "gif": return "image/gif"
        case "ico": return "image/x-icon"
        case "woff": return "font/woff"
        case "woff2": return "font/woff2"
        case "ttf": return "font/ttf"
        case "otf": return "font/otf"
        case "mp3": return "audio/mpeg"
        case "m4a": return "audio/mp4"
        case "mp4": return "video/mp4"
        case "pdf": return "application/pdf"
        default: return "application/octet-stream"
        }
    }

    private func serverError(_ code: Int, _ message: String) -> NSError {
        NSError(domain: "ShortsBrowser.LocalAssetServer", code: code, userInfo: [NSLocalizedDescriptionKey: message])
    }
}
