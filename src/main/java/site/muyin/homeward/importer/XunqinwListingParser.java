package site.muyin.homeward.importer;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Parses the xunqinw.cn latest listing page into ordered, deduplicated detail references.
 */
final class XunqinwListingParser {

    private XunqinwListingParser() {
    }

    static List<XunqinwListItem> parse(String html) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        Document document = Jsoup.parse(html);
        var items = new ArrayList<XunqinwListItem>();
        Set<String> seen = new LinkedHashSet<>();
        for (Element card : document.select("div.hallitem")) {
            String id = null;
            for (Element link : card.select("a[href]")) {
                Optional<String> candidate = listingDetailId(link.attr("href"));
                if (candidate.isPresent()) {
                    id = candidate.get();
                    break;
                }
            }
            if (id == null || !seen.add(id)) {
                continue;
            }
            Element titleElement = card.selectFirst(".halltit");
            Element labelElement = card.selectFirst(".labell");
            String title = titleElement == null ? null : clean(titleElement.text());
            String label = labelElement == null ? null : clean(labelElement.text());
            items.add(new XunqinwListItem(id,
                XunqinwMissingPersonPageResolver.canonicalDetailUrl(id), title, label));
        }
        return items;
    }

    private static Optional<String> listingDetailId(String href) {
        if (href == null || href.isBlank()) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(href.trim());
            if (uri.getHost() != null) {
                return XunqinwMissingPersonPageResolver.detailId(uri);
            }
            String path = uri.getPath();
            if (path != null && !path.startsWith("/")) {
                path = "/" + path;
            }
            return XunqinwMissingPersonPageResolver.detailIdByPath(path);
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = value.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
