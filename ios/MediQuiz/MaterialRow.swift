import SwiftUI
import CryptoKit
import QuickLook
import MediCatalog

struct MaterialRow: View {
    let item: MediCatalog.Material
    @State private var saved = false
    @State private var busy = false
    @State private var message = ""
    @State private var preview: URL?

    private var folder: URL {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("Materials")
    }
    private var file: URL { folder.appendingPathComponent(item.filename) }

    var body: some View {
        VStack(alignment: .leading) {
            Text(item.title)
            Text(item.version).font(.caption)
            if !item.downloadable, let url = URL(string: item.url) {
                Link("Apri online", destination: url)
            } else if saved {
                Button("Apri PDF offline") { preview = file }
                Button("Rimuovi") {
                    do { try FileManager.default.removeItem(at: file); saved = false }
                    catch { message = "Rimozione non riuscita" }
                }
            } else {
                Button(busy ? "Download in corso" : "Scarica PDF") {
                    Task { await download() }
                }.disabled(busy)
            }
            if !message.isEmpty { Text(message) }
        }
        .buttonStyle(.borderless)
        .onAppear { saved = FileManager.default.fileExists(atPath: file.path) }
        .quickLookPreview($preview)
    }

    @MainActor private func download() async {
        guard !busy, let remote = URL(string: item.url) else { return }
        busy = true
        message = ""
        defer { busy = false }
        do {
            let (temporary, response) = try await URLSession.shared.download(from: remote)
            defer { try? FileManager.default.removeItem(at: temporary) }
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
            let data = try Data(contentsOf: temporary, options: .mappedIfSafe)
            let hash = SHA256.hash(data: data).map { String(format:"%02x",$0) }.joined()
            guard data.count == Int(item.size), hash == item.sha256 else { throw URLError(.cannotDecodeContentData) }
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            saved = true
        } catch { message = "Download non completato. Riprova." }
    }
}
