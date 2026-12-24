package site.muyin.homeward.mcp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListResult;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.mcpserver.api.McpToolResult;
import site.muyin.homeward.enums.CaseStatus;
import site.muyin.homeward.enums.ClueStatus;
import site.muyin.homeward.model.ClueReportVO;
import site.muyin.homeward.model.MissingPersonCaseVO;
import site.muyin.homeward.scheme.CaseApplication;
import site.muyin.homeward.scheme.MissingPersonCase;
import site.muyin.homeward.service.CaseApplicationService;
import site.muyin.homeward.service.ClueReportService;
import site.muyin.homeward.service.MissingPersonCaseService;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HomewardMcpToolProviderTest {
    private MissingPersonCaseService cases;
    private CaseApplicationService applications;
    private ClueReportService clues;
    private List<McpToolDefinition> tools;

    @BeforeEach
    void setup() {
        cases = mock(MissingPersonCaseService.class);
        applications = mock(CaseApplicationService.class);
        clues = mock(ClueReportService.class);
        tools = new HomewardMcpToolProvider(new McpToolSupport(), cases, applications, clues)
                .tools().collectList().block();
    }

    private McpToolDefinition tool(String name) {
        return tools.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    private McpToolResult invoke(String name, Map<String, Object> args) {
        return tool(name).handler().execute(new McpToolInvocation(name, args)).block();
    }

    private static void assertError(McpToolResult result, String code) {
        assertTrue(result.error());
        assertEquals(code, ((Map<?, ?>) result.structuredContent().get("error")).get("code"));
    }

    @Test
    void registersAllToolsAndReadOnlyFlags() {
        assertEquals(13, tools.size());
        var readOnly = tools.stream().filter(t -> t.annotations().readOnlyHint())
                .map(McpToolDefinition::name).toList();
        assertEquals(List.of("list_homeward_cases", "get_homeward_case", "list_homeward_applications",
                "list_homeward_clues", "get_homeward_clue", "get_homeward_stats"), readOnly);
    }

    @Test
    void invalidArgumentsReturnStructuredError() {
        assertError(invoke("get_homeward_case", Map.of()), "INVALID_ARGUMENT");
        assertError(invoke("list_homeward_cases", Map.of("status", "UNKNOWN")), "INVALID_ARGUMENT");
        assertError(invoke("create_homeward_case", Map.of("title", "x")), "INVALID_ARGUMENT");
        assertError(invoke("review_homeward_application", Map.of("name", "a", "action", "yes")), "INVALID_ARGUMENT");
        verifyNoInteractions(cases, applications);
    }

    @Test
    void getCaseProjectsWhitelistedFields() {
        var vo = new MissingPersonCaseVO();
        vo.setName("homeward-case-a");
        vo.setSlug("a");
        vo.setStatus(CaseStatus.PUBLISHED);
        when(cases.getForConsole("homeward-case-a")).thenReturn(Mono.just(vo));
        var result = invoke("get_homeward_case", Map.of("name", "homeward-case-a"));
        assertFalse(result.error());
        assertEquals("a", result.structuredContent().get("slug"));
        assertEquals("PUBLISHED", result.structuredContent().get("status"));
        // 仅输出白名单字段，不泄漏 metadata 或未设置字段
        assertFalse(result.structuredContent().containsKey("metadata"));
        assertFalse(result.structuredContent().containsKey("personName"));
        assertEquals(Set.of("name", "slug", "status"), result.structuredContent().keySet());
    }

    @Test
    void listCasesPassesFilters() {
        ListResult<MissingPersonCaseVO> page = new ListResult<>(1, 20, 0L, List.<MissingPersonCaseVO>of());
        when(cases.listForConsole(any())).thenReturn(Mono.just(page));
        var result = invoke("list_homeward_cases", Map.of("status", "PUBLISHED", "keyword", "张"));
        assertFalse(result.error());
        verify(cases).listForConsole(argThat(q -> "PUBLISHED".equals(q.getStatus())
                && "张".equals(q.getKeyword())));
    }

    @Test
    void createCaseValidatesAndDelegates() {
        when(cases.create(any())).thenAnswer(inv -> {
            var item = (MissingPersonCase) inv.getArgument(0);
            var vo = MissingPersonCaseVO.from(item);
            vo.setName("homeward-case-x");
            return Mono.just(vo);
        });
        var result = invoke("create_homeward_case", Map.of("personName", "张三", "missingLocation", "北京",
                "gallery", List.of("https://img/a.png")));
        assertFalse(result.error());
        verify(cases).create(argThat(item -> "张三".equals(item.getSpec().getPersonName())
                && "北京".equals(item.getSpec().getMissingLocation())
                && item.getSpec().getGallery().equals(List.of("https://img/a.png"))));
    }

    @Test
    void reviewApplicationDelegates() {
        var application = new CaseApplication();
        application.setSpec(new CaseApplication.Spec());
        application.getSpec().setPersonName("李四");
        application.getSpec().setStatus(CaseApplication.Status.ACCEPTED);
        when(applications.review("app1", true, "ok", "mcp")).thenReturn(Mono.just(application));
        var result = invoke("review_homeward_application", Map.of("name", "app1", "action", "accept", "note", "ok"));
        assertFalse(result.error());
        assertEquals("ACCEPTED", result.structuredContent().get("status"));
        verify(applications).review("app1", true, "ok", "mcp");
    }

    @Test
    void listApplicationsClampsSize() {
        assertError(invoke("list_homeward_applications", Map.of("size", 60)), "INVALID_ARGUMENT");
        verifyNoInteractions(applications);
    }

    @Test
    void updateClueStatusDelegates() {
        var vo = new ClueReportVO();
        vo.setName("clue1");
        vo.setStatus(ClueStatus.CONTACTED);
        when(clues.updateStatus(eq("clue1"), any(), eq("mcp"))).thenReturn(Mono.just(vo));
        var result = invoke("update_homeward_clue_status", Map.of("name", "clue1", "status", "CONTACTED",
                "processNote", "已联系"));
        assertFalse(result.error());
        assertEquals("CONTACTED", result.structuredContent().get("status"));
        verify(clues).updateStatus(eq("clue1"), argThat(req -> req.getStatus() == ClueStatus.CONTACTED
                && "已联系".equals(req.getProcessNote())), eq("mcp"));
    }

    @Test
    void statsCombineCounts() {
        when(cases.countAll()).thenReturn(Mono.just(10L));
        when(cases.countByStatus(CaseStatus.PUBLISHED)).thenReturn(Mono.just(6L));
        when(cases.countByStatus(CaseStatus.FOUND)).thenReturn(Mono.just(3L));
        when(clues.countByStatus(ClueStatus.PENDING)).thenReturn(Mono.just(2L));
        var result = invoke("get_homeward_stats", Map.of());
        assertFalse(result.error());
        assertEquals(10, ((Number) result.structuredContent().get("totalCases")).intValue());
        assertEquals(2, ((Number) result.structuredContent().get("pendingClues")).intValue());
    }

    @Test
    void errorsDoNotLeakExceptionMessage() {
        when(cases.getForConsole("c1")).thenReturn(Mono.error(new IllegalStateException("secret=token")));
        var result = invoke("get_homeward_case", Map.of("name", "c1"));
        assertError(result, "INTERNAL");
        assertFalse(result.structuredContent().toString().contains("secret=token"));
    }
}
