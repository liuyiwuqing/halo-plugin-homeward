package site.muyin.homeward.importer;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Normalizes a public xunqinw.cn missing-person detail page into reviewable source fields.
 *
 * <p>The resolver is deliberately limited to the official detail path on xunqinw.cn. It only
 * rewrites page content locally and never downloads images or follows a URL read from the page.</p>
 */
final class XunqinwMissingPersonPageResolver {

    static final String SOURCE_NAME = "寻亲网";

    private static final String CANONICAL_ORIGIN = "https://www.xunqinw.cn";

    private static final Pattern DETAIL_PATH = Pattern.compile("^/xunqin/(\\d+)\\.html$");

    private static final String DEFAULT_IMAGE_PATH = "/seeks/default.png";

    private static final Map<String, String> FIELD_LABELS = fieldLabels();

    private static final Pattern DECORATIVE_IMAGE_URL = Pattern.compile(
        "(?i)(/home/img/code\\.png|/home/img/iwkefu\\.jpg|/tutu\\.png|/seeks/default\\.png"
            + "|qrcode|logo|icon|avatar)(?:$|[?#])");

    private static final Pattern DECORATIVE_IMAGE_HINT = Pattern.compile(
        "(?i)(codeimg|二维码|qrcode|客服|占位|logo|icon|avatar)");

    private XunqinwMissingPersonPageResolver() {
    }

    static boolean isXunqinwDetail(URI source) {
        return detailId(source).isPresent();
    }

    static Optional<String> detailId(URI source) {
        if (source == null) {
            return Optional.empty();
        }
        String host = source.getHost();
        if (host == null || !("www.xunqinw.cn".equalsIgnoreCase(host)
            || "xunqinw.cn".equalsIgnoreCase(host))) {
            return Optional.empty();
        }
        return detailIdByPath(source.getPath());
    }

    static Optional<String> detailId(String url) {
        if (!hasText(url)) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (scheme != null && !"http".equalsIgnoreCase(scheme)
                && !"https".equalsIgnoreCase(scheme)) {
                return Optional.empty();
            }
            return detailId(uri);
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    static Optional<String> detailIdByPath(String path) {
        if (path == null) {
            return Optional.empty();
        }
        Matcher matcher = DETAIL_PATH.matcher(path);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    static String canonicalDetailUrl(String id) {
        return CANONICAL_ORIGIN + "/xunqin/" + id + ".html";
    }

    static String enrich(URI source, String pageContent) {
        if (detailId(source).isEmpty() || pageContent == null || pageContent.isBlank()) {
            return pageContent;
        }
        try {
            Document page = Jsoup.parse(pageContent, source.toString());
            String title = title(page);
            String description = description(page);
            String coverImage = coverImage(page, source);
            List<String> galleryImages = galleryImages(page, source);

            Document clean = Jsoup.parse("<!doctype html><html><head></head><body></body></html>");
            clean.setBaseUri(source.toString());
            if (hasText(title)) {
                clean.head().appendElement("title").text(title);
            }
            if (hasText(coverImage)) {
                clean.head().appendElement("meta")
                    .attr("property", "og:image")
                    .attr("content", coverImage);
            }
            Element section = clean.body().appendElement("section")
                .attr("data-homeward-source", "xunqinw-detail");
            Element table = section.appendElement("table");
            appendRow(table, "标题", title);
            for (Map.Entry<String, String> field : detailFields(page).entrySet()) {
                appendRow(table, field.getKey(), field.getValue());
            }
            appendRow(table, "详细描述", description);
            appendRow(table, "来源名称", SOURCE_NAME);
            if (!galleryImages.isEmpty()) {
                Element gallery = section.appendElement("div").addClass("picList");
                for (String imageUrl : galleryImages) {
                    gallery.appendElement("img").attr("src", imageUrl);
                }
            }
            return clean.outerHtml();
        } catch (Exception ignored) {
            return pageContent;
        }
    }

    private static String title(Document page) {
        Element heading = page.selectFirst("h1.traceTitle");
        if (heading != null && hasText(heading.text())) {
            return heading.text().trim();
        }
        String title = page.title();
        return hasText(title) ? title.split("\\s+[-_|—]\\s+", 2)[0].trim() : null;
    }

    private static Map<String, String> detailFields(Document page) {
        var fields = new LinkedHashMap<String, String>();
        for (Element row : page.select(".topmes .mesbox p.mes")) {
            Element labelElement = row.selectFirst(".mestit");
            Element valueElement = row.selectFirst(".mesdetail");
            if (labelElement == null || valueElement == null) {
                continue;
            }
            String label = FIELD_LABELS.get(normalizeLabel(labelElement.text()));
            String value = valueElement.text().replace('\u00a0', ' ').trim();
            if (label != null && hasText(value)) {
                fields.putIfAbsent(label, value);
            }
        }
        return fields;
    }

    private static String description(Document page) {
        Element detail = page.selectFirst(".botmes .missdetail");
        if (detail != null && hasText(detail.text())) {
            return detail.text().trim();
        }
        Element body = page.selectFirst(".botmes");
        if (body == null || !hasText(body.text())) {
            return null;
        }
        String text = body.text().trim();
        return text.startsWith("失踪经过：") ? text.substring("失踪经过：".length()).trim() : text;
    }

    private static String coverImage(Document page, URI source) {
        Element image = page.selectFirst(".topmes img.itemimg");
        if (image == null) {
            return null;
        }
        String raw = firstNonBlank(image.attr("data-original"), image.attr("data-src"),
            image.attr("src"));
        String resolved = PageImageExtractor.resolve(raw, image, source.toString());
        if (resolved == null || isDefaultImage(resolved)) {
            return null;
        }
        return resolved;
    }

    private static List<String> galleryImages(Document page, URI source) {
        var images = new java.util.ArrayList<String>();
        for (Element image : page.select(".picList img")) {
            String raw = firstNonBlank(image.attr("data-original"), image.attr("data-src"),
                image.attr("src"));
            String resolved = PageImageExtractor.resolve(raw, image, source.toString());
            if (resolved == null || isDefaultImage(resolved) || isDecorativeImage(image, resolved)) {
                continue;
            }
            if (!images.contains(resolved)) {
                images.add(resolved);
            }
        }
        return images;
    }

    private static boolean isDefaultImage(String url) {
        try {
            String path = URI.create(url).getPath();
            return path != null && path.toLowerCase(Locale.ROOT).endsWith(DEFAULT_IMAGE_PATH);
        } catch (IllegalArgumentException ignored) {
            return true;
        }
    }

    private static boolean isDecorativeImage(Element image, String url) {
        String hint = image.className() + " " + image.id() + " " + image.attr("alt") + " "
            + image.attr("src");
        if (DECORATIVE_IMAGE_HINT.matcher(hint).find()) {
            return true;
        }
        try {
            String path = URI.create(url).getPath();
            String target = path == null ? url : path;
            return DECORATIVE_IMAGE_URL.matcher(target).find();
        } catch (IllegalArgumentException ignored) {
            return true;
        }
    }

    private static void appendRow(Element table, String label, String value) {
        if (!hasText(value)) {
            return;
        }
        Element row = table.appendElement("tr");
        row.appendElement("th").text(label);
        row.appendElement("td").text(value);
    }

    private static Map<String, String> fieldLabels() {
        var labels = new LinkedHashMap<String, String>();
        for (String label : List.of("姓名", "性别", "年龄", "身高", "失踪日期", "籍贯", "失踪地点",
            "出生日期", "联系人", "联系电话")) {
            labels.put(normalizeLabel(label), label);
        }
        return Map.copyOf(labels);
    }

    private static String normalizeLabel(String label) {
        if (label == null) {
            return "";
        }
        return label.replaceAll("[\\s:：()（）]", "").toLowerCase(Locale.ROOT);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
