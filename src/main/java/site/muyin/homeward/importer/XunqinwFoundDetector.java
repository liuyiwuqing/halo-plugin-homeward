package site.muyin.homeward.importer;

import java.util.List;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Conservative keyword heuristic for "already found" hints on xunqinw.cn pages.
 *
 * <p>xunqinw.cn currently exposes no structured found status, so only explicit completion
 * phrases are treated as found; help-seeking phrases such as "希望能找到家人" are ignored.</p>
 */
final class XunqinwFoundDetector {

    static final List<String> KEYWORDS = List.of(
        "已找到", "已寻回", "已找回", "已回家", "已团圆", "已团聚", "已认亲",
        "寻亲成功", "成功寻回", "已经找到", "找到了家人", "找到家人了", "已结案");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private XunqinwFoundDetector() {
    }

    static boolean isFoundText(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String normalized = WHITESPACE.matcher(text).replaceAll("");
        for (String keyword : KEYWORDS) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    static boolean isFoundDetail(String html) {
        if (html == null || html.isBlank()) {
            return false;
        }
        Document document = Jsoup.parse(html);
        for (String selector : List.of("h1.traceTitle", ".botmes", "title",
            "meta[name=description]", "section[data-homeward-source=xunqinw-detail]")) {
            for (Element element : document.select(selector)) {
                String value = "meta".equalsIgnoreCase(element.tagName())
                    ? element.attr("content")
                    : element.text();
                if (isFoundText(value)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isFoundListing(String title, String label) {
        return isFoundText(title) || isFoundText(label);
    }
}
