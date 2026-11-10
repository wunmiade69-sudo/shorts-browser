import SwiftUI

struct BrowserExperienceView: View {
    @StateObject private var model = BrowserExperienceModel()
    @State private var addressDraft = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if !model.isAppPage {
                    addressBar
                }
                if model.isLoading {
                    ProgressView().progressViewStyle(.linear).tint(BrandStyle.gold).frame(height: 2)
                }
                BrowserWebView(model: model)
                    .background(BrandStyle.background)
                if let error = model.lastError {
                    HStack(spacing: 8) {
                        Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(.orange)
                        Text(error).font(.caption).lineLimit(2)
                        Spacer(minLength: 4)
                        Button("Retry") { model.reload() }.font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 12).padding(.vertical, 9)
                    .background(BrandStyle.surface)
                }
            }
            .background(BrandStyle.background.ignoresSafeArea())
            .navigationTitle(model.isAppPage ? "" : model.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(BrandStyle.background, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Menu {
                        Button { model.presentedSheet = .learning } label: {
                            Label("Learning Mode", systemImage: "graduationcap.fill")
                        }
                        Button { model.presentedSheet = .diagnostics } label: {
                            Label("Device readiness", systemImage: "checkmark.shield")
                        }
                        Button { model.presentedSheet = .library(section: "downloads") } label: {
                            Label("Downloads", systemImage: "arrow.down.circle")
                        }
                    } label: {
                        Image(systemName: "graduationcap.circle.fill")
                            .font(.system(size: 21, weight: .medium))
                            .foregroundStyle(BrandStyle.gold)
                            .accessibilityLabel("Learning and app tools")
                    }
                }
            }
            .sheet(item: $model.presentedSheet) { sheet in
                sheetContent(for: sheet)
                    .presentationDetents(sheetDetents(for: sheet))
                    .presentationDragIndicator(.visible)
            }
        }
        .preferredColorScheme(.dark)
    }

    private var addressBar: some View {
        HStack(spacing: 8) {
            Button { model.goBack() } label: { Image(systemName: "chevron.left") }
                .disabled(!model.canGoBack)
            Button { model.goForward() } label: { Image(systemName: "chevron.right") }
                .disabled(!model.canGoForward)
            TextField("Search or enter address", text: $addressDraft)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .keyboardType(.URL)
                .submitLabel(.go)
                .onSubmit { openAddress() }
                .font(.system(size: 14))
                .padding(.horizontal, 11)
                .padding(.vertical, 9)
                .background(BrandStyle.raised, in: RoundedRectangle(cornerRadius: 11))
            Button { openAddress() } label: { Image(systemName: "arrow.right") }
            Button { model.loadHome() } label: { Image(systemName: "house") }
        }
        .font(.system(size: 15, weight: .semibold))
        .foregroundStyle(.white)
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(BrandStyle.surface)
        .onAppear { addressDraft = model.addressText }
        .onChange(of: model.addressText) { newValue in addressDraft = newValue }
    }

    private func openAddress() {
        model.search(addressDraft)
    }

    @ViewBuilder
    private func sheetContent(for sheet: BrowserSheet) -> some View {
        switch sheet {
        case .learning:
            NavigationStack {
                LearningPortalView()
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Done") { model.presentedSheet = nil }
                        }
                    }
            }
        case .library(let section):
            NavigationStack {
                NativeLibraryView(model: model, section: section)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Done") { model.presentedSheet = nil }
                        }
                    }
            }
        case .diagnostics:
            NavigationStack {
                ScrollView {
                    BrandCard { CompatibilityDiagnosticsView() }
                        .padding(16)
                }
                .background(BrandStyle.background)
                .navigationTitle("Device readiness")
                .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Done") { model.presentedSheet = nil } } }
            }
        case .unavailable(let title, let detail):
            NavigationStack {
                VStack(alignment: .leading, spacing: 14) {
                    Image(systemName: "info.circle.fill").font(.system(size: 30)).foregroundStyle(BrandStyle.gold)
                    Text(title).font(.title3.bold()).foregroundStyle(.white)
                    Text(detail).font(.subheadline).foregroundStyle(BrandStyle.muted)
                    Spacer()
                }
                .padding(22)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(BrandStyle.background)
                .navigationTitle("Shorts Browser")
                .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Done") { model.presentedSheet = nil } } }
            }
        case .websiteData:
            WebsiteDataManagementView(onDone: { model.presentedSheet = nil })
        }
    }

    private func sheetDetents(for sheet: BrowserSheet) -> Set<PresentationDetent> {
        switch sheet {
        case .learning: return [.large]
        case .library: return [.large]
        case .diagnostics: return [.medium, .large]
        case .unavailable: return [.medium]
        case .websiteData: return [.medium, .large]
        }
    }
}
