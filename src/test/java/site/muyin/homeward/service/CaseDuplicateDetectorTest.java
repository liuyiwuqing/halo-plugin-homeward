package site.muyin.homeward.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.model.DuplicateCandidateVO;
import site.muyin.homeward.model.DuplicateCheckRequest;
import site.muyin.homeward.scheme.MissingPersonCase;

class CaseDuplicateDetectorTest {

    private final ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);

    private final CaseDuplicateDetector detector = new CaseDuplicateDetector(client);

    @BeforeEach
    void defaults() {
        stubCases();
    }

    @Test
    void sameXunqinwSourceScoresHighAndFieldMappingIsComplete() {
        var existing = candidate("homeward-case-a", "陈安");
        existing.getSpec().setSourceUrl("https://www.xunqinw.cn/xunqin/12345.html");
        existing.getSpec().setSlug("xunqin-12345");
        existing.getSpec().setTitle("陈安的寻亲信息");
        existing.getSpec().setStatus(CaseStatus.PUBLISHED);
        var self = candidate("homeward-case-self", "陈安");
        self.getSpec().setSourceUrl("https://www.xunqinw.cn/xunqin/12345.html");
        stubCases(self, existing);

        var request = new DuplicateCheckRequest();
        request.setName("homeward-case-self");
        request.setSourceUrl("http://xunqinw.cn/xunqin/12345.html?from=share");

        var result = detector.detect(request).block(Duration.ofSeconds(1));

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.getName()).isEqualTo("homeward-case-a");
            assertThat(candidate.getSlug()).isEqualTo("xunqin-12345");
            assertThat(candidate.getTitle()).isEqualTo("陈安的寻亲信息");
            assertThat(candidate.getPersonName()).isEqualTo("陈安");
            assertThat(candidate.getStatus()).isEqualTo("PUBLISHED");
            assertThat(candidate.getScore()).isEqualTo(60);
            assertThat(candidate.getReasons()).containsExactly("来源链接相同");
        });
    }

    @Test
    void plainSourceUrlsAreNormalizedBeforeComparison() {
        var existing = candidate("homeward-case-url", "李四");
        existing.getSpec().setSourceUrl("https://www.example.com/case/42/");
        stubCases(existing);
        var request = new DuplicateCheckRequest();
        request.setSourceUrl("http://example.com/case/42");

        var result = detector.detect(request).block(Duration.ofSeconds(1));

        assertThat(result).singleElement()
            .satisfies(item -> assertThat(item.getScore()).isEqualTo(60));
    }

    @Test
    void sameNameDateLocationHometownAndAgeAreCombined() {
        var existing = candidate("homeward-case-b", "陈 安");
        existing.getSpec().setMissingDate("2017-05-01");
        existing.getSpec().setMissingLocation("沈阳市和平区");
        existing.getSpec().setHometown("辽宁沈阳");
        existing.getSpec().setGender("男");
        existing.getSpec().setMissingAge(8);
        stubCases(existing);
        var request = new DuplicateCheckRequest();
        request.setPersonName("陈安");
        request.setMissingDate("2017年5月1日");
        request.setMissingLocation("和平区");
        request.setHometown("辽宁 沈阳");
        request.setGender("男");
        request.setMissingAge(8);

        var result = detector.detect(request).block(Duration.ofSeconds(1));

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.getScore()).isEqualTo(90);
            assertThat(candidate.getReasons()).containsExactly(
                "姓名相同", "失踪日期相同", "失踪地点相近", "籍贯相同", "性别与年龄相同");
        });
    }

    @Test
    void genericNamesScoreLowAndAreFilteredBelowThreshold() {
        var existing = candidate("homeward-case-generic", "无名");
        stubCases(existing);
        var request = new DuplicateCheckRequest();
        request.setPersonName("无 名");

        assertThat(detector.detect(request).block(Duration.ofSeconds(1))).isEmpty();

        existing.getSpec().setMissingDate("2020-01-01");
        request.setMissingDate("2020-01-01");
        var result = detector.detect(request).block(Duration.ofSeconds(1));
        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.getScore()).isEqualTo(35);
            assertThat(candidate.getReasons()).containsExactly("姓名相同", "失踪日期相同");
        });
    }

    @Test
    void excludesSelfAndDeletingCases() {
        var self = candidate("homeward-case-self", "王五");
        var deleting = candidate("homeward-case-deleting", "王五");
        deleting.getMetadata().setDeletionTimestamp(Instant.now());
        var active = candidate("homeward-case-active", "王五");
        stubCases(self, deleting, active);
        var request = new DuplicateCheckRequest();
        request.setName("homeward-case-self");
        request.setPersonName("王五");

        var result = detector.detect(request).block(Duration.ofSeconds(1));

        assertThat(result).extracting(DuplicateCandidateVO::getName)
            .containsExactly("homeward-case-active");
    }

    @Test
    void sortsByScoreDescendingAndKeepsTopFive() {
        var full = candidate("homeward-case-a", "王小明");
        full.getSpec().setSourceUrl("https://xunqinw.cn/xunqin/999.html");
        full.getSpec().setMissingDate("2010-01-01");
        full.getSpec().setMissingLocation("南京市鼓楼区");
        full.getSpec().setHometown("江苏南京");
        full.getSpec().setGender("男");
        full.getSpec().setMissingAge(5);

        var b = candidate("homeward-case-b", "王小明");
        b.getSpec().setMissingDate("2010-01-01");
        b.getSpec().setMissingLocation("南京市鼓楼区");

        var c = candidate("homeward-case-c", "王小明");
        c.getSpec().setMissingLocation("南京市鼓楼区");
        c.getSpec().setHometown("江苏南京");

        var d = candidate("homeward-case-d", "王小明");
        d.getSpec().setMissingDate("2010-01-01");

        var e = candidate("homeward-case-e", "王小明");
        e.getSpec().setMissingLocation("鼓楼区");

        var f = candidate("homeward-case-f", "王小明");
        f.getSpec().setHometown("江苏南京");

        var g = candidate("homeward-case-g", "王小明");

        stubCases(g, f, e, d, c, b, full);
        var request = new DuplicateCheckRequest();
        request.setPersonName("王小明");
        request.setMissingDate("2010-01-01");
        request.setMissingLocation("南京市鼓楼区");
        request.setHometown("江苏南京");
        request.setGender("男");
        request.setMissingAge(5);
        request.setSourceUrl("http://xunqinw.cn/xunqin/999.html");

        var result = detector.detect(request).block(Duration.ofSeconds(1));

        assertThat(result).extracting(DuplicateCandidateVO::getName)
            .containsExactly("homeward-case-a", "homeward-case-b", "homeward-case-c",
                "homeward-case-d", "homeward-case-e");
        assertThat(result).extracting(DuplicateCandidateVO::getScore)
            .containsExactly(150, 75, 65, 60, 55);
        assertThat(result.get(0).getReasons()).containsExactly(
            "来源链接相同", "姓名相同", "失踪日期相同", "失踪地点相近", "籍贯相同", "性别与年龄相同");
    }

    private void stubCases(MissingPersonCase... items) {
        when(client.listAll(eq(MissingPersonCase.class), any(), any()))
            .thenReturn(items.length == 0 ? Flux.empty() : Flux.just(items));
    }

    private static MissingPersonCase candidate(String name, String personName) {
        var item = new MissingPersonCase();
        item.setMetadata(new Metadata());
        item.getMetadata().setName(name);
        item.getSpec().setSlug(name);
        item.getSpec().setTitle(personName + "的寻亲信息");
        item.getSpec().setPersonName(personName);
        item.getSpec().setStatus(CaseStatus.DRAFT);
        return item;
    }
}
