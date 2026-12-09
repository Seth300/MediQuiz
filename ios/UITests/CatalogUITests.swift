import XCTest

final class CatalogUITests: XCTestCase {
    func testFreshCatalogAndProgram() {
        let app = XCUIApplication()
        app.launch()
        app.buttons["plan-2025"].tap()
        search("Istologia", in: app)
        app.buttons["course-istologia"].tap()
        let program = app.buttons["Programma"]
        if !program.isHittable { app.swipeUp() }
        program.tap()
        XCTAssertTrue(app.staticTexts["program-body"].label.contains("10) Gastrulazione"))
        if !app.buttons["exam-quiz"].isHittable { app.swipeDown() }
        app.buttons["exam-quiz"].tap()
        XCTAssertTrue(app.staticTexts["Nessun quesito pubblicato per questo esame."].exists)
        XCTAssertFalse(app.buttons["pilot-quiz"].exists)
        app.navigationBars.buttons.element(boundBy: 0).tap()
        app.navigationBars.buttons.element(boundBy: 0).tap()
        if app.buttons["Cancel"].exists { app.buttons["Cancel"].tap() }
        if app.buttons["Annulla"].exists { app.buttons["Annulla"].tap() }
        let change = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Cambia piano")).firstMatch
        if !change.exists { app.swipeDown() }
        change.tap()
        app.buttons["plan-2019"].tap()
        search("Anatomia umana 2", in: app)
        app.buttons["course-au2"].tap()
        if !app.buttons["exam-quiz"].isHittable { app.swipeDown() }
        app.buttons["exam-quiz"].tap()
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Argomenti")).firstMatch.tap()
        app.buttons["Tutti gli argomenti"].tap()
        app.navigationBars.buttons.element(boundBy: 0).tap()
        app.buttons["Avvia quiz"].tap()
        for _ in 0..<5 {
            let option = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'answer-'")).firstMatch
            XCTAssertTrue(option.waitForExistence(timeout: 5))
            option.tap()
            let confirm = app.buttons["Conferma risposta"]
            if !confirm.isHittable { app.swipeUp() }
            confirm.tap()
            let next = app.buttons["Continua"]
            if !next.isHittable { app.swipeUp() }
            next.tap()
        }
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format:"label BEGINSWITH 'Punteggio:'")).firstMatch.exists)
        app.buttons["Statistiche"].tap()
        XCTAssertTrue(app.staticTexts["Quiz completati registrati: 1"].exists)
    }

    private func search(_ text: String, in app: XCUIApplication) {
        let field = app.searchFields.firstMatch
        if !field.exists { app.swipeDown() }
        field.tap()
        if let value = field.value as? String, value != field.placeholderValue, !value.isEmpty {
            field.press(forDuration: 1.0)
            if app.menuItems["Select All"].exists { app.menuItems["Select All"].tap() }
        }
        field.typeText(text)
        if app.keyboards.buttons["Search"].exists { app.keyboards.buttons["Search"].tap() }
    }
}
