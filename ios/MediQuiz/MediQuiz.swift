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
                let groups = catalog.sections(plan: plan.id, year: Int32(year), query: query)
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
                    ForEach(groups, id: \.title) { group in
                        Section(group.title) {
                            ForEach(group.courses, id: \.id) { course in
                                NavigationLink {
                                    CourseScreen(feed: feed, plan: plan, course: course, materials: feed.local.materials(plan: plan.id, course: course.id))
                                } label: {
                                    Text(course.title).font(.body.weight(.medium)).padding(.vertical, 4)
                                }
                                .accessibilityIdentifier("course-" + course.id)
                            }
                        }
                    }
                    let activities = catalog.otherActivities(plan: plan.id, year: Int32(year), query: query)
                    if !activities.isEmpty {
                        Section("Altre attività del piano") {
                            ForEach(activities.indices, id: \.self) { Text(activities[$0].displayText) }
                        }
                    }
                    if groups.isEmpty { Text("Nessun esame corrisponde alla ricerca.") }
                }
                .searchable(text: $query, prompt: "Cerca un esame")
                .navigationTitle("Catalogo degli esami")
            } else {
                List(catalog.plans, id: \.id) { plan in
                    Button(plan.title) { planID = plan.id }.accessibilityIdentifier("plan-" + plan.id)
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
            Section {
                NavigationLink {
                    CourseQuizArea(feed: feed, plan: plan, course: course)
                } label: {
                    Label("Quiz dell’esame", systemImage: "book.fill").font(.headline)
                }
                .accessibilityIdentifier("exam-quiz")
            }
            ForEach(course.terms, id: \.semester) { term in
                Section(term.module.isEmpty ? "Programma" : "Modulo \(term.module)") {
                    let published = feed.local.program(plan: plan.id, course: course.id, term: term)
                    Text(published.text ?? "Programma offline non disponibile").accessibilityIdentifier("program-body")
                    if let sheet = published.source, let url = URL(string: sheet) {
                        Link("Fonte del programma (online)", destination: url)
                    }
                }
            }
            Section("Appelli") {
                if dates.isEmpty { Text("Nessun contenuto pubblicato") }
                if let source = dates.first?.source, let url = URL(string: source) { Link("Fonte UniNA (online)", destination: url) }
                ForEach(dates, id: \.proof) { date in
                    Text(date.displayText)
                    if date.kind == "scritto" {
                        NavigationLink(feed.local.openWindow(proof: date.proof) == nil ? "Bozza dello scritto · raccolta chiusa" : "Invia un ricordo dello scritto") { ContributionForm(plan: plan.id, course: course, kind: "scritto", proof: date.proof) }
                    }
                    if date.kind == "orale" {
                        NavigationLink("Esperienza su questa prova") { ContributionForm(plan: plan.id, course: course, kind: "orale", proof: date.proof) }
                    }
                }
            }
            Section("Materiali") {
                if materials.isEmpty { Text("Nessun contenuto pubblicato") }
                ForEach(materials, id: \.id) { MaterialRow(item: $0) }
            }
            Section("Esperienze approvate") {
                let stories = feed.local.experiences(plan: plan.id, course: course.id)
                if stories.isEmpty { Text("Nessun contenuto pubblicato") }
                ForEach(stories, id: \.id) { story in
                    Text(story.kind + (story.partial ? " · incompleta" : "") + "\n" + story.body)
                }
                NavigationLink("Scrivi un’esperienza orale") { ContributionForm(plan: plan.id, course: course, kind: "orale", proof: "") }
            }
        }
        .navigationTitle(course.title)
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct CourseQuizArea: View {
    @ObservedObject var feed: ProgramFeed
    let plan: StudyPlan
    let course: Course

    var body: some View {
        let bank = feed.local.quizBank(plan: plan.id, course: course.id)
        List {
            Section {
                Text(course.title).font(.title2.bold())
                Text("Anno \(course.year) · \(course.schedule)").foregroundStyle(.secondary)
            }
            Section("Banca pubblicata") {
                Text(bank.isEmpty ? "Nessun quesito pubblicato per questo esame." : "Quesiti disponibili: \(bank.count)")
                NavigationLink(bank.isEmpty ? "Consulta lo storico" : "Esercitati") {
                    PracticeScreen(plan: plan, course: course, bank: bank)
                }
            }
            if course.fixtureCount > 0 {
                Section {
                    NavigationLink("Quiz offline · banca di test") { PracticeScreen(plan: plan, course: course, bank: nil) }
                        .accessibilityIdentifier("pilot-quiz")
                }
            }
        }
        .navigationTitle("Quiz dell’esame")
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct PracticeScreen: View {
    private let bank: [PracticeItem]?
    private let practice: Practice
    init(plan: StudyPlan, course: Course, bank: [PracticeItem]?) {
        let history = course.historyFile(plan: plan.id, fixture: bank == nil)
        self.bank = bank
        practice = Practice(
        seed: Bundle.main.path(forResource: "catalog-v1", ofType: "sqlite")!,
        history: FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent(history).path, fixtureCourse: bank == nil ? course.id : nil)
    }
    @State private var subject = ""
    @State private var questions: [PracticeItem] = []
    @State private var index = 0
    @State private var score = 0
    @State private var answered = false
    @State private var review = false

    var body: some View {
        List {
            if bank == nil { Text("Quesiti storici della repository. Soluzioni prive di revisione scientifica.") }
            if index < questions.count {
                let question = questions[index]
                Text("Domanda \(index + 1) di \(questions.count)")
                Text(question.prompt)
                ForEach(question.options, id: \.id) { option in
                    Button(option.label) {
                        guard !answered else { return }
                        if practice.answer(item: question, selected: option.id) { score += 1 }
                        answered = true
                    }.disabled(answered).accessibilityIdentifier("answer-" + option.id)
                }
                if answered {
                    Text("Soluzione registrata: " + (question.options.first { $0.id == question.correct }?.label ?? ""))
                    Button("Continua") { index += 1; answered = false }
                }
            } else {
                if !questions.isEmpty { Text("Punteggio: \(score) su \(questions.count)") }
                Text(practice.summary())
                if bank == nil { Picker("Argomento", selection: $subject) {
                    Text("Tutti gli argomenti").tag("")
                    ForEach(practice.subjects, id: \.self) { Text($0).tag($0) }
                }
                }
                if bank?.isEmpty != true {
                    Button("Avvia quiz") {
                        questions = bank.map { practice.drawPublished(bank: $0) } ?? practice.draw(subject: subject)
                        index = 0
                        score = 0
                        answered = false
                    }
                }
                Button("Ripassa gli errori") { review.toggle() }
                if review {
                    let errors = practice.mistakes()
                    if errors.isEmpty { Text("Nessun errore registrato") }
                    ForEach(errors.indices, id: \.self) { Text(errors[$0]) }
                }
            }
        }.navigationTitle(bank == nil ? "Banca di test" : "Quiz pubblicati")
    }
}
