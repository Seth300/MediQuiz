import Foundation
import SwiftUI
import MediCatalog

@MainActor
final class ProgramFeed: ObservableObject {
    let local: Updates
    @Published var revision: Int64
    @Published var status = ""
    @Published var lastSync = UserDefaults.standard.object(forKey: "lastCatalogSync") as? Date
    @Published var busy = false
    private let root = Bundle.main.object(forInfoDictionaryKey: "CatalogAPI") as? String ?? ""
    private let key = Bundle.main.object(forInfoDictionaryKey: "CatalogKey") as? String ?? ""
    var configured: Bool { root.hasPrefix("https://") && !key.isEmpty }

    init(catalog: Catalog) {
        let directory = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        // The Documents directory is created by iOS on first installation.
        let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let folder = (try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)) == nil ? documents : directory
        let store = Updates(path: folder.appendingPathComponent("published-programs.sqlite").path, catalog: catalog)
        local = store
        revision = store.revision()
    }

    func synchronize() async {
        guard configured, !busy, let base = URL(string: root) else { return }
        busy = true
        defer { busy = false }
        do {
            var request = URLRequest(url: base.appendingPathComponent("rest/v1/rpc/catalog_changes"))
            request.httpMethod = "POST"
            request.timeoutInterval = 20
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.setValue(key, forHTTPHeaderField: "apikey")
            request.httpBody = try JSONSerialization.data(withJSONObject: ["since_revision": local.revision()])
            let (data, response) = try await URLSession.shared.data(for: request)
            guard (response as? HTTPURLResponse)?.statusCode == 200,
                  let json = String(data: data, encoding: .utf8) else { throw URLError(.badServerResponse) }
            try local.apply(response: json)
            lastSync = Date()
            UserDefaults.standard.set(lastSync, forKey: "lastCatalogSync")
            revision = local.revision()
            status = "Programmi aggiornati · revisione \(revision)"
        } catch { status = "Aggiornamento non riuscito. Ultima copia disponibile offline." }
    }
}
