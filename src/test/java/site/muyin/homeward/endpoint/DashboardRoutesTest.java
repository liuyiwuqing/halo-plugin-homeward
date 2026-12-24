package site.muyin.homeward.endpoint;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import site.muyin.homeward.endpoint.routes.DashboardRoutes;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.enums.ClueStatus;
import site.muyin.homeward.scheme.CaseApplication;
import site.muyin.homeward.service.CaseApplicationService;
import site.muyin.homeward.service.ClueReportService;
import site.muyin.homeward.service.MissingPersonCaseService;

class DashboardRoutesTest {

    @Test
    void statsIncludePendingApplicationsAndDraftCases() {
        var caseService = mock(MissingPersonCaseService.class);
        var clueService = mock(ClueReportService.class);
        var applicationService = mock(CaseApplicationService.class);
        when(caseService.countAll()).thenReturn(Mono.just(12L));
        when(caseService.countByStatus(CaseStatus.PUBLISHED)).thenReturn(Mono.just(5L));
        when(caseService.countByStatus(CaseStatus.FOUND)).thenReturn(Mono.just(3L));
        when(caseService.countByStatus(CaseStatus.DRAFT)).thenReturn(Mono.just(4L));
        when(clueService.countByStatus(ClueStatus.PENDING)).thenReturn(Mono.just(2L));
        when(applicationService.countByStatus(CaseApplication.Status.PENDING))
            .thenReturn(Mono.just(6L));
        var client = WebTestClient.bindToRouterFunction(
            new DashboardRoutes(caseService, clueService, applicationService)
                .consoleRoutes()).build();

        client.get().uri("/stats").exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalCases").isEqualTo(12)
            .jsonPath("$.publishedCases").isEqualTo(5)
            .jsonPath("$.foundCases").isEqualTo(3)
            .jsonPath("$.pendingClues").isEqualTo(2)
            .jsonPath("$.pendingApplications").isEqualTo(6)
            .jsonPath("$.draftCases").isEqualTo(4);

        verify(applicationService).countByStatus(CaseApplication.Status.PENDING);
        verify(caseService).countByStatus(CaseStatus.DRAFT);
    }
}
