import SwiftUI
import WebKit
import MediCatalog

struct ContributionForm: UIViewRepresentable {
    let plan: String
    let course: Course
    let kind: String
    let proof: String
    var deadline: String? = nil

    func makeUIView(context: Context) -> WKWebView {
        let view = WKWebView()
        guard let file = Bundle.main.url(forResource: "contribute", withExtension: "html") else { return view }
        var params = URLComponents()
        let values = [
            "plan":plan,"course":course.id,"title":course.title,"kind":kind,"proof":proof,
            "deadline":deadline ?? "",
            "api":Bundle.main.object(forInfoDictionaryKey:"CatalogAPI") as? String ?? "",
            "key":Bundle.main.object(forInfoDictionaryKey:"CatalogKey") as? String ?? ""
        ]
        params.queryItems = values.map { URLQueryItem(name:$0.key,value:$0.value) }
        var page = URLComponents(url:file,resolvingAgainstBaseURL:false)!
        page.percentEncodedFragment = params.percentEncodedQuery
        view.loadFileURL(page.url!, allowingReadAccessTo:file.deletingLastPathComponent())
        return view
    }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
