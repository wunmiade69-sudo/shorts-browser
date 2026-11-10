import AVFoundation
import CoreLocation
import SwiftUI
import UIKit

struct CompatibilityDiagnosticsView: View {
    @State private var cameraStatus = AVCaptureDevice.authorizationStatus(for: .video)
    @State private var microphoneStatus = AVCaptureDevice.authorizationStatus(for: .audio)
    @State private var locationStatus = CLLocationManager().authorizationStatus
    @StateObject private var networkMonitor = NetworkStatusMonitor()

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("DEVICE READINESS").font(.caption.weight(.bold)).tracking(1.5).foregroundStyle(BrandStyle.gold)
            statusRow("Camera", detail: cameraText, icon: "camera.fill")
            statusRow("Microphone", detail: microphoneText, icon: "mic.fill")
            statusRow("Location", detail: locationText, icon: "location.fill")
            statusRow("Network", detail: networkMonitor.isConnected ? "\(networkMonitor.interfaceName) available" : "No network connection", icon: networkMonitor.isConnected ? "wifi" : "wifi.slash")
            statusRow("Speaker audio", detail: "Uses the iPhone speaker or connected headphones", icon: "speaker.wave.2.fill")
            statusRow("PDF files", detail: "Inline viewing and downloaded-file preview", icon: "doc.richtext")
            statusRow("Google sign-in", detail: "Must use a system/native OAuth flow; embedded Google login is blocked by policy", icon: "person.crop.circle.badge.checkmark")
            Text("Permissions are requested only when the learning portal needs them.")
                .font(.caption).foregroundStyle(BrandStyle.muted).padding(.top, 3)
            if cameraStatus == .denied || microphoneStatus == .denied || locationStatus == .denied {
                Button {
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                } label: {
                    Label("Open iPhone Settings", systemImage: "gearshape")
                        .font(.caption.weight(.semibold)).foregroundStyle(BrandStyle.gold)
                }
                .padding(.top, 2)
            }
        }
        .onAppear { refresh(); networkMonitor.start() }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in refresh() }
    }

    private var cameraText: String { captureText(cameraStatus) }
    private var microphoneText: String { captureText(microphoneStatus) }
    private var locationText: String {
        switch locationStatus {
        case .authorizedAlways, .authorizedWhenInUse: return "Allowed while using the app"
        case .denied: return "Denied in iOS Settings"
        case .restricted: return "Restricted by device policy"
        case .notDetermined: return "Not requested yet"
        @unknown default: return "Unavailable"
        }
    }

    private func captureText(_ status: AVAuthorizationStatus) -> String {
        switch status {
        case .authorized: return "Allowed"
        case .denied: return "Denied in iOS Settings"
        case .restricted: return "Restricted by device policy"
        case .notDetermined: return "Not requested yet"
        @unknown default: return "Unavailable"
        }
    }

    private func refresh() {
        cameraStatus = AVCaptureDevice.authorizationStatus(for: .video)
        microphoneStatus = AVCaptureDevice.authorizationStatus(for: .audio)
        locationStatus = CLLocationManager().authorizationStatus
    }

    private func statusRow(_ title: String, detail: String, icon: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: icon).foregroundStyle(BrandStyle.gold).frame(width: 22)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(.white)
                Text(detail).font(.caption).foregroundStyle(BrandStyle.muted)
            }
            Spacer(minLength: 0)
        }
    }
}
