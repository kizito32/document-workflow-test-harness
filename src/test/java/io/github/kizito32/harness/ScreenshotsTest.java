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
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Captures the screenshots used in the README. Not part of the normal build: run it with
 * -Dtest=ScreenshotsTest -Dharness.screenshots.dir=docs/screenshots after a full "mvn verify"
 * (the Karate report is read from target/karate-reports).
 */
@EnabledIfSystemProperty(named = "harness.screenshots.dir", matches = ".+")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "harness.step-delay-ms=100")
class ScreenshotsTest {

    private static final double TIMEOUT_MS = 20_000;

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

    @Test
    void captureScreenshots() throws Exception {
        Path dir = Path.of(System.getProperty("harness.screenshots.dir"));
        Files.createDirectories(dir);
        send("POST", "/admin/reset");

        Browser.NewContextOptions options = new Browser.NewContextOptions()
                .setViewportSize(1100, 760)
                .setDeviceScaleFactor(1.5);

        try (BrowserContext context = browser.newContext(options)) {
            Page page = context.newPage();
            page.navigate("http://localhost:" + port);
            assertThat(page.getByTestId("submit-button")).isVisible();
            shot(page, dir.resolve("01-status-page.png"), false);

            submit(page, "Invoice 2026-001", "INVOICE", "Invoice 2026-001: 3 x consulting day, total R 15 000.00");
            waitForStatus(page, "Invoice 2026-001", "ARCHIVED");
            submit(page, "Service agreement", "CONTRACT", "Service agreement, 12 months, renewable");
            waitForStatus(page, "Service agreement", "ARCHIVED");
            submit(page, "Coffee receipt", "RECEIPT", "tiny");
            waitForStatus(page, "Coffee receipt", "REJECTED");

            send("POST", "/admin/faults/ARCHIVE");
            submit(page, "Contract that cannot be filed", "CONTRACT", "Archive is down while this is submitted");
            waitForStatus(page, "Contract that cannot be filed", "FAILED");
            send("DELETE", "/admin/faults");

            shot(page, dir.resolve("02-pipeline-overview.png"), true);

            page.getByTestId("title-input").fill("");
            page.getByTestId("content-input").fill("Some content that is long enough");
            page.getByTestId("submit-button").click();
            assertThat(page.getByTestId("form-message")).containsText("title must not be blank");
            shot(page, dir.resolve("03-validation-error.png"), false);

            Path report = Path.of("target", "karate-reports", "karate-summary.html").toAbsolutePath();
            if (Files.exists(report)) {
                page.navigate(report.toUri().toString());
                page.waitForLoadState();
                shot(page, dir.resolve("04-karate-report.png"), false);
            }
        }
    }

    private static void shot(Page page, Path path, boolean fullPage) {
        page.screenshot(new Page.ScreenshotOptions().setPath(path).setFullPage(fullPage));
    }

    private static void submit(Page page, String title, String type, String content) {
        page.getByTestId("title-input").fill(title);
        page.getByTestId("type-select").selectOption(type);
        page.getByTestId("content-input").fill(content);
        page.getByTestId("submit-button").click();
    }

    private static void waitForStatus(Page page, String title, String status) {
        Locator row = page.getByTestId("doc-row").filter(new Locator.FilterOptions().setHasText(title));
        assertThat(row.getByTestId("doc-status"))
                .hasText(status, new LocatorAssertions.HasTextOptions().setTimeout(TIMEOUT_MS));
    }

    private void send(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        HttpClient.newHttpClient().send(request, java.net.http.HttpResponse.BodyHandlers.discarding());
    }
}
