package site.muyin.homeward.endpoint;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import site.muyin.homeward.endpoint.routes.AutoImportRoutes;
import site.muyin.homeward.importer.XunqinwAutoImportService;
import site.muyin.homeward.model.AutoImportRunSummary;
import site.muyin.homeward.model.AutoImportStatusVO;

class AutoImportRoutesTest {

    @Test
    void reportsAutoImportStatusAndRunsManualImport() {
        var service = mock(XunqinwAutoImportService.class);
        when(service.status()).thenReturn(Mono.just(AutoImportStatusVO.builder()
            .enabled(true)
            .intervalMinutes(30)
            .maxPerRun(5)
            .autoPublish(false)
            .running(false)
            .nextRunAt(Instant.parse("2026-07-21T10:30:00Z"))
            .build()));
        when(service.runManual()).thenReturn(Mono.just(AutoImportRunSummary.builder()
            .trigger("manual")
            .imported(2)
            .markedFound(1)
            .failed(0)
            .build()));
        var client = WebTestClient.bindToRouterFunction(new AutoImportRoutes(service).consoleRoutes())
            .build();

        client.get().uri("/status").exchange().expectStatus().isOk()
            .expectBody()
            .jsonPath("$.enabled").isEqualTo(true)
            .jsonPath("$.intervalMinutes").isEqualTo(30)
            .jsonPath("$.nextRunAt").isEqualTo("2026-07-21T10:30:00Z");
        client.post().uri("/run").exchange().expectStatus().isOk()
            .expectBody()
            .jsonPath("$.trigger").isEqualTo("manual")
            .jsonPath("$.imported").isEqualTo(2)
            .jsonPath("$.markedFound").isEqualTo(1);
    }

    @Test
    void concurrentManualRunReturnsConflict() {
        var service = mock(XunqinwAutoImportService.class);
        when(service.runManual()).thenReturn(Mono.error(new ResponseStatusException(
            HttpStatus.CONFLICT, "自动导入正在执行，请稍后再试")));
        var client = WebTestClient.bindToRouterFunction(new AutoImportRoutes(service).consoleRoutes())
            .build();

        client.post().uri("/run").exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);
    }
}
