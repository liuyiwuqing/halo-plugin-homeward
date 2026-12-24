package site.muyin.homeward.schedule;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import site.muyin.homeward.importer.XunqinwAutoImportService;

/**
 * 寻亲网自动导入调度器。
 *
 * <p>调度方法直接返回 {@link Mono}，方法体只做 {@link Mono#defer}，避免 Spring 注册定时任务时
 * 提前触碰扩展资源。是否到期、设置读取与互斥都在订阅阶段由服务内部处理。</p>
 */
@Component
@RequiredArgsConstructor
public class HomewardAutoImportScheduler {

    private final XunqinwAutoImportService autoImportService;

    @Scheduled(fixedDelay = 60_000L, initialDelay = 60_000L)
    public Mono<Void> autoImportTick() {
        return Mono.defer(() -> autoImportService.runScheduledIfDue());
    }
}
