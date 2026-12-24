package site.muyin.homeward.endpoint.routes;

import static org.springdoc.core.fn.builders.apiresponse.Builder.responseBuilder;
import static org.springdoc.core.fn.builders.content.Builder.contentBuilder;
import static org.springdoc.core.fn.builders.parameter.Builder.parameterBuilder;
import static org.springdoc.core.fn.builders.requestbody.Builder.requestBodyBuilder;
import static org.springdoc.core.fn.builders.schema.Builder.schemaBuilder;
import static site.muyin.homeward.endpoint.HomewardConsoleEndpoint.CONSOLE_TAG;

import io.swagger.v3.oas.annotations.enums.ParameterIn;
import lombok.RequiredArgsConstructor;
import org.springdoc.webflux.core.fn.SpringdocRouteBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import site.muyin.homeward.ai.HomewardAiAssistService;
import site.muyin.homeward.ai.PublicAiAssistService;
import site.muyin.homeward.model.AiOrganizeRequest;
import site.muyin.homeward.model.AiOverviewBriefVO;
import site.muyin.homeward.model.ApplicationAiReviewVO;
import site.muyin.homeward.model.CaseAiReviewVO;
import site.muyin.homeward.model.ClueAiInsightVO;
import site.muyin.homeward.model.MissingPersonCaseVO;
import site.muyin.homeward.support.HomewardRequestSupport;

@Component
@RequiredArgsConstructor
public class AiRoutes {

    private final HomewardAiAssistService aiAssistService;

    private final PublicAiAssistService publicAiAssistService;

    public RouterFunction<ServerResponse> consoleRoutes() {
        return SpringdocRouteBuilder.route()
            .POST("/case-review", this::caseReview, builder -> builder
                .operationId("homeward-ai-case-review")
                .description("对寻亲案例草稿做确定性质检与 AI 润色建议，仅使用传入资料，不落库")
                .tag(CONSOLE_TAG)
                .requestBody(requestBodyBuilder().required(true)
                    .content(contentBuilder().mediaType(MediaType.APPLICATION_JSON_VALUE)
                        .schema(schemaBuilder().implementation(MissingPersonCaseVO.class))))
                .response(responseBuilder().implementation(CaseAiReviewVO.class)))
            .POST("/clues/{name}/analyze", this::analyzeClue, builder -> builder
                .operationId("homeward-ai-clue-analyze")
                .description("分析线索并写回摘要、标签、优先级与建议回复")
                .tag(CONSOLE_TAG)
                .parameter(parameterBuilder().name("name").in(ParameterIn.PATH).required(true)
                    .implementation(String.class))
                .response(responseBuilder().implementation(ClueAiInsightVO.class)))
            .POST("/applications/{name}/review", this::reviewApplication, builder -> builder
                .operationId("homeward-ai-application-review")
                .description("预审寻亲申请并写回摘要、标签、风险提示、疑似重复与建议备注")
                .tag(CONSOLE_TAG)
                .parameter(parameterBuilder().name("name").in(ParameterIn.PATH).required(true)
                    .implementation(String.class))
                .response(responseBuilder().implementation(ApplicationAiReviewVO.class)))
            .POST("/overview-brief", this::overviewBrief, builder -> builder
                .operationId("homeward-ai-overview-brief")
                .description("根据待办统计、待处理线索与待审核申请生成今日工作简报")
                .tag(CONSOLE_TAG)
                .response(responseBuilder().implementation(AiOverviewBriefVO.class)))
            .build();
    }

    public Mono<ServerResponse> organizeForPublic(ServerRequest request) {
        return request.bodyToMono(AiOrganizeRequest.class)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "请求内容不能为空")))
            .flatMap(body -> publicAiAssistService.organize(body,
                HomewardRequestSupport.clientIp(request)))
            .flatMap(response -> ServerResponse.ok().header("Cache-Control", "no-store")
                .bodyValue(response));
    }

    private Mono<ServerResponse> caseReview(ServerRequest request) {
        return request.bodyToMono(MissingPersonCaseVO.class)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "请求内容不能为空")))
            .flatMap(aiAssistService::reviewCase)
            .flatMap(response -> ServerResponse.ok().bodyValue(response));
    }

    private Mono<ServerResponse> analyzeClue(ServerRequest request) {
        return aiAssistService.analyzeClue(request.pathVariable("name"))
            .flatMap(response -> ServerResponse.ok().bodyValue(response));
    }

    private Mono<ServerResponse> reviewApplication(ServerRequest request) {
        return aiAssistService.reviewApplication(request.pathVariable("name"))
            .flatMap(response -> ServerResponse.ok().bodyValue(response));
    }

    private Mono<ServerResponse> overviewBrief(ServerRequest request) {
        return aiAssistService.overviewBrief()
            .flatMap(response -> ServerResponse.ok().bodyValue(response));
    }
}
