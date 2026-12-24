package site.muyin.homeward.model;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationAiReviewVO {

    private String applicationName;

    private String summary;

    private List<String> tags;

    private List<String> riskWarnings;

    private List<String> duplicateHints;

    private String suggestedNote;

    private String suggestedReply;

    private String modelName;

    private Instant analyzedAt;
}
