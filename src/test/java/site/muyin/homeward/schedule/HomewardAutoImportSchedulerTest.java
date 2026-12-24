package site.muyin.homeward.schedule;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import reactor.core.publisher.Mono;
import site.muyin.homeward.importer.XunqinwAutoImportService;

class HomewardAutoImportSchedulerTest {

    @Configuration
    @EnableScheduling
    static class SchedulingConfig {
    }

    @Test
    void creatingScheduledTaskMustNotInvokeAutoImportUntilSubscribed() {
        var service = mock(XunqinwAutoImportService.class);
        when(service.runScheduledIfDue()).thenReturn(Mono.empty());

        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean("autoImportService", XunqinwAutoImportService.class,
                () -> service);
            context.registerBean("schedulingConfig", SchedulingConfig.class);
            context.registerBean(HomewardAutoImportScheduler.class,
                () -> new HomewardAutoImportScheduler(service));
            context.refresh();

            verify(service, never()).runScheduledIfDue();

            var scheduler = context.getBean(HomewardAutoImportScheduler.class);
            scheduler.autoImportTick().block(Duration.ofSeconds(1));
            verify(service, times(1)).runScheduledIfDue();
        }
    }
}
