import SwiftUI
import WebKit

struct WebsiteDataManagementView: View {
    let onDone: () -> Void
    @State private var isClearing = false
    @State private var resultMessage: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                Label("Website data", systemImage: "externaldrive.badge.icloud")
                    .font(.title3.bold()).foregroundStyle(.white)
                Text("Clear cookies, cached website files and local website storage used by the browser. Downloaded files and the offline Reading Library are kept.")
                    .font(.subheadline).foregroundStyle(BrandStyle.muted)
                Button(role: .destructive) { clearWebsiteData() } label: {
                    HStack {
                        if isClearing { ProgressView().tint(.white) }
                        Text(isClearing ? "Clearing…" : "Clear website data")
                        Spacer()
                        Image(systemName: "trash")
                    }
                    .font(.subheadline.weight(.semibold))
                    .padding(14)
                    .background(Color.red.opacity(0.15), in: RoundedRectangle(cornerRadius: 13))
                }
                .disabled(isClearing)
                if let resultMessage {
                    Text(resultMessage).font(.caption).foregroundStyle(BrandStyle.green)
                }
                Spacer()
            }
            .padding(20)
            .background(BrandStyle.background)
            .navigationTitle("Privacy and storage")
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Done", action: onDone) } }
        }
    }

    private func clearWebsiteData() {
        isClearing = true
        let store = WKWebsiteDataStore.default()
        let types = WKWebsiteDataStore.allWebsiteDataTypes()
        store.removeData(ofTypes: types, modifiedSince: .distantPast) {
            isClearing = false
            resultMessage = "Website data cleared. Downloads and offline reading files were kept."
        }
    }
}
