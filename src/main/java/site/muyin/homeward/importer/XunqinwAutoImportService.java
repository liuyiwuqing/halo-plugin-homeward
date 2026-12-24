package site.muyin.homeward.importer;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.model.AutoImportRunSummary;
import site.muyin.homeward.model.AutoImportStatusVO;
import site.muyin.homeward.model.CaseImportPreview;
import site.muyin.homeward.model.MissingPersonCaseVO;
import site.muyin.homeward.scheme.MissingPersonCase;
import site.muyin.homeward.service.MissingPersonCaseService;
import site.muyin.homeward.setting.HomewardAutoImportSetting;
import site.muyin.homeward.setting.HomewardAutoImportSettings;

@Slf4j
@Service
public class XunqinwAutoImportService {

    static final int MAX_LIST_PAGES = 5;

    static final int FOUND_CHECK_LIMIT = 10;

    static final int MAX_ERRORS = 10;

    static final String LIST_URL_PREFIX =
        "https://www.xunqinw.cn/xunqin?type=%E6%9C%80%E6%96%B0%E5%8F%91%E5%B8%83&page=";

    private static final String SOURCE_NAME = "寻亲网";

    private static final Pattern SLUG_PATTERN = Pattern.compile("^xunqin-(\\d+)$");

    private final WebPageFetcher webPageFetcher;

    private final CaseImportParser parser;

    private final MissingPersonCaseService caseService;

    private final ReactiveExtensionClient client;

    private final HomewardAutoImportSettings settings;

    private final Clock clock;

    private final AtomicBoolean running = new AtomicBoolean(false);

    private final AtomicInteger foundCursor = new AtomicInteger(0);

    private volatile Instant lastAttemptAt;

    private volatile AutoImportRunSummary lastRun;

    @Autowired
    public XunqinwAutoImportService(WebPageFetcher webPageFetcher, CaseImportParser parser,
        MissingPersonCaseService caseService, ReactiveExtensionClient client,
        HomewardAutoImportSettings settings) {
        this(webPageFetcher, parser, caseService, client, settings, Clock.systemUTC());
    }

    XunqinwAutoImportService(WebPageFetcher webPageFetcher, CaseImportParser parser,
        MissingPersonCaseService caseService, ReactiveExtensionClient client,
        HomewardAutoImportSettings settings, Clock clock) {
        this.webPageFetcher = webPageFetcher;
        this.parser = parser;
        this.caseService = caseService;
        this.client = client;
        this.settings = settings;
        this.clock = clock;
    }

    public Mono<AutoImportStatusVO> status() {
        return settings.get().map(setting -> {
            boolean enabled = setting.enabledOrDefault();
            int intervalMinutes = setting.intervalMinutesOrDefault();
            var status = AutoImportStatusVO.builder()
                .enabled(enabled)
                .intervalMinutes(intervalMinutes)
                .maxPerRun(setting.maxPerRunOrDefault())
                .autoPublish(setting.autoPublishOrDefault())
                .running(running.get())
                .lastRun(lastRun)
                .build();
            Instant last = lastAttemptAt;
            if (enabled && last != null) {
                status.setNextRunAt(last.plus(Duration.ofMinutes(intervalMinutes)));
            }
            return status;
        });
    }

    public Mono<AutoImportRunSummary> runManual() {
        return Mono.defer(() -> {
            if (!running.compareAndSet(false, true)) {
                return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                    "自动导入正在执行，请稍后再试"));
            }
            return settings.get()
                .flatMap(setting -> runOnce("manual", setting))
                .onErrorResume(error -> {
                    lastAttemptAt = clock.instant();
                    return Mono.error(error);
                })
                .doFinally(signal -> running.set(false));
        });
    }

    public Mono<Void> runScheduledIfDue() {
        return Mono.defer(() -> settings.get()
            .flatMap(setting -> {
                if (!setting.enabledOrDefault()) {
                    return Mono.<Void>empty();
                }
                Instant now = clock.instant();
                Instant last = lastAttemptAt;
                if (last != null && now.isBefore(
                    last.plus(Duration.ofMinutes(setting.intervalMinutesOrDefault())))) {
                    return Mono.<Void>empty();
                }
                if (!running.compareAndSet(false, true)) {
                    return Mono.<Void>empty();
                }
                return runOnce("scheduled", setting)
                    .then()
                    .doFinally(signal -> running.set(false));
            })
            .onErrorResume(error -> {
                lastAttemptAt = clock.instant();
                log.warn("寻亲网自动导入调度失败：{}", describe(error));
                return Mono.<Void>empty();
            }));
    }

    private Mono<AutoImportRunSummary> runOnce(String trigger, HomewardAutoImportSetting setting) {
        return Mono.defer(() -> {
            Instant startedAt = clock.instant();
            lastAttemptAt = startedAt;
            var errors = new ArrayList<String>();
            var counters = new int[3];
            int maxPerRun = setting.maxPerRunOrDefault();
            boolean autoPublish = setting.autoPublishOrDefault();

            return listAllCases()
                .flatMap(cases -> {
                    var existingIds = existingIds(cases);
                    var recheckCandidates = foundCheckCandidates(cases);
                    return collectCandidates(existingIds, maxPerRun, 1, new ArrayList<>(), errors,
                        counters)
                        .flatMap(candidates -> importCandidates(candidates, autoPublish, errors,
                            counters))
                        .then(Mono.defer(() -> recheckFound(recheckCandidates, errors, counters)));
                })
                .then(Mono.fromSupplier(() -> finish(trigger, startedAt, counters, errors)))
                .onErrorResume(error -> {
                    counters[2]++;
                    addError(errors, "自动导入执行失败：" + describe(error));
                    return Mono.just(finish(trigger, startedAt, counters, errors));
                });
        });
    }

    private Mono<List<MissingPersonCase>> listAllCases() {
        return client.listAll(MissingPersonCase.class, ListOptions.builder().build(),
            Sort.unsorted()).collectList();
    }

    private static Set<String> existingIds(List<MissingPersonCase> cases) {
        var ids = new LinkedHashSet<String>();
        for (MissingPersonCase item : cases) {
            caseId(item).ifPresent(ids::add);
        }
        return ids;
    }

    static Optional<String> caseId(MissingPersonCase item) {
        if (item == null || item.getSpec() == null) {
            return Optional.empty();
        }
        var spec = item.getSpec();
        Optional<String> fromUrl = XunqinwMissingPersonPageResolver.detailId(spec.getSourceUrl());
        if (fromUrl.isPresent()) {
            return fromUrl;
        }
        String slug = spec.getSlug();
        if (slug == null) {
            return Optional.empty();
        }
        Matcher matcher = SLUG_PATTERN.matcher(slug);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private List<MissingPersonCase> foundCheckCandidates(List<MissingPersonCase> cases) {
        var candidates = new ArrayList<MissingPersonCase>();
        for (MissingPersonCase item : cases) {
            var spec = item.getSpec();
            if (spec == null || (spec.getStatus() != CaseStatus.DRAFT
                && spec.getStatus() != CaseStatus.PUBLISHED)) {
                continue;
            }
            if (item.getMetadata() == null
                || !hasText(item.getMetadata().getName()) || caseId(item).isEmpty()) {
                continue;
            }
            candidates.add(item);
        }
        candidates.sort(Comparator.comparingLong(
            (MissingPersonCase item) -> parseLong(caseId(item).orElse("0"))).reversed());
        return candidates;
    }

    private Mono<List<XunqinwListItem>> collectCandidates(Set<String> existingIds, int maxPerRun,
        int page, List<XunqinwListItem> selected, List<String> errors, int[] counters) {
        if (page > MAX_LIST_PAGES || selected.size() >= maxPerRun) {
            return Mono.just(selected);
        }
        String listUrl = LIST_URL_PREFIX + page;
        return Mono.defer(() -> webPageFetcher.fetch(listUrl))
            .map(fetched -> XunqinwListingParser.parse(fetched.content()))
            .flatMap(items -> {
                for (XunqinwListItem item : items) {
                    if (selected.size() >= maxPerRun) {
                        break;
                    }
                    if (!existingIds.add(item.id())) {
                        continue;
                    }
                    selected.add(item);
                }
                if (items.isEmpty() || selected.size() >= maxPerRun) {
                    return Mono.just(selected);
                }
                return collectCandidates(existingIds, maxPerRun, page + 1, selected, errors,
                    counters);
            })
            .onErrorResume(error -> {
                counters[2]++;
                addError(errors, "列表第 " + page + " 页抓取失败：" + describe(error));
                return Mono.just(selected);
            });
    }

    private Mono<Void> importCandidates(List<XunqinwListItem> candidates, boolean autoPublish,
        List<String> errors, int[] counters) {
        if (candidates.isEmpty()) {
            return Mono.empty();
        }
        return Flux.fromIterable(candidates)
            .concatMap(candidate -> importCandidate(candidate, autoPublish, errors, counters))
            .then();
    }

    private Mono<Void> importCandidate(XunqinwListItem candidate, boolean autoPublish,
        List<String> errors, int[] counters) {
        String detailUrl = candidate.detailUrl();
        return Mono.defer(() -> webPageFetcher.fetch(detailUrl))
            .flatMap(page -> {
                try {
                    CaseImportPreview preview = parser.parse(page.content(), detailUrl);
                    MissingPersonCaseVO data = preview.getCaseData();
                    if (data == null || !hasText(data.getPersonName())) {
                        counters[2]++;
                        addError(errors, "寻亲网 " + candidate.id() + " 未识别到姓名，已跳过");
                        return Mono.<Void>empty();
                    }
                    boolean found = XunqinwFoundDetector.isFoundDetail(page.content())
                        || XunqinwFoundDetector.isFoundListing(candidate.title(),
                            candidate.label());
                    MissingPersonCase item = buildCase(candidate.id(), detailUrl, data, found,
                        autoPublish);
                    return caseService.create(item)
                        .doOnNext(saved -> counters[0]++)
                        .then();
                } catch (Exception error) {
                    counters[2]++;
                    addError(errors, "寻亲网 " + candidate.id() + " 解析失败：" + describe(error));
                    return Mono.<Void>empty();
                }
            })
            .onErrorResume(error -> {
                counters[2]++;
                addError(errors, "寻亲网 " + candidate.id() + " 抓取失败：" + describe(error));
                return Mono.<Void>empty();
            });
    }

    private MissingPersonCase buildCase(String id, String detailUrl, MissingPersonCaseVO data,
        boolean found, boolean autoPublish) {
        var item = new MissingPersonCase();
        var spec = item.getSpec();
        spec.setSlug("xunqin-" + id);
        spec.setTitle(data.getTitle());
        spec.setPersonName(data.getPersonName());
        spec.setGender(data.getGender());
        spec.setBirthDate(data.getBirthDate());
        spec.setMissingDate(data.getMissingDate());
        spec.setMissingAge(data.getMissingAge());
        spec.setCurrentAge(data.getCurrentAge());
        spec.setMissingLocation(data.getMissingLocation());
        spec.setHometown(data.getHometown());
        spec.setCoverImage(data.getCoverImage());
        spec.setGallery(data.getGallery() == null ? new ArrayList<>()
            : new ArrayList<>(data.getGallery()));
        spec.setPhysicalFeatures(data.getPhysicalFeatures());
        spec.setDescription(data.getDescription());
        spec.setContactName(data.getContactName());
        spec.setContactPhone(data.getContactPhone());
        spec.setSourceName(hasText(data.getSourceName()) ? data.getSourceName() : SOURCE_NAME);
        spec.setSourceUrl(detailUrl);
        spec.setStatus(found ? CaseStatus.FOUND
            : (autoPublish ? CaseStatus.PUBLISHED : CaseStatus.DRAFT));
        spec.setPriority(0);
        return item;
    }

    private Mono<Void> recheckFound(List<MissingPersonCase> candidates, List<String> errors,
        int[] counters) {
        if (candidates.isEmpty()) {
            foundCursor.set(0);
            return Mono.empty();
        }
        int size = candidates.size();
        int cursor = Math.floorMod(foundCursor.get(), size);
        int limit = Math.min(FOUND_CHECK_LIMIT, size);
        var batch = new ArrayList<MissingPersonCase>(limit);
        for (int i = 0; i < limit; i++) {
            batch.add(candidates.get((cursor + i) % size));
        }
        foundCursor.set((cursor + limit) % size);
        return Flux.fromIterable(batch)
            .concatMap(item -> recheckCase(item, errors, counters))
            .then();
    }

    private Mono<Void> recheckCase(MissingPersonCase item, List<String> errors, int[] counters) {
        String id = caseId(item).orElse(null);
        String name = item.getMetadata() == null ? null : item.getMetadata().getName();
        if (id == null || !hasText(name)) {
            return Mono.empty();
        }
        String detailUrl = XunqinwMissingPersonPageResolver.canonicalDetailUrl(id);
        return Mono.defer(() -> webPageFetcher.fetch(detailUrl))
            .flatMap(page -> {
                if (!XunqinwFoundDetector.isFoundDetail(page.content())) {
                    return Mono.<Void>empty();
                }
                return caseService.updateStatus(name, CaseStatus.FOUND)
                    .doOnNext(updated -> counters[1]++)
                    .then();
            })
            .onErrorResume(error -> {
                counters[2]++;
                addError(errors, "寻亲网 " + id + " 状态复核失败：" + describe(error));
                return Mono.<Void>empty();
            });
    }

    private AutoImportRunSummary finish(String trigger, Instant startedAt, int[] counters,
        List<String> errors) {
        Instant finishedAt = clock.instant();
        var summary = AutoImportRunSummary.builder()
            .trigger(trigger)
            .startedAt(startedAt)
            .finishedAt(finishedAt)
            .imported(counters[0])
            .markedFound(counters[1])
            .failed(counters[2])
            .errors(List.copyOf(errors))
            .build();
        lastRun = summary;
        log.info("寻亲网自动导入完成：trigger={}, imported={}, markedFound={}, failed={}", trigger,
            summary.getImported(), summary.getMarkedFound(), summary.getFailed());
        if (summary.getFailed() > 0) {
            log.warn("寻亲网自动导入存在失败：trigger={}, failed={}, sample={}", trigger,
                summary.getFailed(), errors.isEmpty() ? "" : errors.get(0));
        }
        return summary;
    }

    private static void addError(List<String> errors, String message) {
        if (errors.size() < MAX_ERRORS) {
            errors.add(message);
        }
    }

    private static String describe(Throwable error) {
        String message = error instanceof ResponseStatusException response
            && response.getReason() != null && !response.getReason().isBlank()
            ? response.getReason() : error.getMessage();
        if (message == null || message.isBlank()) {
            message = error.getClass().getSimpleName();
        }
        return message.length() > 80 ? message.substring(0, 80) : message;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
