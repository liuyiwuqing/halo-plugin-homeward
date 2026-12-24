package site.muyin.homeward.endpoint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import site.muyin.homeward.endpoint.routes.ClueReportRoutes;
import site.muyin.homeward.endpoint.routes.MissingPersonCaseRoutes;

class HomewardPublicEndpointTest {

    @Test
    void listUsesCollectionRootWithoutReservingAnExistingCaseSlug() {
        var caseRoutes = mock(MissingPersonCaseRoutes.class);
        when(caseRoutes.listForPublic(any()))
            .thenReturn(ServerResponse.ok().bodyValue(Map.of("route", "collection")));
        when(caseRoutes.detailForPublic(any())).thenAnswer(invocation -> {
            ServerRequest request = invocation.getArgument(0);
            return ServerResponse.ok().bodyValue(Map.of("slug", request.pathVariable("slug")));
        });
        var endpoint = new HomewardPublicEndpoint(caseRoutes, mock(ClueReportRoutes.class),
            mock(site.muyin.homeward.endpoint.routes.CaseApplicationRoutes.class),
            mock(site.muyin.homeward.endpoint.routes.ClueReceiptRoutes.class),
            mock(site.muyin.homeward.endpoint.routes.AiRoutes.class));
        var client = WebTestClient.bindToRouterFunction(endpoint.endpoint()).build();

        client.get().uri("/cases?keyword=person&page=2&size=10").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.route").isEqualTo("collection");
        client.get().uri("/cases/list").exchange()
            .expectStatus().isOk().expectBody().jsonPath("$.slug").isEqualTo("list");
    }

    @Test
    void assistOrganizeRouteDelegatesAndIsNotCached() {
        var caseRoutes = mock(MissingPersonCaseRoutes.class);
        var aiRoutes = mock(site.muyin.homeward.endpoint.routes.AiRoutes.class);
        when(aiRoutes.organizeForPublic(any())).thenReturn(ServerResponse.ok()
            .header("Cache-Control", "no-store").bodyValue(Map.of("text", "整理后的说明")));
        var endpoint = new HomewardPublicEndpoint(caseRoutes, mock(ClueReportRoutes.class),
            mock(site.muyin.homeward.endpoint.routes.CaseApplicationRoutes.class),
            mock(site.muyin.homeward.endpoint.routes.ClueReceiptRoutes.class), aiRoutes);
        var client = WebTestClient.bindToRouterFunction(endpoint.endpoint()).build();

        client.post().uri("/assist/organize").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"kind\":\"clue\"}").exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("Cache-Control", "no-store")
            .expectBody().jsonPath("$.text").isEqualTo("整理后的说明");
    }
}
