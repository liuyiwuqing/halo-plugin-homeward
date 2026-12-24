package site.muyin.homeward.mcp;

import run.halo.app.extension.ListResult;
import site.muyin.homeward.model.ClueReportVO;
import site.muyin.homeward.model.DashboardStats;
import site.muyin.homeward.model.MissingPersonCaseVO;
import site.muyin.homeward.scheme.CaseApplication;
import site.muyin.homeward.scheme.ClueReport;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** 明确的输出白名单，不序列化 Extension metadata 与内部字段。 */
final class McpViews {
    private McpViews() {
    }

    static Map<String, Object> values(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            if (value != null) result.put((String) pairs[i], value instanceof Enum<?> e ? e.name() : value);
        }
        return result;
    }

    static <T, V> Map<String, Object> page(ListResult<T> page, Function<T, V> mapper) {
        var items = page.getItems().stream().map(mapper).toList();
        return values("page", page.getPage(), "size", page.getSize(), "total", page.getTotal(),
                "hasNext", page.hasNext(), "hasPrevious", page.hasPrevious(), "items", items);
    }

    static Map<String, Object> caseVO(MissingPersonCaseVO c) {
        return values("name", c.getName(), "slug", c.getSlug(), "title", c.getTitle(),
                "personName", c.getPersonName(), "gender", c.getGender(), "birthDate", c.getBirthDate(),
                "missingDate", c.getMissingDate(), "missingAge", c.getMissingAge(),
                "currentAge", c.getCurrentAge(), "missingLocation", c.getMissingLocation(),
                "hometown", c.getHometown(), "coverImage", c.getCoverImage(), "gallery", c.getGallery(),
                "physicalFeatures", c.getPhysicalFeatures(), "description", c.getDescription(),
                "contactName", c.getContactName(), "contactPhone", c.getContactPhone(),
                "sourceName", c.getSourceName(), "sourceUrl", c.getSourceUrl(), "status", c.getStatus(),
                "priority", c.getPriority(), "publishedAt", c.getPublishedAt(), "foundAt", c.getFoundAt(),
                "createdAt", c.getCreatedAt(), "updatedAt", c.getUpdatedAt());
    }

    static Map<String, Object> application(CaseApplication a) {
        var spec = a.getSpec();
        return values("name", a.getMetadata() == null ? null : a.getMetadata().getName(),
                "personName", spec.getPersonName(), "missingDate", spec.getMissingDate(),
                "missingLocation", spec.getMissingLocation(), "description", spec.getDescription(),
                "applicantName", spec.getApplicantName(), "relationship", spec.getRelationship(),
                "contact", spec.getContact(), "sourceUrl", spec.getSourceUrl(), "status", spec.getStatus(),
                "consentAt", spec.getConsentAt(), "submittedAt", spec.getSubmittedAt(),
                "updatedAt", spec.getUpdatedAt(), "handler", spec.getHandler(),
                "reviewNote", spec.getReviewNote(), "draftName", spec.getDraftName());
    }

    static Map<String, Object> processingRecord(ClueReport.ProcessingRecord r) {
        return values("handler", r.getHandler(), "processNote", r.getProcessNote(),
                "processedAt", r.getProcessedAt(), "legacy", r.isLegacy());
    }

    static Map<String, Object> clueVO(ClueReportVO c) {
        return values("name", c.getName(), "caseName", c.getCaseName(), "caseSlug", c.getCaseSlug(),
                "caseTitle", c.getCaseTitle(), "submitterName", c.getSubmitterName(), "contact", c.getContact(),
                "content", c.getContent(), "location", c.getLocation(), "ipHash", c.getIpHash(),
                "userAgent", c.getUserAgent(), "status", c.getStatus(), "handler", c.getHandler(),
                "processNote", c.getProcessNote(), "submittedAt", c.getSubmittedAt(),
                "updatedAt", c.getUpdatedAt(), "processingHistory", c.getProcessingHistory() == null ? null
                        : c.getProcessingHistory().stream().map(McpViews::processingRecord).toList());
    }

    static Map<String, Object> stats(DashboardStats s) {
        return values("totalCases", s.getTotalCases(), "publishedCases", s.getPublishedCases(),
                "foundCases", s.getFoundCases(), "pendingClues", s.getPendingClues());
    }
}
