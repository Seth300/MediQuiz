import XCTest

final class CatalogUITests: XCTestCase {
    func testFreshCatalogAndProgram() {
        let app = XCUIApplication()
        app.launch()
        app.buttons["Immatricolati dal 2025/26"].tap()
        let search = app.searchFields.firstMatch
        if !search.exists { app.swipeDown() }
        search.tap()
        search.typeText("Istologia")
        app.buttons.containing(.staticText, identifier: "Istologia ed embriologia umana").firstMatch.tap()
        XCTAssertTrue(app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS %@", "Gastrulazione")).firstMatch.exists)
    }
}
