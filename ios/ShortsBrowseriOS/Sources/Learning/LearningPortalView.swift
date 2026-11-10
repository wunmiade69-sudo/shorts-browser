import Combine
import SwiftUI

struct LearningPortalView: View {
    @StateObject private var model = LearningBrowserModel()
    @State private var previewFile: DownloadedLearningFile?
    private let configuration = LAMPPortalConfiguration()

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button { model.goBack() } label: { Image(systemName: "chevron.left") }
                    .disabled(!model.canGoBack)
                Button { model.goForward() } label: { Image(systemName: "chevron.right") }
                    .disabled(!model.canGoForward)
                VStack(alignment: .leading, spacing: 2) {
                    Text(model.title).font(.subheadline.weight(.semibold)).lineLimit(1)
                    HStack(spacing: 4) {
                        Image(systemName: "lock.fill").font(.system(size: 9))
                        Text(model.currentURL?.host ?? LAMPPortalConfiguration.candidateHost).font(.caption2).lineLimit(1)
                    }.foregroundStyle(BrandStyle.green)
                }
                Spacer(minLength: 2)
                Button { model.reload() } label: { Image(systemName: "arrow.clockwise") }
            }
            .font(.system(size: 17, weight: .medium))
            .foregroundStyle(.white)
            .padding(.horizontal, 16)
            .padding(.vertical, 11)
            .background(BrandStyle.surface)

            if model.isLoading { ProgressView().tint(BrandStyle.gold).frame(height: 2) }
            LearningWebView(configuration: configuration, model: model)
                .background(.white)

            if let error = model.lastError {
                HStack(spacing: 8) {
                    Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(.orange)
                    Text(error).font(.caption).lineLimit(2)
                    Spacer()
                    Button("Retry") { model.reload() }.font(.caption.weight(.semibold))
                }
                .padding(10).background(BrandStyle.surface)
            }
        }
        .background(BrandStyle.background)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .navigationBar)
        .onReceive(model.$downloadedFile.compactMap { $0 }) { previewFile = $0 }
        .sheet(item: $previewFile) { file in
            NavigationStack {
                Group {
                    if file.url.pathExtension.lowercased() == "pdf" {
                        PDFPreviewView(url: file.url)
                    } else {
                        QuickLookPreviewView(url: file.url)
                    }
                }
                .navigationTitle(file.url.lastPathComponent)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Done") { previewFile = nil } } }
            }
        }
    }
}
