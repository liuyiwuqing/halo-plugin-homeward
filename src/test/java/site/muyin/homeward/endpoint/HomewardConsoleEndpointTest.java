package site.muyin.homeward.endpoint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import site.muyin.homeward.endpoint.routes.AiRoutes;
import site.muyin.homeward.endpoint.routes.AutoImportRoutes;
import site.muyin.homeward.endpoint.routes.CaseApplicationRoutes;
import site.muyin.homeward.endpoint.routes.ClueReportRoutes;
import site.muyin.homeward.endpoint.routes.DashboardRoutes;
import site.muyin.homeward.endpoint.routes.MissingPersonCaseRoutes;

class HomewardConsoleEndpointTest {

    @Test
    void mountsAiRoutesUnderTheAiPath() {
        var aiRoutes = mock(AiRoutes.class);
        when(aiRoutes.consoleRoutes()).thenReturn(RouterFunctions.route()
            .GET("/ping", request -> ServerResponse.ok().bodyValue(Map.of("pong", true)))
            .build());
        var caseRoutes = mock(MissingPersonCaseRoutes.class);
        var clueRoutes = mock(ClueReportRoutes.class);
        var dashboardRoutes = mock(DashboardRoutes.class);
        var applicationRoutes = mock(CaseApplicationRoutes.class);
        var autoImportRoutes = mock(AutoImportRoutes.class);
        var empty = RouterFunctions.route(request -> false,
            request -> ServerResponse.notFound().build());
        when(caseRoutes.consoleRoutes()).thenReturn(empty);
        when(clueRoutes.consoleRoutes()).thenReturn(empty);
        when(dashboardRoutes.consoleRoutes()).thenReturn(empty);
        when(applicationRoutes.consoleRoutes()).thenReturn(empty);
        when(autoImportRoutes.consoleRoutes()).thenReturn(empty);
        var endpoint = new HomewardConsoleEndpoint(caseRoutes, clueRoutes, dashboardRoutes,
            applicationRoutes, autoImportRoutes, aiRoutes);
        var client = WebTestClient.bindToRouterFunction(endpoint.endpoint()).build();

        client.get().uri("/ai/ping").exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$.pong").isEqualTo(true);
    }
}
