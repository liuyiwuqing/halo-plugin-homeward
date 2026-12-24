package site.muyin.homeward.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AutoImportRunSummary {

    private String trigger;

    private Instant startedAt;

    private Instant finishedAt;

    private int imported;

    private int markedFound;

    private int failed;

    @Builder.Default
    private List<String> errors = new ArrayList<>();
}
