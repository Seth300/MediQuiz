import SwiftUI
import MediCatalog

@main
struct MediQuizApp: App {
    private let catalog: Catalog? = {
        guard let file = Bundle.main.path(forResource: "catalog-v1", ofType: "sqlite") else { return nil }
        return Catalog(path: file)
    }()

    var body: some Scene {
        WindowGroup {
            if let catalog {
                CatalogScreen(catalog: catalog)
            } else {
                Text("Il catalogo manca dal pacchetto installato.")
            }
        }
    }
}

struct CatalogScreen: View {
    let catalog: Catalog
    @Environment(\.scenePhase) private var phase
    @StateObject private var feed: ProgramFeed
    init(catalog: Catalog) {
        self.catalog = catalog
        _feed = StateObject(wrappedValue: ProgramFeed(catalog: catalog))
    }
    @AppStorage("catalogPlan") private var planID = ""
    @State private var year = 0
    @State private var query = ""

    var body: some View {
        NavigationStack {
            if let plan = catalog.plans.first(where: { $0.id == planID }) {
                let courses = catalog.search(plan: plan.id, year: Int32(year), query: query)
                List {
                    Section {
                        Button("\(plan.title) · Cambia piano") {
                            year = 0
                            query = ""
                            planID = ""
                        }
                        Picker("Anno", selection: $year) {
                            Text("Tutti gli anni").tag(0)
                            ForEach(1...6, id: \.self) { Text("Anno \($0)").tag($0) }
                        }
                    }
                    if feed.configured {
                        Button("Aggiorna programmi e appelli") { Task { await feed.synchronize() } }.disabled(feed.busy)
                        if !feed.status.isEmpty { Text(feed.status) }
                    }
                    ForEach(courses, id: \.id) { course in
                        NavigationLink {
                            CourseScreen(feed: feed, plan: plan, course: course, materials: catalog.materials(plan: plan.id, course: course.id))
                        } label: {
                            VStack(alignment: .leading) {
                                Text(course.title)
                                Text("Anno \(course.year)").font(.caption)
                            }
                        }
                    }
                    let activities = catalog.otherActivities(plan: plan.id, year: Int32(year), query: query)
                    if !activities.isEmpty {
                        Section("Altre attività del piano") {
                            ForEach(activities.indices, id: \.self) { Text(activities[$0].displayText) }
                        }
                    }
                    if courses.isEmpty { Text("Nessun esame corrisponde alla ricerca.") }
                }
                .searchable(text: $query, prompt: "Cerca un esame")
                .navigationTitle("Catalogo degli esami")
            } else {
                List(catalog.plans, id: \.id) { plan in
                    Button(plan.title) { planID = plan.id }
                }
                .navigationTitle("Scegli il piano di studi")
            }
        }
        .task { await feed.synchronize() }
        .onChange(of: phase) { state in
            if state == .active { Task { await feed.synchronize() } }
        }
    }
}

struct CourseScreen: View {
    @ObservedObject var feed: ProgramFeed
    let plan: StudyPlan
    let course: Course
    let materials: [MediCatalog.Material]
    var dates: [ExamDate] { feed.local.examDates(plan: plan.id, course: course.id) }

    var body: some View {
        List {
            Section {
                Text(plan.title)
                Text("Anno \(course.year) · \(course.schedule)")
                if let url = URL(string: plan.source) {
                    Link("Piano ufficiale UniNA (online)", destination: url)
                }
            }
            ForEach(course.terms, id: \.semester) { term in
                Section(term.module.isEmpty ? "Programma" : "Modulo \(term.module)") {
                    let published = feed.local.program(plan: plan.id, course: course.id, term: term)
                    Text(published.text ?? "Programma offline non disponibile")
                    if let sheet = published.source, let url = URL(string: sheet) {
                        Link("Fonte del programma (online)", destination: url)
                    }
                }
            }
            if course.id == "au2" {
                NavigationLink("Quiz offline · banca di test") { PracticeScreen() }
            } else { Text("Quiz · Nessun quesito pubblicato") }
            Section("Appelli") {
                if dates.isEmpty { Text("Nessun contenuto pubblicato") }
                if let source = dates.first?.source, let url = URL(string: source) { Link("Fonte UniNA (online)", destination: url) }
                ForEach(dates.indices, id: \.self) { Text(dates[$0].displayText) }
            }
            Section("Materiali") {
                if materials.isEmpty { Text("Nessun contenuto pubblicato") }
                ForEach(materials, id: \.id) { MaterialRow(item: $0) }
            }
            Section("Esperienze approvate") { Text("Nessun contenuto pubblicato") }
        }
        .navigationTitle(course.title)
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct PracticeScreen: View {
    private static let practice = Practice(
        seed: Bundle.main.path(forResource: "catalog-v1", ofType: "sqlite")!,
        history: FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("pilot-history.sqlite").path)
    @State private var subject = ""
    @State private var questions: [PracticeItem] = []
    @State private var index = 0
    @State private var score = 0
    @State private var answered = false
    @State private var review = false

    var body: some View {
        List {
            Text("Quesiti storici della repository. Soluzioni prive di revisione scientifica.")
            if index < questions.count {
                let question = questions[index]
                Text("Domanda \(index + 1) di \(questions.count)")
                Text(question.prompt)
                ForEach(question.options, id: \.id) { option in
                    Button(option.label) {
                        guard !answered else { return }
                        if Self.practice.answer(item: question, selected: option.id) { score += 1 }
                        answered = true
                    }.disabled(answered)
                }
                if answered {
                    Text("Soluzione registrata: " + (question.options.first { $0.id == question.correct }?.label ?? ""))
                    Button("Continua") { index += 1; answered = false }
                }
            } else {
                if !questions.isEmpty { Text("Punteggio: \(score) su \(questions.count)") }
                Text(Self.practice.summary())
                Picker("Argomento", selection: $subject) {
                    Text("Tutti gli argomenti").tag("")
                    ForEach(Self.practice.subjects, id: \.self) { Text($0).tag($0) }
                }
                Button("Avvia quiz") {
                    questions = Self.practice.draw(subject: subject)
                    index = 0
                    score = 0
                    answered = false
                }
                Button("Ripassa gli errori") { review.toggle() }
                if review {
                    let errors = Self.practice.mistakes()
                    if errors.isEmpty { Text("Nessun errore registrato") }
                    ForEach(errors.indices, id: \.self) { Text(errors[$0]) }
                }
            }
        }.navigationTitle("Banca di test")
    }
}
