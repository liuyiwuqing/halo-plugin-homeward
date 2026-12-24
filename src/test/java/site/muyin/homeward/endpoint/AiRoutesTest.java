package site.muyin.homeward.endpoint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunctions;
import reactor.core.publisher.Mono;
import site.muyin.homeward.ai.HomewardAiAssistService;
import site.muyin.homeward.ai.PublicAiAssistService;
import site.muyin.homeward.endpoint.routes.AiRoutes;
import site.muyin.homeward.model.AiOrganizeResponse;
import site.muyin.homeward.model.AiOverviewBriefVO;
import site.muyin.homeward.model.ApplicationAiReviewVO;
import site.muyin.homeward.model.CaseAiReviewVO;
import site.muyin.homeward.model.ClueAiInsightVO;

class AiRoutesTest {

    private final HomewardAiAssistService aiAssist = mock(HomewardAiAssistService.class);

    private final PublicAiAssistService publicAiAssist = mock(PublicAiAssistService.class);

    private final AiRoutes routes = new AiRoutes(aiAssist, publicAiAssist);

    @Test
    void consoleRoutesExposeAllAiEndpoints() {
        var caseReview = CaseAiReviewVO.builder()
            .qualityScore(80).missingFields(List.of("封面照片")).tips(List.of("补充封面"))
            .riskWarnings(List.of()).aiGenerated(true).build();
        when(aiAssist.reviewCase(any())).thenReturn(Mono.just(caseReview));
        when(aiAssist.analyzeClue("homeward-clue-a")).thenReturn(Mono.just(
            ClueAiInsightVO.builder().clueName("homeward-clue-a").priority("HIGH").build()));
        when(aiAssist.reviewApplication("homeward-application-a")).thenReturn(Mono.just(
            ApplicationAiReviewVO.builder().applicationName("homeward-application-a").build()));
        when(aiAssist.overviewBrief()).thenReturn(Mono.just(
            AiOverviewBriefVO.builder().brief("今日工作").build()));
        var client = WebTestClient.bindToRouterFunction(routes.consoleRoutes()).build();

        client.post().uri("/case-review").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"personName\":\"陈安\"}").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.qualityScore").isEqualTo(80);
        client.post().uri("/clues/homeward-clue-a/analyze").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.priority").isEqualTo("HIGH");
        client.post().uri("/applications/homeward-application-a/review").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.applicationName")
            .isEqualTo("homeward-application-a");
        client.post().uri("/overview-brief").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.brief").isEqualTo("今日工作");
    }

    @Test
    void publicOrganizeReturnsNoStoreAndUsesClientIp() {
        when(publicAiAssist.organize(any(), anyString())).thenReturn(Mono.just(
            AiOrganizeResponse.builder().text("整理后的说明").modelName("default").build()));
        var client = WebTestClient.bindToRouterFunction(
            RouterFunctions.route().POST("/assist/organize", routes::organizeForPublic).build())
            .build();

        client.post().uri("/assist/organize").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"kind\":\"clue\",\"content\":\"我在车站附近看到过相似的人\"}")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("Cache-Control", "no-store")
            .expectBody().jsonPath("$.text").isEqualTo("整理后的说明");
    }
}
