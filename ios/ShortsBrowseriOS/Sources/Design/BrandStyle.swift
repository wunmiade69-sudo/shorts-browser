import SwiftUI

/// Shared Shorts Browser iOS colors. Kept intentionally close to the Android dark/gold identity.
enum BrandStyle {
    static let background = Color(red: 0.055, green: 0.067, blue: 0.086)
    static let surface = Color(red: 0.105, green: 0.125, blue: 0.153)
    static let raised = Color(red: 0.145, green: 0.165, blue: 0.196)
    static let gold = Color(red: 0.88, green: 0.72, blue: 0.40)
    static let muted = Color(red: 0.67, green: 0.71, blue: 0.76)
    static let green = Color(red: 0.48, green: 0.78, blue: 0.63)
}

struct BrandCard<Content: View>: View {
    let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        content
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BrandStyle.surface, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(Color.white.opacity(0.07), lineWidth: 1)
            }
    }
}
