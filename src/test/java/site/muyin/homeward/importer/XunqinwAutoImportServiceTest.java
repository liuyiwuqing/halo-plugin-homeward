package site.muyin.homeward.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.model.AutoImportRunSummary;
import site.muyin.homeward.model.MissingPersonCaseVO;
import site.muyin.homeward.scheme.MissingPersonCase;
import site.muyin.homeward.service.MissingPersonCaseService;
import site.muyin.homeward.setting.HomewardAutoImportSetting;
import site.muyin.homeward.setting.HomewardAutoImportSettings;

class XunqinwAutoImportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T08:00:00Z");

    private ReactiveExtensionClient client;

    private MissingPersonCaseService caseService;

    private HomewardAutoImportSettings settings;

    private MutableClock clock;

    private HomewardAutoImportSetting setting;

    private List<MissingPersonCase> existing;

    private List<MissingPersonCase> created;

    private List<String> fetchedUrls;

    private Map<String, String> rawDetailPages;

    private String listPageHtml;

    private XunqinwAutoImportService service;

    @BeforeEach
    void setUp() {
        client = mock(ReactiveExtensionClient.class);
        caseService = mock(MissingPersonCaseService.class);
        settings = mock(HomewardAutoImportSettings.class);
        clock = new MutableClock(NOW);
        setting = HomewardAutoImportSetting.defaults();
        existing = new ArrayList<>();
        created = new ArrayList<>();
        fetchedUrls = new ArrayList<>();
        rawDetailPages = new java.util.HashMap<>();
        listPageHtml = listHtml("2491", "2492", "2490");

        when(settings.get()).thenReturn(Mono.defer(() -> Mono.just(setting)));
        when(client.listAll(eq(MissingPersonCase.class), any(ListOptions.class), any(Sort.class)))
            .thenAnswer(invocation -> Flux.fromIterable(existing));
        when(caseService.create(any(MissingPersonCase.class))).thenAnswer(invocation -> {
            MissingPersonCase item = invocation.getArgument(0);
            created.add(item);
            return Mono.just(MissingPersonCaseVO.from(item));
        });
        when(caseService.updateStatus(anyString(), any(CaseStatus.class)))
            .thenReturn(Mono.just(new MissingPersonCaseVO()));
        service = new XunqinwAutoImportService(fetcher(), new CaseImportParser(new ObjectMapper()),
            caseService, client, settings, clock);
    }

    @Test
    void manualRunImportsNewestCasesDedupesExistingAndSkipsFoundRecheckErrors() {
        setting.setEnabled(true);
        setting.setMaxPerRun(2);
        setting.setAutoPublish(false);
        var existingCase = caseWith("2490", CaseStatus.PUBLISHED, "xunqin-2490");
        existingCase.getSpec().setSourceUrl(
            "http://xunqinw.cn/xunqin/2490.html?from=list");
        existing.add(existingCase);

        var summary = service.runManual().block(Duration.ofSeconds(2));

        assertThat(summary).isNotNull();
        assertThat(summary.getTrigger()).isEqualTo("manual");
        assertThat(summary.getImported()).isEqualTo(2);
        assertThat(summary.getMarkedFound()).isZero();
        assertThat(summary.getFailed()).isZero();
        assertThat(summary.getErrors()).isEmpty();
        assertThat(created).extracting(item -> item.getSpec().getSlug())
            .containsExactly("xunqin-2491", "xunqin-2492");
        assertThat(created).allSatisfy(item -> {
            var spec = item.getSpec();
            assertThat(spec.getStatus()).isEqualTo(CaseStatus.DRAFT);
            assertThat(spec.getSourceName()).isEqualTo("寻亲网");
            assertThat(spec.getSourceUrl()).startsWith("https://www.xunqinw.cn/xunqin/");
            assertThat(spec.getPriority()).isZero();
        });
        var first = created.get(0).getSpec();
        assertThat(first.getPersonName()).isEqualTo("测试2491");
        assertThat(first.getGender()).isEqualTo("男");
        assertThat(first.getCurrentAge()).isEqualTo(34);
        assertThat(first.getPhysicalFeatures()).isEqualTo("170CM");
        assertThat(first.getMissingDate()).isEqualTo("1992-01-10");
        assertThat(first.getHometown()).isEqualTo("湖南-邵阳");
        assertThat(first.getDescription()).contains("失踪经过描述");
        assertThat(first.getCoverImage())
            .isEqualTo("https://www.xunqinw.cn/seeks/x2023/51797677908.png");
        assertThat(first.getGallery()).containsExactly(
            "https://www.xunqinw.cn/seeks/x2023/photo-2.png");

        // 只翻到第 1 页凑满 2 条；2490 作为仓库中已存在案例被复核一次且未命中已找到。
        assertThat(fetchedUrls.stream().filter(url -> url.contains("/xunqin?")).count())
            .isEqualTo(1);
        assertThat(fetchedUrls).contains(
            "https://www.xunqinw.cn/xunqin/2491.html",
            "https://www.xunqinw.cn/xunqin/2492.html",
            "https://www.xunqinw.cn/xunqin/2490.html");
        assertThat(fetchedUrls).doesNotContain("http://xunqinw.cn/xunqin/2490.html?from=list");
        verify(caseService, never()).updateStatus(anyString(), eq(CaseStatus.FOUND));
    }

    @Test
    void manualRunStillWorksWhenDisabledAndClampsMaxPerRun() {
        setting.setEnabled(false);
        setting.setMaxPerRun(0);

        var summary = service.runManual().block(Duration.ofSeconds(2));

        assertThat(summary).isNotNull();
        assertThat(summary.getImported()).isEqualTo(1);
        assertThat(created).extracting(item -> item.getSpec().getSlug())
            .containsExactly("xunqin-2491");
        var status = service.status().block(Duration.ofSeconds(1));
        assertThat(status).isNotNull();
        assertThat(status.isEnabled()).isFalse();
        assertThat(status.getMaxPerRun()).isEqualTo(1);
        assertThat(status.getNextRunAt()).isNull();
        assertThat(status.getLastRun()).isNotNull();
    }

    @Test
    void autoPublishIsAppliedAndFoundDetailIsMarkedFoundOnImport() {
        setting.setEnabled(true);
        setting.setAutoPublish(true);
        setting.setMaxPerRun(5);
        listPageHtml = listHtml("2496", "2495");
        rawDetailPages.put("2496", detailHtml("2496", "测试2496", "感谢大家，已找到家人。"));
        rawDetailPages.put("2495", detailHtml("2495", "测试2495", "失踪经过描述"));

        var summary = service.runManual().block(Duration.ofSeconds(2));

        assertThat(summary).isNotNull();
        assertThat(summary.getImported()).isEqualTo(2);
        assertThat(created).extracting(item -> item.getSpec().getStatus())
            .containsExactly(CaseStatus.FOUND, CaseStatus.PUBLISHED);
    }

    @Test
    void foundRecheckIsLimitedToTenCasesAndRotatesCursorBetweenRuns() {
        setting.setEnabled(true);
        setting.setMaxPerRun(1);
        listPageHtml = "<html><body></body></html>";
        for (int id = 2501; id <= 2512; id++) {
            existing.add(caseWith(String.valueOf(id), CaseStatus.DRAFT, "xunqin-" + id));
        }
        rawDetailPages.put("2501", detailHtml("2501", "测试2501", "已经找到家人"));

        var firstRun = service.runManual().block(Duration.ofSeconds(2));
        assertThat(firstRun).isNotNull();
        assertThat(firstRun.getMarkedFound()).isZero();
        var firstDetails = fetchedUrls.stream()
            .filter(url -> url.contains("/xunqin/")).toList();
        assertThat(firstDetails).hasSize(10);
        assertThat(firstDetails).contains(
            "https://www.xunqinw.cn/xunqin/2512.html",
            "https://www.xunqinw.cn/xunqin/2503.html");
        assertThat(firstDetails).doesNotContain(
            "https://www.xunqinw.cn/xunqin/2502.html",
            "https://www.xunqinw.cn/xunqin/2501.html");

        fetchedUrls.clear();
        var secondRun = service.runManual().block(Duration.ofSeconds(2));
        assertThat(secondRun).isNotNull();
        assertThat(secondRun.getMarkedFound()).isEqualTo(1);
        var secondDetails = fetchedUrls.stream()
            .filter(url -> url.contains("/xunqin/")).toList();
        assertThat(secondDetails).hasSize(10);
        assertThat(secondDetails).contains(
            "https://www.xunqinw.cn/xunqin/2502.html",
            "https://www.xunqinw.cn/xunqin/2501.html");
        assertThat(secondDetails).doesNotContain(
            "https://www.xunqinw.cn/xunqin/2504.html",
            "https://www.xunqinw.cn/xunqin/2503.html");
        verify(caseService).updateStatus("homeward-case-xunqin-2501", CaseStatus.FOUND);
    }

    @Test
    void listFailureIsRecordedWithoutThrowing() {
        setting.setEnabled(true);
        WebPageFetcher failing = url -> Mono.error(
            new ResponseStatusException(HttpStatus.BAD_GATEWAY, "来源网页返回 HTTP 500"));

        var summary = service(failing).runManual().block(Duration.ofSeconds(2));

        assertThat(summary).isNotNull();
        assertThat(summary.getImported()).isZero();
        assertThat(summary.getFailed()).isEqualTo(1);
        assertThat(summary.getErrors()).singleElement()
            .asString().contains("列表第 1 页抓取失败").contains("来源网页返回 HTTP 500");
    }

    @Test
    void scheduledTickRespectsEnabledAndInterval() {
        setting.setEnabled(false);
        service.runScheduledIfDue().block(Duration.ofSeconds(2));
        assertThat(fetchedUrls).isEmpty();
        verify(client, never()).listAll(any(), any(), any());

        setting.setEnabled(true);
        setting.setIntervalMinutes(5);
        setting.setMaxPerRun(1);
        service.runScheduledIfDue().block(Duration.ofSeconds(2));
        assertThat(fetchedUrls).isNotEmpty();

        fetchedUrls.clear();
        service.runScheduledIfDue().block(Duration.ofSeconds(2));
        assertThat(fetchedUrls).isEmpty();

        clock.set(NOW.plus(Duration.ofMinutes(5)));
        service.runScheduledIfDue().block(Duration.ofSeconds(2));
        assertThat(fetchedUrls).isNotEmpty();
    }

    @Test
    void statusComputesNextRunAtFromLastAttempt() {
        setting.setEnabled(true);
        setting.setIntervalMinutes(30);
        setting.setMaxPerRun(3);
        setting.setAutoPublish(true);
        var before = service.status().block(Duration.ofSeconds(1));
        assertThat(before).isNotNull();
        assertThat(before.getNextRunAt()).isNull();
        assertThat(before.isEnabled()).isTrue();
        assertThat(before.getIntervalMinutes()).isEqualTo(30);
        assertThat(before.getMaxPerRun()).isEqualTo(3);
        assertThat(before.isAutoPublish()).isTrue();
        assertThat(before.isRunning()).isFalse();

        service.runManual().block(Duration.ofSeconds(2));
        var after = service.status().block(Duration.ofSeconds(1));
        assertThat(after).isNotNull();
        assertThat(after.getNextRunAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(after.getLastRun()).isNotNull();
    }

    @Test
    void concurrentManualRunReturnsConflict() {
        setting.setEnabled(true);
        Sinks.One<FetchedWebPage> pending = Sinks.one();
        var started = new AtomicBoolean(false);
        WebPageFetcher blocking = url -> {
            started.set(true);
            return pending.asMono();
        };
        var blockingService = service(blocking);
        var subscription = blockingService.runManual().subscribe();

        assertThat(started).isTrue();
        assertThatThrownBy(() -> blockingService.runManual().block(Duration.ofSeconds(1)))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(error.getReason()).isEqualTo("自动导入正在执行，请稍后再试");
            });

        pending.tryEmitValue(new FetchedWebPage("list", "<html><body></body></html>"));
        subscription.dispose();
        assertThat(blockingService.status().block(Duration.ofSeconds(1)).isRunning()).isFalse();
    }

    private XunqinwAutoImportService service(WebPageFetcher fetcher) {
        return new XunqinwAutoImportService(fetcher, new CaseImportParser(new ObjectMapper()),
            caseService, client, settings, clock);
    }

    private WebPageFetcher fetcher() {
        return url -> Mono.fromSupplier(() -> {
            fetchedUrls.add(url);
            if (url.contains("/xunqin?")) {
                return new FetchedWebPage(url, listPageHtml);
            }
            String id = XunqinwMissingPersonPageResolver.detailId(url).orElse("");
            String raw = rawDetailPages.getOrDefault(id,
                detailHtml(id, "测试" + id, "失踪经过描述"));
            return new FetchedWebPage(url,
                XunqinwMissingPersonPageResolver.enrich(URI.create(url), raw));
        });
    }

    private static MissingPersonCase caseWith(String id, CaseStatus status, String slug) {
        var item = new MissingPersonCase();
        var metadata = new Metadata();
        metadata.setName("homeward-case-" + slug);
        item.setMetadata(metadata);
        var spec = item.getSpec();
        spec.setSlug(slug);
        spec.setSourceUrl(XunqinwMissingPersonPageResolver.canonicalDetailUrl(id));
        spec.setPersonName("测试" + id);
        spec.setStatus(status);
        return item;
    }

    private static String listHtml(String... ids) {
        var card = new StringBuilder();
        for (String id : ids) {
            card.append("<div class=\"hallitem\"><a href=\"/xunqin/").append(id)
                .append(".html\"><div class=\"halltit\">寻找").append(id)
                .append("</div></a></div>");
        }
        return "<html><body><div class=\"hallList\">" + card + "</div></body></html>";
    }

    private static String detailHtml(String id, String name, String missdetail) {
        return """
            <html>
              <head><title>寻亲(%s) - 寻亲网</title></head>
              <body>
                <h1 class="traceTitle">寻找%s</h1>
                <div class="topmes">
                  <img src="/seeks/x2023/51797677908.png" class="itemimg" alt="寻亲照片">
                  <div class="mesbox">
                    <p class="mes"><span class="mestit">姓名：</span><span class="mesdetail">%s</span></p>
                    <p class="mes"><span class="mestit">性别：</span><span class="mesdetail">男</span></p>
                    <p class="mes"><span class="mestit">年龄：</span><span class="mesdetail">34岁</span></p>
                    <p class="mes"><span class="mestit">身高：</span><span class="mesdetail">170CM</span></p>
                    <p class="mes"><span class="mestit">失踪日期：</span><span class="mesdetail">1992-01-10</span></p>
                    <p class="mes"><span class="mestit">籍贯：</span><span class="mesdetail">湖南-邵阳</span></p>
                    <p class="mes"><span class="mestit">失踪地点：</span><span class="mesdetail">湖南省邵东市</span></p>
                  </div>
                </div>
                <div class="picList">
                  <img src="/seeks/x2023/photo-2.png" alt="寻亲照片二">
                </div>
                <div class="botmes">
                  <p class="bottitle">失踪经过：</p>
                  <p class="missdetail">%s</p>
                </div>
              </body>
            </html>
            """.formatted(id, name, name, missdetail);
    }

    static final class MutableClock extends Clock {

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
