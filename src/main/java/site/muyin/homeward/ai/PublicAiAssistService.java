package site.muyin.homeward.ai;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import site.muyin.homeward.model.AiOrganizeRequest;
import site.muyin.homeward.model.AiOrganizeResponse;
import site.muyin.homeward.support.HomewardRequestSupport;

/**
 * 公开表单 AI 整理入口：参数校验 + 单实例内存限流，再委托统一 AI 服务。
 */
@Service
public class PublicAiAssistService {

    static final String RATE_LIMIT_SALT = "homeward-ai-assist";

    static final int MAX_REQUESTS_PER_WINDOW = 10;

    static final Duration WINDOW = Duration.ofMinutes(10);

    static final int MAX_KEYS = 10_000;

    private final HomewardAiAssistService aiAssistService;

    private final Clock clock;

    private final Map<String, Bucket> buckets = new HashMap<>();

    @Autowired
    public PublicAiAssistService(HomewardAiAssistService aiAssistService) {
        this(aiAssistService, Clock.systemUTC());
    }

    PublicAiAssistService(HomewardAiAssistService aiAssistService, Clock clock) {
        this.aiAssistService = aiAssistService;
        this.clock = clock;
    }

    public Mono<AiOrganizeResponse> organize(AiOrganizeRequest request, String clientIp) {
        return Mono.defer(() -> {
            HomewardAiAssistService.validateOrganizeRequest(request);
            accept(clientIp);
            Mono<Boolean> availableCheck = aiAssistService.isAvailable();
            if (availableCheck == null) {
                availableCheck = Mono.just(false);
            }
            return availableCheck
                .defaultIfEmpty(false)
                .onErrorReturn(false)
                .flatMap(available -> Boolean.TRUE.equals(available)
                    ? aiAssistService.organize(request)
                    : Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        HomewardAiAssistService.UNAVAILABLE_MESSAGE)));
        });
    }

    private void accept(String clientIp) {
        long bucketId = clock.instant().getEpochSecond() / WINDOW.toSeconds();
        String key = HomewardRequestSupport.sha256(
            clientIp == null || clientIp.isBlank() ? "unknown" : clientIp, RATE_LIMIT_SALT);
        synchronized (buckets) {
            buckets.entrySet().removeIf(entry -> entry.getValue().bucketId() != bucketId);
            Bucket previous = buckets.get(key);
            if (previous == null && buckets.size() >= MAX_KEYS) {
                throw tooManyRequests();
            }
            int count = previous == null ? 0 : previous.count();
            if (count >= MAX_REQUESTS_PER_WINDOW) {
                throw tooManyRequests();
            }
            buckets.put(key, new Bucket(bucketId, count + 1));
        }
    }

    private static ResponseStatusException tooManyRequests() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
            "AI 整理请求太频繁，请稍后再试");
    }

    private record Bucket(long bucketId, int count) {
    }
}
