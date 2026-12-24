package site.muyin.homeward.service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import site.muyin.homeward.model.DuplicateCandidateVO;
import site.muyin.homeward.model.DuplicateCheckRequest;
import site.muyin.homeward.scheme.MissingPersonCase;

/**
 * 确定性的重复案例检测：不依赖 AI，规则可解释，结果仅供人工核对。
 */
@Service
@RequiredArgsConstructor
public class CaseDuplicateDetector {

    static final int MIN_SCORE = 35;

    static final int MAX_RESULTS = 5;

    private static final Pattern XUNQINW_PATTERN = Pattern.compile("xunqin/(\\d+)(?:\\.html)?");

    private static final Pattern XUNQINW_SLUG_PATTERN = Pattern.compile("^xunqin-(\\d+)$");

    private static final Set<String> GENERIC_NAMES = Set.of(
        "无名", "无名氏", "不详", "婴儿", "男婴", "女婴", "男孩", "女孩", "儿童", "孩子",
        "未知", "佚名", "未知名", "身份不详", "姓名不详", "失踪人员");

    private final ReactiveExtensionClient client;

    public Mono<List<DuplicateCandidateVO>> detect(DuplicateCheckRequest request) {
        if (request == null) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "请求内容不能为空"));
        }
        return client.listAll(MissingPersonCase.class, ListOptions.builder().build(), Sort.unsorted())
            .filter(item -> !isDeleted(item))
            .filter(item -> !sameName(request.getName(), item))
            .map(item -> score(request, item))
            .filter(candidate -> candidate.getScore() >= MIN_SCORE)
            .sort(Comparator.comparingInt(DuplicateCandidateVO::getScore).reversed())
            .take(MAX_RESULTS)
            .collectList();
    }

    private static boolean isDeleted(MissingPersonCase item) {
        if (item == null) {
            return true;
        }
        var metadata = item.getMetadata();
        return metadata != null && metadata.getDeletionTimestamp() != null;
    }

    private static boolean sameName(String requestedName, MissingPersonCase item) {
        if (!hasText(requestedName) || item.getMetadata() == null) {
            return false;
        }
        return requestedName.trim().equals(item.getMetadata().getName());
    }

    private static DuplicateCandidateVO score(DuplicateCheckRequest request, MissingPersonCase item) {
        var spec = item.getSpec();
        int score = 0;
        var reasons = new LinkedHashSet<String>();

        if (sameSource(request, item, spec)) {
            score += 60;
            reasons.add("来源链接相同");
        }
        String requestedName = normalizeText(request.getPersonName());
        String candidateName = spec == null ? null : normalizeText(spec.getPersonName());
        if (requestedName != null && requestedName.equals(candidateName)) {
            boolean generic = GENERIC_NAMES.contains(requestedName);
            score += generic ? 15 : 40;
            reasons.add("姓名相同");
        }
        String requestedDate = normalizeDate(request.getMissingDate());
        String candidateDate = spec == null ? null : normalizeDate(spec.getMissingDate());
        if (requestedDate != null && requestedDate.equals(candidateDate)) {
            score += 20;
            reasons.add("失踪日期相同");
        }
        String requestedLocation = normalizeText(request.getMissingLocation());
        String candidateLocation = spec == null ? null : normalizeText(spec.getMissingLocation());
        if (similarLocation(requestedLocation, candidateLocation)) {
            score += 15;
            reasons.add("失踪地点相近");
        }
        String requestedHometown = normalizeText(request.getHometown());
        String candidateHometown = spec == null ? null : normalizeText(spec.getHometown());
        if (requestedHometown != null && requestedHometown.equals(candidateHometown)) {
            score += 10;
            reasons.add("籍贯相同");
        }
        if (sameGenderAndAge(request, spec)) {
            score += 5;
            reasons.add("性别与年龄相同");
        }

        var candidate = new DuplicateCandidateVO();
        var metadata = item.getMetadata();
        candidate.setName(metadata == null ? null : metadata.getName());
        candidate.setSlug(spec == null ? null : spec.getSlug());
        candidate.setTitle(spec == null ? null : spec.getTitle());
        candidate.setPersonName(spec == null ? null : spec.getPersonName());
        candidate.setStatus(spec == null || spec.getStatus() == null ? null : spec.getStatus().name());
        candidate.setScore(score);
        candidate.setReasons(new ArrayList<>(reasons));
        return candidate;
    }

    private static boolean sameSource(DuplicateCheckRequest request, MissingPersonCase item,
                                      MissingPersonCase.Spec spec) {
        if (!hasText(request.getSourceUrl())) {
            return false;
        }
        String requestedUrl = normalizeUrl(request.getSourceUrl());
        String requestedId = xunqinwId(request.getSourceUrl());
        String candidateUrl = spec == null ? null : normalizeUrl(spec.getSourceUrl());
        if (requestedUrl != null && requestedUrl.equals(candidateUrl)) {
            return true;
        }
        if (requestedId != null) {
            String candidateId = xunqinwId(spec == null ? null : spec.getSourceUrl());
            if (requestedId.equals(candidateId)) {
                return true;
            }
            String slug = spec == null || spec.getSlug() == null ? null
                : spec.getSlug().trim().toLowerCase(Locale.ROOT);
            if (slug != null) {
                Matcher matcher = XUNQINW_SLUG_PATTERN.matcher(slug);
                if (matcher.matches() && requestedId.equals(matcher.group(1))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean similarLocation(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        if (left.length() < 2 || right.length() < 2) {
            return false;
        }
        return left.equals(right) || left.contains(right) || right.contains(left);
    }

    private static boolean sameGenderAndAge(DuplicateCheckRequest request, MissingPersonCase.Spec spec) {
        if (spec == null) {
            return false;
        }
        String leftGender = normalizeText(request.getGender());
        String rightGender = normalizeText(spec.getGender());
        if (leftGender == null || !leftGender.equals(rightGender)) {
            return false;
        }
        if (request.getMissingAge() != null && request.getMissingAge().equals(spec.getMissingAge())) {
            return true;
        }
        return request.getCurrentAge() != null && request.getCurrentAge().equals(spec.getCurrentAge());
    }

    private static final Pattern DATE_PATTERN = Pattern.compile(
        "(\\d{4})[年./-](\\d{1,2})[月./-](\\d{1,2})日?");

    static String normalizeDate(String value) {
        if (!hasText(value)) {
            return null;
        }
        Matcher matcher = DATE_PATTERN.matcher(value.trim());
        if (matcher.find()) {
            try {
                return LocalDate.of(Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)))
                    .toString();
            } catch (DateTimeException ignored) {
                // 非法日期继续按文本归一化比较
            }
        }
        return normalizeText(value);
    }

    static String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim()
            .replaceAll("[\\s,，.。!！?？、;；:：'\"“”‘’·\\-—_()（）\\[\\]【】<>《》]", "")
            .toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    static String normalizeUrl(String value) {
        if (!hasText(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        String id = xunqinwId(normalized);
        if (id != null) {
            return "xunqinw:" + id;
        }
        if (normalized.startsWith("https://")) {
            normalized = normalized.substring("https://".length());
        } else if (normalized.startsWith("http://")) {
            normalized = normalized.substring("http://".length());
        }
        if (normalized.startsWith("www.")) {
            normalized = normalized.substring("www.".length());
        }
        int queryStart = normalized.indexOf('?');
        if (queryStart >= 0) {
            normalized = normalized.substring(0, queryStart);
        }
        int hashStart = normalized.indexOf('#');
        if (hashStart >= 0) {
            normalized = normalized.substring(0, hashStart);
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private static String xunqinwId(String value) {
        if (!hasText(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!normalized.contains("xunqinw") && !normalized.contains("/xunqin/")) {
            return null;
        }
        Matcher matcher = XUNQINW_PATTERN.matcher(normalized);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
