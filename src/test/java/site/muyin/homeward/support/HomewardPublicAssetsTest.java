package site.muyin.homeward.support;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class HomewardPublicAssetsTest {

    @Test
    void publicPageProvidesAccessibleNavigationAndLoadingState() throws Exception {
        try (var input = getClass().getResourceAsStream("/templates/homeward.html")) {
            assertThat(input).isNotNull();
            String template = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(template)
                .contains("href=\"#homeward-page-content\"")
                .contains("<h1")
                .contains("role=\"status\"")
                .contains("aria-live=\"polite\"")
                .contains("th:if=\"${homeward404}\"")
                .contains("404 · 页面未找到")
                .contains("window.__HOMEWARD_404__")
                .contains("homeward-common.js")
                .contains("homeward-clue.js");
        }
    }

    @Test
    void publicPageLoadsSettingsAndPagedCaseList() throws Exception {
        try (var input = getClass().getResourceAsStream(
            "/static/homeward/homeward-public.js")) {
            assertThat(input).isNotNull();
            String script = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(script)
                .contains("/widget?surface=page")
                .contains("/cases?${params}")
                .contains("popstate");
        }
    }

    @Test
    void publicTemplatesAndScriptsExposeV2InteractionHooks() throws Exception {
        try (var page = getClass().getResourceAsStream("/templates/homeward.html");
             var casePage = getClass().getResourceAsStream("/templates/homeward-case.html");
             var application = getClass().getResourceAsStream("/templates/homeward-application.html");
             var receipt = getClass().getResourceAsStream("/templates/homeward-receipt.html");
             var publicScript = getClass().getResourceAsStream(
                 "/static/homeward/homeward-public.js");
             var clueScript = getClass().getResourceAsStream(
                 "/static/homeward/homeward-clue.js");
             var detailScript = getClass().getResourceAsStream(
                 "/static/homeward/homeward-detail.js")) {
            assertThat(page).isNotNull();
            String pageHtml = new String(page.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(pageHtml).contains("data-homeward-stats");
            String caseHtml = new String(casePage.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(caseHtml).contains("data-case-person", "data-homeward-copy-text",
                "data-homeward-lightbox");
            String applicationHtml = new String(application.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(applicationHtml).contains("name=\"gender\"", "data-application-ai",
                "data-application-success");
            String receiptHtml = new String(receipt.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(receiptHtml).contains("data-receipt-steps", "data-receipt-invalid-note");
            String publicJs = new String(publicScript.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(publicJs).contains("data-homeward-gender", "gender",
                "publishedCases", "foundCases");
            String clueJs = new String(clueScript.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(clueJs).contains("submitterRole", "/assist/organize",
                "data-homeward-clue-ai", "data-homeward-char-count");
            String detailJs = new String(detailScript.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(detailJs).contains("data-homeward-copy-text", "data-homeward-lightbox",
                "ArrowLeft", "ArrowRight");
        }
    }

    @Test
    void clueSubmissionUsesAnAccessibleDismissibleDialog() throws Exception {
        try (var input = getClass().getResourceAsStream(
            "/static/homeward/homeward-clue.js")) {
            assertThat(input).isNotNull();
            String script = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(script)
                .contains("role=\"dialog\"")
                .contains("aria-modal=\"true\"")
                .contains("data-homeward-dialog-close")
                .contains("event.key === 'Escape'");
        }
    }
}
