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
public class AiOverviewBriefVO {

    private String brief;

    private String modelName;

    private Instant generatedAt;
}
