package site.muyin.homeward.model;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AutoImportStatusVO {

    private boolean enabled;

    private int intervalMinutes;

    private int maxPerRun;

    private boolean autoPublish;

    private boolean running;

    private AutoImportRunSummary lastRun;

    private Instant nextRunAt;
}
