package site.muyin.homeward.endpoint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import site.muyin.homeward.endpoint.routes.MissingPersonCaseRoutes;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.importer.CaseImportService;
import site.muyin.homeward.model.BatchCaseStatusResult;
import site.muyin.homeward.model.DuplicateCandidateVO;
import site.muyin.homeward.service.CaseDuplicateDetector;
import site.muyin.homeward.service.MissingPersonCaseService;

class MissingPersonCaseConsoleRoutesTest {

    private final MissingPersonCaseService service = mock(MissingPersonCaseService.class);

    private final CaseImportService caseImportService = mock(CaseImportService.class);

    private final CaseDuplicateDetector duplicateDetector = mock(CaseDuplicateDetector.class);

    private final WebTestClient client = WebTestClient
        .bindToRouterFunction(new MissingPersonCaseRoutes(service, caseImportService,
            duplicateDetector).consoleRoutes())
        .build();

    @Test
    void batchStatusRouteMapsActionToCaseStatus() {
        var result = new BatchCaseStatusResult();
        result.setUpdated(2);
        when(service.batchUpdateStatus(anyList(), eq(CaseStatus.PUBLISHED)))
            .thenReturn(Mono.just(result));

        client.post().uri("/batch/status").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"names\":[\"homeward-case-a\",\"homeward-case-b\"],\"action\":\"publish\"}")
            .exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$.updated").isEqualTo(2);

        verify(service).batchUpdateStatus(List.of("homeward-case-a", "homeward-case-b"),
            CaseStatus.PUBLISHED);
    }

    @Test
    void batchStatusRouteMapsMarkFoundAndArchiveActions() {
        when(service.batchUpdateStatus(anyList(), eq(CaseStatus.FOUND)))
            .thenReturn(Mono.just(new BatchCaseStatusResult()));
        when(service.batchUpdateStatus(anyList(), eq(CaseStatus.ARCHIVED)))
            .thenReturn(Mono.just(new BatchCaseStatusResult()));

        client.post().uri("/batch/status").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"names\":[\"homeward-case-a\"],\"action\":\"mark-found\"}")
            .exchange().expectStatus().isOk();
        client.post().uri("/batch/status").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"names\":[\"homeward-case-a\"],\"action\":\"archive\"}")
            .exchange().expectStatus().isOk();

        verify(service).batchUpdateStatus(List.of("homeward-case-a"), CaseStatus.FOUND);
        verify(service).batchUpdateStatus(List.of("homeward-case-a"), CaseStatus.ARCHIVED);
    }

    @Test
    void invalidBatchActionIsBadRequestWithChineseReason() {
        client.post().uri("/batch/status").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"names\":[\"homeward-case-a\"],\"action\":\"delete\"}")
            .exchange()
            .expectStatus().isBadRequest();

        verifyNoInteractions(service);
    }

    @Test
    void duplicatesRouteReturnsCandidates() {
        var candidate = new DuplicateCandidateVO();
        candidate.setName("homeward-case-a");
        candidate.setTitle("小安的寻亲信息");
        candidate.setScore(60);
        candidate.setReasons(List.of("来源链接相同"));
        when(duplicateDetector.detect(any())).thenReturn(Mono.just(List.of(candidate)));

        client.post().uri("/duplicates").contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"personName\":\"陈安\",\"sourceUrl\":\"https://www.xunqinw.cn/xunqin/1.html\"}")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$[0].name").isEqualTo("homeward-case-a")
            .jsonPath("$[0].score").isEqualTo(60)
            .jsonPath("$[0].reasons[0]").isEqualTo("来源链接相同");

        verify(duplicateDetector).detect(any());
    }
}
