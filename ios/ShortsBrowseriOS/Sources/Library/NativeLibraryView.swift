import AVKit
import QuickLook
import SwiftUI

struct NativeLibraryView: View {
    @ObservedObject var model: BrowserExperienceModel
    let section: String
    @State private var previewFile: PreviewFile?

    private var filteredFiles: [URL] {
        switch section.lowercased() {
        case "music": return model.downloadedFiles.filter { ["mp3", "m4a", "aac", "wav", "flac", "ogg"].contains($0.pathExtension.lowercased()) }
        case "videos": return model.downloadedFiles.filter { ["mp4", "mov", "m4v", "webm", "mkv"].contains($0.pathExtension.lowercased()) }
        default: return model.downloadedFiles
        }
    }

    var body: some View {
        List {
            if filteredFiles.isEmpty {
                VStack(spacing: 10) {
                    Image(systemName: section == "music" ? "music.note" : section == "videos" ? "film" : "tray.and.arrow.down")
                        .font(.system(size: 30)).foregroundStyle(BrandStyle.gold)
                    Text("No files yet").font(.headline).foregroundStyle(.white)
                    Text("Files downloaded in Shorts Browser will appear here.")
                        .font(.caption).foregroundStyle(BrandStyle.muted).multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 34)
                .listRowBackground(Color.clear)
            } else {
                ForEach(filteredFiles, id: \.absoluteString) { url in
                    Button { previewFile = PreviewFile(url: url) } label: {
                        HStack(spacing: 12) {
                            Image(systemName: symbol(for: url))
                                .font(.system(size: 19, weight: .semibold))
                                .foregroundStyle(BrandStyle.gold)
                                .frame(width: 38, height: 38)
                                .background(BrandStyle.raised, in: RoundedRectangle(cornerRadius: 10))
                            VStack(alignment: .leading, spacing: 3) {
                                Text(url.lastPathComponent).font(.subheadline.weight(.semibold)).lineLimit(1)
                                Text(url.pathExtension.uppercased().isEmpty ? "FILE" : url.pathExtension.uppercased())
                                    .font(.caption2).foregroundStyle(BrandStyle.muted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").font(.caption.weight(.bold)).foregroundStyle(BrandStyle.muted)
                        }
                        .foregroundStyle(.white)
                        .padding(.vertical, 3)
                    }
                    .listRowBackground(BrandStyle.surface)
                    .contextMenu { ShareLink(item: url) { Label("Share file", systemImage: "square.and.arrow.up") } }
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(BrandStyle.background)
        .navigationTitle(sectionTitle)
        .onAppear { model.refreshDownloads() }
        .sheet(item: $previewFile) { file in
            NavigationStack {
                Group {
                    if ["mp3", "m4a", "aac", "wav", "flac", "ogg", "mp4", "mov", "m4v", "webm", "mkv"].contains(file.url.pathExtension.lowercased()) {
                        MediaFilePreview(url: file.url)
                    } else if file.url.pathExtension.lowercased() == "pdf" {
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

    private var sectionTitle: String {
        switch section.lowercased() {
        case "music": return "My music"
        case "videos": return "My videos"
        default: return "Downloads"
        }
    }

    private func symbol(for url: URL) -> String {
        let ext = url.pathExtension.lowercased()
        if ["mp3", "m4a", "aac", "wav", "flac", "ogg"].contains(ext) { return "music.note" }
        if ["mp4", "mov", "m4v", "webm", "mkv"].contains(ext) { return "film" }
        if ext == "pdf" { return "doc.richtext" }
        return "doc"
    }
}

private struct PreviewFile: Identifiable {
    let url: URL
    var id: String { url.absoluteString }
}

private struct MediaFilePreview: View {
    let url: URL
    @State private var player: AVPlayer?

    var body: some View {
        Group {
            if let player {
                VideoPlayer(player: player).onAppear { player.play() }
            } else {
                ProgressView().tint(BrandStyle.gold)
            }
        }
        .background(.black)
        .onAppear { player = AVPlayer(url: url) }
        .onDisappear { player?.pause(); player = nil }
    }
}
