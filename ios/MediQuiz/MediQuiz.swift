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
                CatalogScreen(catalog: catalog).tint(Color(uiColor: UIColor { traits in
                    traits.userInterfaceStyle == .dark ? .systemMint : UIColor(red: 0, green: 0.35, blue: 0.29, alpha: 1)
                }))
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
                        Button(feed.busy ? "Aggiornamento in corso…" : "Aggiorna programmi e appelli") { Task { await feed.synchronize() } }.disabled(feed.busy)
                        if !feed.status.isEmpty { Text(feed.status) }
                        if let last = feed.lastSync { Text("Ultimo aggiornamento · " + last.formatted()).font(.footnote) }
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
                    if groups.isEmpty && activities.isEmpty {
                        Text("Nessun esame corrisponde alla ricerca.")
                        Button("Azzera filtri") { query = ""; year = 0 }
                    }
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

    private var nextDates: [ExamDate] {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "Europe/Rome")
        formatter.dateFormat = "yyyy-MM-dd"
        let today = formatter.string(from: Date())
        let upcoming = dates.filter { $0.date >= today }
        guard let first = upcoming.first else { return [] }
        return upcoming.filter { $0.sittingID == first.sittingID }
    }

    var body: some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Anno \(course.year) · \(course.schedule)").font(.subheadline)
                    Text(course.title).font(.system(.title, design: .serif)).accessibilityAddTraits(.isHeader)
                    Text(plan.title).font(.footnote)
                }
                .padding(.vertical, 8)
                .listRowBackground(Color.accentColor.opacity(0.12))
                if let url = URL(string: plan.source) {
                    Link("Piano ufficiale UniNA (online)", destination: url)
                }
            }
            Section("Prossimo appello") {
                let next = nextDates
                if next.isEmpty { Text("Nessuna data futura pubblicata.") }
                ForEach(next, id: \.proof) { date in Text(date.displayText) }
                if let source = next.first?.source, let url = URL(string: source) { Link("Fonte del prossimo appello (online)", destination: url) }
            }
            Section {
                NavigationLink {
                    CourseQuizArea(feed: feed, plan: plan, course: course)
                } label: {
                    Label("Quiz dell’esame", systemImage: "book.fill").font(.headline)
                }
                .accessibilityIdentifier("exam-quiz")
            }
            DisclosureGroup("Programma") {
                ForEach(course.terms, id: \.semester) { term in
                    VStack(alignment: .leading, spacing: 8) {
                        if !term.module.isEmpty { Text("Modulo \(term.module)").font(.headline) }
                        let published = feed.local.program(plan: plan.id, course: course.id, term: term)
                        Text(published.text ?? "Programma offline non disponibile").accessibilityIdentifier("program-body")
                        if let sheet = published.source, let url = URL(string: sheet) {
                            Link("Fonte del programma (online)", destination: url)
                        }
                    }
                }
            }
            DisclosureGroup("Tutti gli appelli") {
                if dates.isEmpty { Text("Nessun contenuto pubblicato") }
                if let source = dates.first?.source, let url = URL(string: source) { Link("Fonte UniNA (online)", destination: url) }
                ForEach(dates, id: \.proof) { date in
                    Text(date.displayText)
                    if date.kind == "scritto" {
                        NavigationLink(feed.local.openWindow(proof: date.proof) == nil ? "Bozza dello scritto · raccolta chiusa" : "Invia un ricordo dello scritto") { ContributionForm(plan: plan.id, course: course, kind: "scritto", proof: date.proof, deadline: feed.local.openWindow(proof: date.proof)) }
                    }
                    if date.kind == "orale" {
                        NavigationLink("Esperienza su questa prova") { ContributionForm(plan: plan.id, course: course, kind: "orale", proof: date.proof) }
                    }
                }
            }
            DisclosureGroup("Materiali") {
                if materials.isEmpty { Text("Nessun contenuto pubblicato") }
                ForEach(materials, id: \.id) { MaterialRow(item: $0) }
            }
            DisclosureGroup("Esperienze approvate") {
                let stories = feed.local.experiences(plan: plan.id, course: course.id)
                if stories.isEmpty { Text("Nessun contenuto pubblicato") }
                ForEach(stories, id: \.id) { story in
                    Text(story.kind + (story.partial ? " · incompleta" : "") + "\n" + story.body)
                }
                NavigationLink("Scrivi un’esperienza orale") { ContributionForm(plan: plan.id, course: course, kind: "orale", proof: "") }
            }
        }
        .navigationTitle("Scheda esame")
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct CourseQuizArea: View {
    @ObservedObject var feed: ProgramFeed
    let plan: StudyPlan
    let course: Course
    @State private var training: ExamTraining?
    @State private var selected = Set<String>()
    @State private var onlyErrors = false
    @State private var count = 5
    @State private var questions: [PracticeItem] = []
    @State private var index = 0
    @State private var score = 0
    @State private var answered = false
    @State private var picked: String?
    private var settingsKey: String { "quiz-\(plan.id)-\(course.id)" }

    var body: some View {
        Group {
            if let training {
                if index < questions.count {
                    questionView(training, questions[index]).id(index)
                } else {
                    menu(training)
                }
            } else { ProgressView() }
        }
        .navigationTitle("Quiz dell’esame")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            guard training == nil else { return }
            let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].path
            training = ExamTraining(seed: Bundle.main.path(forResource: "catalog-v1", ofType: "sqlite")!,
                                    folder: folder, plan: plan.id, course: course)
            selected = Set(UserDefaults.standard.stringArray(forKey: settingsKey + "-topics") ?? [])
            count = UserDefaults.standard.object(forKey: settingsKey + "-count") as? Int ?? 5
        }
    }

    private func menu(_ training: ExamTraining) -> some View {
        let bank = training.bank(published: feed.local.quizBank(plan: plan.id, course: course.id), installed: nil)
        let available = onlyErrors ? training.reviewBank(bank: bank, errors: training.errors(installed: nil)) : bank
        let topics = Set(available.map { training.topic(item: $0) }).sorted()
        let filter = selected.intersection(topics)
        return List {
            Section {
                Text(course.title).font(.title2.bold())
                if !questions.isEmpty { Text("Punteggio: \(score) su \(questions.count)") }
            }
            Section {
                if bank.isEmpty { Text("Nessun quesito pubblicato per questo esame.") }
                else {
                    Toggle("Solo domande sbagliate", isOn: $onlyErrors)
                    if available.isEmpty { Text("Nessuna domanda sbagliata disponibile per il quiz.") }
                    NavigationLink {
                        List {
                            Button("Tutti gli argomenti") { saveTopics([]) }
                            ForEach(topics, id: \.self) { topic in
                                Button {
                                    var next = selected.intersection(topics)
                                    if next.contains(topic) { next.remove(topic) } else { next.insert(topic) }
                                    saveTopics(next)
                                } label: {
                                    HStack {
                                        Text(topic)
                                        Spacer()
                                        if selected.contains(topic) { Image(systemName: "checkmark") }
                                    }
                                }.accessibilityValue(selected.contains(topic) ? "Selezionato" : "")
                            }
                        }.navigationTitle("Argomenti")
                    } label: {
                        LabeledContent("Argomenti", value: filter.isEmpty ? "Tutti" : filter.sorted().joined(separator: ", "))
                    }
                    Picker("Domande per quiz", selection: $count) {
                        ForEach([5,10,15,20,30], id: \.self) { Text(String($0)).tag($0) }
                    }.onChange(of: count) { UserDefaults.standard.set($0, forKey: settingsKey + "-count") }
                }
                Button("Avvia quiz") {
                    let drawn = training.draw(bank: available, selected: Array(filter), count: Int32(count))
                    index = 0; score = 0; answered = false; picked = nil; questions = drawn
                }.disabled(available.isEmpty)
            }
            Section {
                NavigationLink("Statistiche") { TrainingStats(stats: training.stats(installed: nil)) }
                NavigationLink("Ripassa gli errori") { TrainingErrors(errors: training.errors(installed: nil)) }
            }
        }
    }

    private func saveTopics(_ topics: Set<String>) {
        selected = topics
        UserDefaults.standard.set(topics.sorted(), forKey: settingsKey + "-topics")
    }

    private func questionView(_ training: ExamTraining, _ q: PracticeItem) -> some View {
        List {
            Section {
                ProgressView(value: Double(index + 1), total: Double(questions.count))
                Text("Domanda \(index + 1) di \(questions.count)")
                Text(training.source(item: q)).font(.caption)
                Text(q.prompt).font(.title3.weight(.semibold))
            }
            ForEach(q.options, id: \.id) { option in
                Button {
                    picked = option.id
                } label: {
                    HStack {
                        Image(systemName: picked == option.id ? "checkmark.circle.fill" : "circle")
                        Text(option.label)
                    }.frame(minHeight: 44)
                }
                .accessibilityAddTraits(picked == option.id ? .isSelected : [])
                .disabled(answered).accessibilityIdentifier("answer-" + option.id)
            }
            if !answered {
                Button("Conferma risposta") {
                    guard !answered, let picked else { return }
                    if training.answer(item: q, selected: picked, last: index + 1 == questions.count) { score += 1 }
                    answered = true
                }.disabled(picked == nil)
            } else {
                Text(picked == q.correct ? "Risposta corretta" : "Risposta errata")
                Text("Soluzione registrata: " + (q.options.first { $0.id == q.correct }?.label ?? ""))
                Button("Continua") { index += 1; answered = false; picked = nil }
            }
            Button("Torna ai quiz") { questions = []; index = 0; answered = false }
        }
    }
}

private struct TrainingStats: View {
    let stats: ExamStats
    var body: some View {
        List {
            Text("Quiz completati registrati: \(stats.completed)")
            Text("Risposte corrette: \(stats.correct) su \(stats.answered)")
            ForEach(stats.topics, id: \.topic) { row in Text("\(row.topic) · \(row.correct) su \(row.answered)") }
        }.navigationTitle("Statistiche")
    }
}

private struct TrainingErrors: View {
    let errors: [StudyError]
    var body: some View {
        List {
            if errors.isEmpty { Text("Nessun errore registrato") }
            ForEach(errors.indices, id: \.self) { i in
                DisclosureGroup {
                    Text("Risposta data: " + errors[i].given)
                    Text("Soluzione registrata: " + errors[i].solution)
                } label: { Text(errors[i].prompt) }
            }
        }.navigationTitle("Ripassa gli errori")
    }
}
