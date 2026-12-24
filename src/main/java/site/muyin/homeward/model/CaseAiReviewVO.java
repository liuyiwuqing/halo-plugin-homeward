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
public class CaseAiReviewVO {

    private int qualityScore;

    private List<String> missingFields;

    private List<String> tips;

    private List<String> riskWarnings;

    private String summary;

    private String suggestedTitle;

    private String suggestedDescription;

    private String shareText;

    private String modelName;

    private Instant generatedAt;

    private boolean aiGenerated;
}
