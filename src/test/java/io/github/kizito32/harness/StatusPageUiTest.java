package io.github.kizito32.harness;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.assertions.LocatorAssertions;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Drives the status page in a real browser and checks what a user would see. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "harness.step-delay-ms=100")
class StatusPageUiTest {

    private static final double UI_TIMEOUT_MS = 20_000;

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    int port;

    @BeforeAll
    static void launchBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch();
    }

    @AfterAll
    static void closeBrowser() {
        browser.close();
        playwright.close();
    }

    @BeforeEach
    void resetServerState() throws Exception {
        post("/admin/reset");
    }

    @Test
    void submittedDocumentIsTrackedThroughEveryStep() {
        try (BrowserContext context = browser.newContext()) {
            Page page = context.newPage();
            page.navigate(baseUrl());

            fillForm(page, "UI Invoice 7", "Invoice 7 raised through the status page");
            page.getByTestId("submit-button").click();

            Locator row = rowFor(page, "UI Invoice 7");
            assertThat(row.getByTestId("doc-status"))
                    .hasText("ARCHIVED", new LocatorAssertions.HasTextOptions().setTimeout(UI_TIMEOUT_MS));
            assertThat(row.getByTestId("doc-history").locator("li")).hasText(new Pattern[] {
                    Pattern.compile("^RECEIVED"),
                    Pattern.compile("^VALIDATED"),
                    Pattern.compile("^CONVERTED"),
                    Pattern.compile("^ARCHIVED.*FIL-\\d{6}")
            });
        }
    }

    @Test
    void invalidSubmissionShowsTheValidationMessageAndAddsNothing() {
        try (BrowserContext context = browser.newContext()) {
            Page page = context.newPage();
            page.navigate(baseUrl());

            fillForm(page, "", "Some content that is long enough");
            page.getByTestId("submit-button").click();

            assertThat(page.getByTestId("form-message")).containsText("title must not be blank");
            assertThat(page.getByTestId("doc-row")).hasCount(0);
        }
    }

    @Test
    void injectedFailureIsVisibleOnThePage() throws Exception {
        post("/admin/faults/ARCHIVE");

        try (BrowserContext context = browser.newContext()) {
            Page page = context.newPage();
            page.navigate(baseUrl());

            fillForm(page, "UI Doomed Contract", "A contract that cannot be filed");
            page.getByTestId("submit-button").click();

            Locator row = rowFor(page, "UI Doomed Contract");
            assertThat(row.getByTestId("doc-status"))
                    .hasText("FAILED", new LocatorAssertions.HasTextOptions().setTimeout(UI_TIMEOUT_MS));
            assertThat(row.getByTestId("doc-history").locator("li").last())
                    .containsText("Fault injected at step ARCHIVE");
        }
    }

    private static Locator rowFor(Page page, String title) {
        return page.getByTestId("doc-row").filter(new Locator.FilterOptions().setHasText(title));
    }

    private static void fillForm(Page page, String title, String content) {
        page.getByTestId("title-input").fill(title);
        page.getByTestId("type-select").selectOption("INVOICE");
        page.getByTestId("content-input").fill(content);
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private void post(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<Void> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() >= 300) {
            throw new IllegalStateException("POST " + path + " returned " + response.statusCode());
        }
    }
}
