package site.muyin.homeward.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import site.muyin.homeward.model.AiOrganizeRequest;
import site.muyin.homeward.model.AiOrganizeResponse;

class PublicAiAssistServiceTest {

    private final HomewardAiAssistService aiAssist = mock(HomewardAiAssistService.class);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-24T00:00:00Z"));

    private final PublicAiAssistService service = new PublicAiAssistService(aiAssist, clock);

    @BeforeEach
    void defaultStubs() {
        when(aiAssist.isAvailable()).thenReturn(Mono.just(true));
        when(aiAssist.organize(any())).thenReturn(Mono.just(
            AiOrganizeResponse.builder().text("整理后的说明").modelName("default").build()));
    }

    @Test
    void organizeValidatesThenDelegatesToAiService() {
        var request = validRequest();

        var response = service.organize(request, "192.0.2.1").block(Duration.ofSeconds(1));

        assertThat(response).isNotNull();
        assertThat(response.getText()).isEqualTo("整理后的说明");
        verify(aiAssist).organize(request);
    }

    @Test
    void invalidRequestsAreBadRequestsBeforeRateLimitAndAiCheck() {
        var nullRequest = service.organize(null, "192.0.2.1");
        assertRejected(nullRequest, HttpStatus.BAD_REQUEST, "请求内容不能为空");

        var cases = new java.util.ArrayList<Object[]>();
        var request = validRequest();
        request.setKind("other");
        cases.add(new Object[]{request, "整理类型"});
        request = validRequest();
        request.setContent("太短的内容");
        cases.add(new Object[]{request, "至少 10 个字"});
        request = validRequest();
        request.setContent("字".repeat(2001));
        cases.add(new Object[]{request, "不能超过 2000 个字"});
        request = validRequest();
        request.setPersonName("人".repeat(81));
        cases.add(new Object[]{request, "寻亲人员姓名"});
        request = validRequest();
        request.setMissingDate("日".repeat(41));
        cases.add(new Object[]{request, "失踪时间"});
        request = validRequest();
        request.setMissingLocation("地".repeat(201));
        cases.add(new Object[]{request, "失踪地点"});
        request = validRequest();
        request.setSubmitterRole("角".repeat(41));
        cases.add(new Object[]{request, "提交人身份"});
        for (Object[] item : cases) {
            assertRejected(service.organize((AiOrganizeRequest) item[0], "192.0.2.1"),
                HttpStatus.BAD_REQUEST, (String) item[1]);
        }
        verify(aiAssist, never()).organize(any());
        verify(aiAssist, never()).isAvailable();
    }

    @Test
    void rateLimitAllowsTenRequestsPerTenMinutesPerIp() {
        for (int i = 0; i < 10; i++) {
            assertThat(service.organize(validRequest(), "192.0.2.1").block(Duration.ofSeconds(1)))
                .isNotNull();
        }
        assertRejected(service.organize(validRequest(), "192.0.2.1"), HttpStatus.TOO_MANY_REQUESTS,
            "AI 整理请求太频繁，请稍后再试");
        assertThat(service.organize(validRequest(), "192.0.2.2").block(Duration.ofSeconds(1)))
            .isNotNull();

        clock.advance(Duration.ofMinutes(10));
        assertThat(service.organize(validRequest(), "192.0.2.1").block(Duration.ofSeconds(1)))
            .isNotNull();
    }

    @Test
    void unavailableAiReturns503WithoutConsumingAiCall() {
        when(aiAssist.isAvailable()).thenReturn(Mono.just(false));

        assertRejected(service.organize(validRequest(), "192.0.2.1"), HttpStatus.SERVICE_UNAVAILABLE,
            "AI 功能已关闭或未配置可用的语言模型");
        verify(aiAssist, never()).organize(any());

        when(aiAssist.isAvailable()).thenReturn(Mono.error(new IllegalStateException("offline")));
        assertRejected(service.organize(validRequest(), "192.0.2.3"), HttpStatus.SERVICE_UNAVAILABLE,
            "AI 功能已关闭或未配置可用的语言模型");
    }

    @Test
    void keyMapIsCappedAtTenThousandKeys() {
        for (int i = 0; i < 10_000; i++) {
            service.organize(validRequest(), "10.0." + (i / 256) + "." + (i % 256))
                .block(Duration.ofSeconds(1));
        }
        assertThat(service.organize(validRequest(), "10.0.0.0").block(Duration.ofSeconds(1)))
            .isNotNull();
        assertRejected(service.organize(validRequest(), "10.99.99.99"),
            HttpStatus.TOO_MANY_REQUESTS, "AI 整理请求太频繁，请稍后再试");
    }

    private static void assertRejected(Mono<?> operation, HttpStatus status, String reasonPart) {
        assertThatThrownBy(() -> operation.block(Duration.ofSeconds(1)))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                assertThat(error.getStatusCode()).isEqualTo(status);
                assertThat(error.getReason()).contains(reasonPart);
            });
    }

    private static AiOrganizeRequest validRequest() {
        var request = new AiOrganizeRequest();
        request.setKind("clue");
        request.setPersonName("小安");
        request.setMissingDate("2017-05-01");
        request.setMissingLocation("南京站");
        request.setContent("我在南京站附近看到过一位相似的女孩，希望提供线索。");
        request.setSubmitterRole("目击者");
        return request;
    }

    private static final class MutableClock extends Clock {

        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(value -> value.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
