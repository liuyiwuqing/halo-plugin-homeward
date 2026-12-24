package site.muyin.homeward.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import site.muyin.homeward.service.CaseApplicationService;
import site.muyin.homeward.service.ClueReportService;
import site.muyin.homeward.service.MissingPersonCaseService;

/** API 只在 mcp-server 可用时由插件依赖类加载器提供。Provider 本身不能使用组件扫描。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")
public class HomewardMcpConfiguration {
    @Bean
    McpToolSupport homewardMcpToolSupport() {
        return new McpToolSupport();
    }

    @Bean
    HomewardMcpToolProvider homewardMcpToolProvider(McpToolSupport support, MissingPersonCaseService cases,
                                                    CaseApplicationService applications, ClueReportService clues) {
        return new HomewardMcpToolProvider(support, cases, applications, clues);
    }
}
