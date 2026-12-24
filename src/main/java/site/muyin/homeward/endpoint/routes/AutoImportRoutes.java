package site.muyin.homeward.endpoint.routes;

import lombok.RequiredArgsConstructor;
import org.springdoc.webflux.core.fn.SpringdocRouteBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import site.muyin.homeward.importer.XunqinwAutoImportService;
import site.muyin.homeward.model.AutoImportRunSummary;
import site.muyin.homeward.model.AutoImportStatusVO;

import static org.springdoc.core.fn.builders.apiresponse.Builder.responseBuilder;
import static site.muyin.homeward.endpoint.HomewardConsoleEndpoint.CONSOLE_TAG;

@Component
@RequiredArgsConstructor
public class AutoImportRoutes {

    private final XunqinwAutoImportService autoImportService;

    public RouterFunction<ServerResponse> consoleRoutes() {
        return SpringdocRouteBuilder.route()
            .GET("/status", this::status, builder -> builder
                .operationId("homeward-auto-import-status")
                .description("寻亲网自动导入状态")
                .tag(CONSOLE_TAG)
                .response(responseBuilder().implementation(AutoImportStatusVO.class)))
            .POST("/run", this::run, builder -> builder
                .operationId("homeward-auto-import-run")
                .description("立即执行寻亲网自动导入")
                .tag(CONSOLE_TAG)
                .response(responseBuilder().implementation(AutoImportRunSummary.class)))
            .build();
    }

    private Mono<ServerResponse> status(ServerRequest request) {
        return autoImportService.status()
            .flatMap(result -> ServerResponse.ok().bodyValue(result));
    }

    private Mono<ServerResponse> run(ServerRequest request) {
        return autoImportService.runManual()
            .flatMap(result -> ServerResponse.ok().bodyValue(result));
    }
}
