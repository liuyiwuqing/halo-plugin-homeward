package site.muyin.homeward.mcp;

import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolProvider;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.enums.ClueStatus;
import site.muyin.homeward.model.ClueStatusUpdateRequest;
import site.muyin.homeward.query.ClueReportQuery;
import site.muyin.homeward.query.MissingPersonCaseQuery;
import site.muyin.homeward.scheme.CaseApplication;
import site.muyin.homeward.scheme.MissingPersonCase;
import site.muyin.homeward.service.CaseApplicationService;
import site.muyin.homeward.service.ClueReportService;
import site.muyin.homeward.service.MissingPersonCaseService;

import java.util.List;
import java.util.Map;

import static site.muyin.homeward.mcp.McpSchemas.*;

public final class HomewardMcpToolProvider implements McpToolProvider {
    private static final String OPERATOR = "mcp";

    private final McpToolSupport support;
    private final MissingPersonCaseService cases;
    private final CaseApplicationService applications;
    private final ClueReportService clues;

    HomewardMcpToolProvider(McpToolSupport support, MissingPersonCaseService cases,
                            CaseApplicationService applications, ClueReportService clues) {
        this.support = support;
        this.cases = cases;
        this.applications = applications;
        this.clues = clues;
    }

    @Override
    public Flux<McpToolDefinition> tools() {
        return Flux.just(
                support.tool("list_homeward_cases", "查询寻亲案例列表", "Page through search cases (console view). Filter by status (DRAFT/PUBLISHED/FOUND/ARCHIVED) or keyword across slug/title/personName/missingLocation. Read-only.",
                        true, true, paged(fields("status", choice(CaseStatus.values()), "keyword", optionalText(200))),
                        McpOutputs.pageOf(McpOutputs.caseVO()), args -> {
                            MultiValueMap<String, String> params = McpToolSupport.queryArgs(args);
                            return cases.listForConsole(new MissingPersonCaseQuery(exchange(params)))
                                    .map(page -> McpViews.page(page, McpViews::caseVO));
                        }),
                support.tool("get_homeward_case", "查询寻亲案例详情", "Get a search case by its Extension name (e.g. homeward-case-xxx). Read-only.",
                        true, true, object(fields("name", text(128)), "name"), McpOutputs.caseVO(),
                        args -> McpToolSupport.required(cases.getForConsole((String) args.get("name")))
                                .map(McpViews::caseVO)),
                support.tool("create_homeward_case", "创建寻亲案例", "Create a search case draft. personName is required; slug is generated when omitted; status defaults to DRAFT. Times use ISO-8601 instant text. Not idempotent.",
                        false, false, object(fields("slug", optionalText(120), "title", optionalText(120),
                                "personName", text(80), "gender", optionalText(20), "birthDate", optionalText(40),
                                "missingDate", optionalText(40), "missingAge", integer(0, 150),
                                "currentAge", integer(0, 150), "missingLocation", optionalText(200),
                                "hometown", optionalText(200), "coverImage", optionalText(1000),
                                "gallery", stringArray(50), "physicalFeatures", optionalText(1000),
                                "description", optionalText(4000), "contactName", optionalText(80),
                                "contactPhone", optionalText(80), "sourceName", optionalText(120),
                                "sourceUrl", optionalText(1000), "status", choice(CaseStatus.values()),
                                "priority", integer(-10000, 10000)), "personName"),
                        McpOutputs.caseVO(), args -> {
                            MissingPersonCase item = new MissingPersonCase();
                            applyCaseFields(item.getSpec(), args, true);
                            return cases.create(item).map(McpViews::caseVO);
                        }),
                support.tool("update_homeward_case", "更新寻亲案例", "Update a search case by name. All case fields are replaced; omitted fields are cleared except personName/slug which are required by the service. status defaults to current status when omitted. Idempotent for the same input.",
                        false, true, object(fields("name", text(128), "slug", optionalText(120),
                                "title", optionalText(120), "personName", text(80), "gender", optionalText(20),
                                "birthDate", optionalText(40), "missingDate", optionalText(40),
                                "missingAge", integer(0, 150), "currentAge", integer(0, 150),
                                "missingLocation", optionalText(200), "hometown", optionalText(200),
                                "coverImage", optionalText(1000), "gallery", stringArray(50),
                                "physicalFeatures", optionalText(1000), "description", optionalText(4000),
                                "contactName", optionalText(80), "contactPhone", optionalText(80),
                                "sourceName", optionalText(120), "sourceUrl", optionalText(1000),
                                "status", choice(CaseStatus.values()), "priority", integer(-10000, 10000)),
                                "name", "personName"),
                        McpOutputs.caseVO(), args -> {
                            String name = (String) args.get("name");
                            return cases.getForConsole(name).flatMap(current -> {
                                // 以现有案例为底，仅覆盖请求中提供的字段，避免省略字段被清空
                                var item = new MissingPersonCase();
                                item.setMetadata(new run.halo.app.extension.Metadata());
                                item.getMetadata().setName(name);
                                var spec = item.getSpec();
                                spec.setSlug(current.getSlug());
                                spec.setTitle(current.getTitle());
                                spec.setPersonName(current.getPersonName());
                                spec.setGender(current.getGender());
                                spec.setBirthDate(current.getBirthDate());
                                spec.setMissingDate(current.getMissingDate());
                                spec.setMissingAge(current.getMissingAge());
                                spec.setCurrentAge(current.getCurrentAge());
                                spec.setMissingLocation(current.getMissingLocation());
                                spec.setHometown(current.getHometown());
                                spec.setCoverImage(current.getCoverImage());
                                spec.setGallery(current.getGallery());
                                spec.setPhysicalFeatures(current.getPhysicalFeatures());
                                spec.setDescription(current.getDescription());
                                spec.setContactName(current.getContactName());
                                spec.setContactPhone(current.getContactPhone());
                                spec.setSourceName(current.getSourceName());
                                spec.setSourceUrl(current.getSourceUrl());
                                spec.setStatus(current.getStatus());
                                spec.setPriority(current.getPriority());
                                applyCaseFields(spec, args, false);
                                return cases.update(item).map(McpViews::caseVO);
                            });
                        }),
                support.tool("update_homeward_case_status", "切换寻亲案例状态", "Change a search case status: DRAFT/PUBLISHED/FOUND/ARCHIVED. Idempotent for the same status.",
                        false, true, object(fields("name", text(128), "status", choice(CaseStatus.values())),
                                "name", "status"),
                        McpOutputs.caseVO(),
                        args -> cases.updateStatus((String) args.get("name"),
                                CaseStatus.valueOf((String) args.get("status"))).map(McpViews::caseVO)),
                support.tool("delete_homeward_case", "删除寻亲案例", "Delete a search case by name. Not idempotent; a missing case returns NOT_FOUND.",
                        false, false, object(fields("name", text(128)), "name"), McpOutputs.caseVO(),
                        args -> McpToolSupport.required(cases.delete((String) args.get("name")))
                                .map(McpViews::caseVO)),
                support.tool("list_homeward_applications", "查询寻亲申请列表", "Page through visitor case applications. Filter by status (PENDING/CONVERTING/ACCEPTED/REJECTED). Page size 1-50. Read-only.",
                        true, true, paged(fields("status", choice(CaseApplication.Status.values()))),
                        McpOutputs.pageOf(McpOutputs.application()), args -> {
                            int page = ((Number) args.getOrDefault("page", 1)).intValue();
                            int size = ((Number) args.getOrDefault("size", 20)).intValue();
                            if (size > 50) return Mono.error(invalid("size must be <= 50"));
                            return applications.list(page, size, (String) args.get("status"))
                                    .map(p -> McpViews.page(p, McpViews::application));
                        }),
                support.tool("review_homeward_application", "审核寻亲申请", "Accept or reject a visitor application. action=accept creates a DRAFT case and links it; action=reject marks it rejected. Optional note <=2000 chars. Not idempotent; re-read before retrying.",
                        false, false, object(fields("name", text(128), "action", choice("accept", "reject"),
                                "note", optionalText(2000)), "name", "action"),
                        McpOutputs.application(), args -> {
                            boolean accept = "accept".equals(args.get("action"));
                            return applications.review((String) args.get("name"), accept,
                                    (String) args.get("note"), OPERATOR).map(McpViews::application);
                        }),
                support.tool("list_homeward_clues", "查询线索列表", "Page through visitor clue reports. Filter by caseSlug, status (PENDING/CONTACTED/INVALID/RESOLVED) or keyword. Read-only.",
                        true, true, paged(fields("caseSlug", optionalText(128),
                                "status", choice(ClueStatus.values()), "keyword", optionalText(200))),
                        McpOutputs.pageOf(McpOutputs.clueVO()), args -> {
                            MultiValueMap<String, String> params = McpToolSupport.queryArgs(args);
                            return clues.listForConsole(new ClueReportQuery(exchange(params)))
                                    .map(page -> McpViews.page(page, McpViews::clueVO));
                        }),
                support.tool("get_homeward_clue", "查询线索详情", "Get a clue report by its Extension name. Read-only.",
                        true, true, object(fields("name", text(128)), "name"), McpOutputs.clueVO(),
                        args -> McpToolSupport.required(clues.getForConsole((String) args.get("name")))
                                .map(McpViews::clueVO)),
                support.tool("update_homeward_clue_status", "更新线索处理状态", "Change a clue status (PENDING/CONTACTED/INVALID/RESOLVED) with an optional note <=2000 chars. handler is fixed to 'mcp'. Not idempotent; re-read before retrying.",
                        false, false, object(fields("name", text(128), "status", choice(ClueStatus.values()),
                                "processNote", optionalText(2000)), "name", "status"),
                        McpOutputs.clueVO(), args -> {
                            var request = new ClueStatusUpdateRequest();
                            request.setStatus(ClueStatus.valueOf((String) args.get("status")));
                            request.setProcessNote((String) args.get("processNote"));
                            return clues.updateStatus((String) args.get("name"), request, OPERATOR)
                                    .map(McpViews::clueVO);
                        }),
                support.tool("delete_homeward_clue", "删除线索", "Delete a clue report by name. Not idempotent; a missing clue returns NOT_FOUND.",
                        false, false, object(fields("name", text(128)), "name"), McpOutputs.clueVO(),
                        args -> McpToolSupport.required(clues.delete((String) args.get("name")))
                                .map(McpViews::clueVO)),
                support.tool("get_homeward_stats", "查询归航寻亲统计", "Get case and clue totals (totalCases, publishedCases, foundCases, pendingClues). Read-only.",
                        true, true, object(fields()), McpOutputs.stats(),
                        args -> Mono.zip(cases.countAll(), cases.countByStatus(CaseStatus.PUBLISHED),
                                cases.countByStatus(CaseStatus.FOUND), clues.countByStatus(ClueStatus.PENDING))
                                .map(t -> site.muyin.homeward.model.DashboardStats.builder()
                                        .totalCases(t.getT1()).publishedCases(t.getT2())
                                        .foundCases(t.getT3()).pendingClues(t.getT4()).build())
                                .map(McpViews::stats))
        );
    }

    @SuppressWarnings("unchecked")
    private static void applyCaseFields(MissingPersonCase.Spec spec, Map<String, Object> args, boolean create) {
        if (args.get("slug") instanceof String s) spec.setSlug(s);
        if (args.get("title") instanceof String s) spec.setTitle(s);
        if (args.get("personName") instanceof String s) spec.setPersonName(s);
        if (create || args.containsKey("gender")) spec.setGender((String) args.get("gender"));
        if (create || args.containsKey("birthDate")) spec.setBirthDate((String) args.get("birthDate"));
        if (create || args.containsKey("missingDate")) spec.setMissingDate((String) args.get("missingDate"));
        if (args.get("missingAge") instanceof Number n) spec.setMissingAge(n.intValue());
        if (args.get("currentAge") instanceof Number n) spec.setCurrentAge(n.intValue());
        if (create || args.containsKey("missingLocation")) spec.setMissingLocation((String) args.get("missingLocation"));
        if (create || args.containsKey("hometown")) spec.setHometown((String) args.get("hometown"));
        if (create || args.containsKey("coverImage")) spec.setCoverImage((String) args.get("coverImage"));
        if (args.get("gallery") instanceof List<?> l) spec.setGallery((List<String>) l);
        if (create || args.containsKey("physicalFeatures")) spec.setPhysicalFeatures((String) args.get("physicalFeatures"));
        if (create || args.containsKey("description")) spec.setDescription((String) args.get("description"));
        if (create || args.containsKey("contactName")) spec.setContactName((String) args.get("contactName"));
        if (create || args.containsKey("contactPhone")) spec.setContactPhone((String) args.get("contactPhone"));
        if (create || args.containsKey("sourceName")) spec.setSourceName((String) args.get("sourceName"));
        if (create || args.containsKey("sourceUrl")) spec.setSourceUrl((String) args.get("sourceUrl"));
        if (args.get("status") instanceof String s) spec.setStatus(CaseStatus.valueOf(s));
        if (args.get("priority") instanceof Number n) spec.setPriority(n.intValue());
    }

    private static ServerWebExchange exchange(MultiValueMap<String, String> params) {
        return new ReadOnlyQueryExchange(params);
    }
}
