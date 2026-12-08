import SwiftUI
import CryptoKit
import QuickLook
import PDFKit
import MediCatalog

struct MaterialRow: View {
    let item: MediCatalog.Material
    @State private var local: URL?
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
            Text(item.version + " · " + (item.downloadable ? (local == nil ? "Scaricabile" : "Salvato sul dispositivo") : "Solo online")).font(.subheadline)
            if !item.downloadable, let url = URL(string: item.url) {
                Link("Apri online", destination: url)
            }
            if let local, item.downloadable {
                Text("Sul dispositivo · " + (UserDefaults.standard.string(forKey: local.lastPathComponent) ?? local.lastPathComponent))
                Button("Apri PDF offline") { preview = local }
                Button("Rimuovi") {
                    do { try FileManager.default.removeItem(at: local); self.local = nil }
                    catch { message = "Rimozione non riuscita" }
                }
            }
            if item.downloadable && local != file {
                Button(busy ? "Download in corso" : "Scarica PDF") {
                    Task { await download() }
                }.disabled(busy)
            }
            if !message.isEmpty { Text(message) }
        }
        .buttonStyle(.borderless)
        .onAppear {
            let manager = FileManager.default
            local = manager.fileExists(atPath: file.path) ? file : (try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil))?.first {
                $0.deletingPathExtension().lastPathComponent.split(separator: "-").dropLast().joined(separator: "-") == item.id && $0.pathExtension == "pdf"
            }
        }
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
            guard data.count == Int(item.size), hash == item.sha256, (PDFDocument(data: data)?.pageCount ?? 0) > 0 else { throw URLError(.cannotDecodeContentData) }
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            UserDefaults.standard.set(item.version,forKey:file.lastPathComponent)
            if let local, local != file { try? FileManager.default.removeItem(at: local) }
            local = file
        } catch { message = "Download non completato. Riprova." }
    }
}
