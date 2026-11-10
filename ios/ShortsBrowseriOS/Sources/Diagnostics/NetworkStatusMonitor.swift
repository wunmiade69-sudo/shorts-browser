import Combine
import Foundation
import Network

@MainActor
final class NetworkStatusMonitor: ObservableObject {
    @Published private(set) var isConnected = true
    @Published private(set) var interfaceName = "Checking connection"

    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "com.shorts.browser.ios.network-monitor")
    private var hasStarted = false

    func start() {
        guard !hasStarted else { return }
        hasStarted = true
        monitor.pathUpdateHandler = { [weak self] path in
            let connected = path.status == .satisfied
            let interface: String
            if path.usesInterfaceType(.wifi) { interface = "Wi-Fi" }
            else if path.usesInterfaceType(.cellular) { interface = "Mobile data" }
            else if path.usesInterfaceType(.wiredEthernet) { interface = "Ethernet" }
            else { interface = connected ? "Connected" : "Offline" }
            Task { @MainActor [weak self] in
                self?.isConnected = connected
                self?.interfaceName = interface
            }
        }
        monitor.start(queue: queue)
    }
}
