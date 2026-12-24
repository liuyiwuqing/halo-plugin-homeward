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
public class ClueAiInsightVO {

    private String clueName;

    private String summary;

    private List<String> tags;

    private String priority;

    private String suggestedReply;

    private String suggestedProcessNote;

    private String modelName;

    private Instant analyzedAt;
}
