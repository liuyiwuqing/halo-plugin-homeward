package site.muyin.homeward.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.MetadataUtil;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.plugin.ReactiveSettingFetcher;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.scheme.MissingPersonCase;
import site.muyin.homeward.service.impl.MissingPersonCaseServiceImpl;
import site.muyin.homeward.setting.HomewardPublicSettings;

class MissingPersonCaseBatchStatusTest {

    private final ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);

    private final MissingPersonCaseServiceImpl service = new MissingPersonCaseServiceImpl(client,
        new HomewardPublicSettings(mock(ReactiveSettingFetcher.class)), Optional.empty());

    @BeforeEach
    void defaultUpdate() {
        when(client.update(any(MissingPersonCase.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
    }

    @Test
    void batchPublishUpdatesEachCaseWithExistingSideEffects() {
        var a = caseItem("homeward-case-a");
        var b = caseItem("homeward-case-b");
        when(client.fetch(MissingPersonCase.class, "homeward-case-a")).thenReturn(Mono.just(a));
        when(client.fetch(MissingPersonCase.class, "homeward-case-b")).thenReturn(Mono.just(b));

        var result = service.batchUpdateStatus(List.of("homeward-case-a", "homeward-case-b"),
            CaseStatus.PUBLISHED).block(Duration.ofSeconds(1));

        assertThat(result.getUpdated()).isEqualTo(2);
        assertThat(result.getFailed()).isEmpty();
        assertThat(a.getSpec().getStatus()).isEqualTo(CaseStatus.PUBLISHED);
        assertThat(a.getSpec().getPublishedAt()).isNotNull();
        assertThat(a.getSpec().getUpdatedAt()).isNotNull();
        assertThat(MetadataUtil.nullSafeLabels(a).get("homeward.muyin.site/status"))
            .isEqualTo("PUBLISHED");
        assertThat(b.getSpec().getStatus()).isEqualTo(CaseStatus.PUBLISHED);
        verify(client, times(2)).update(any(MissingPersonCase.class));
    }

    @Test
    void batchMarkFoundRecordsFoundTime() {
        var a = caseItem("homeward-case-a");
        when(client.fetch(MissingPersonCase.class, "homeward-case-a")).thenReturn(Mono.just(a));

        var result = service.batchUpdateStatus(List.of("homeward-case-a"), CaseStatus.FOUND)
            .block(Duration.ofSeconds(1));

        assertThat(result.getUpdated()).isEqualTo(1);
        assertThat(a.getSpec().getStatus()).isEqualTo(CaseStatus.FOUND);
        assertThat(a.getSpec().getFoundAt()).isNotNull();
        assertThat(MetadataUtil.nullSafeLabels(a).get("homeward.muyin.site/status"))
            .isEqualTo("FOUND");
    }

    @Test
    void batchKeepsGoingWhenOneCaseIsMissing() {
        var a = caseItem("homeward-case-a");
        when(client.fetch(MissingPersonCase.class, "homeward-case-a")).thenReturn(Mono.just(a));
        when(client.fetch(MissingPersonCase.class, "homeward-case-missing")).thenReturn(Mono.empty());

        var result = service.batchUpdateStatus(
                List.of("homeward-case-missing", "homeward-case-a"), CaseStatus.ARCHIVED)
            .block(Duration.ofSeconds(1));

        assertThat(result.getUpdated()).isEqualTo(1);
        assertThat(result.getFailed()).singleElement().satisfies(failure -> {
            assertThat(failure.getName()).isEqualTo("homeward-case-missing");
            assertThat(failure.getMessage()).isEqualTo("寻亲案例不存在");
        });
        assertThat(a.getSpec().getStatus()).isEqualTo(CaseStatus.ARCHIVED);
    }

    @Test
    void duplicateAndBlankNamesAreDeduplicated() {
        var a = caseItem("homeward-case-a");
        when(client.fetch(MissingPersonCase.class, "homeward-case-a")).thenReturn(Mono.just(a));

        var result = service.batchUpdateStatus(
                List.of(" homeward-case-a ", "homeward-case-a", "  ", "", "homeward-case-a"),
                CaseStatus.PUBLISHED)
            .block(Duration.ofSeconds(1));

        assertThat(result.getUpdated()).isEqualTo(1);
        verify(client, times(1)).fetch(MissingPersonCase.class, "homeward-case-a");
        verify(client, times(1)).update(a);
    }

    @Test
    void invalidNamesAndStatusAreBadRequests() {
        assertRejected(service.batchUpdateStatus(null, CaseStatus.PUBLISHED), "请选择要处理的案例");
        assertRejected(service.batchUpdateStatus(List.of(), CaseStatus.PUBLISHED), "请选择要处理的案例");
        assertRejected(service.batchUpdateStatus(List.of(" ", ""), CaseStatus.PUBLISHED),
            "请选择要处理的案例");
        assertRejected(service.batchUpdateStatus(List.of("homeward-case-a"), null), "状态不能为空");

        var tooMany = new ArrayList<String>();
        for (int i = 0; i < 101; i++) {
            tooMany.add("homeward-case-" + i);
        }
        assertRejected(service.batchUpdateStatus(tooMany, CaseStatus.PUBLISHED),
            "单次最多批量处理 100 个案例");
    }

    private static void assertRejected(Mono<?> operation, String reasonPart) {
        assertThatThrownBy(() -> operation.block(Duration.ofSeconds(1)))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(error.getReason()).contains(reasonPart);
            });
    }

    private static MissingPersonCase caseItem(String name) {
        var item = new MissingPersonCase();
        item.setMetadata(new Metadata());
        item.getMetadata().setName(name);
        item.getSpec().setSlug(name);
        item.getSpec().setPersonName("测试人员");
        return item;
    }
}
