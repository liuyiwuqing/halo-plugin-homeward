package site.muyin.homeward.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;
import site.muyin.homeward.scheme.ClueReport;

class ClueReportVOMappingTest {

    @Test
    void exposesSubmitterRoleAndAiFields() {
        var clue = new ClueReport();
        clue.setMetadata(new Metadata());
        clue.getMetadata().setName("homeward-clue-a");
        var spec = clue.getSpec();
        spec.setSubmitterName("热心访客");
        spec.setSubmitterRole("亲属");
        var analyzedAt = Instant.parse("2026-12-24T02:03:04Z");
        spec.setAiSummary("摘要");
        spec.setAiTags(List.of("南京", "车站"));
        spec.setAiPriority("HIGH");
        spec.setAiSuggestedReply("感谢提供线索");
        spec.setAiSuggestedProcessNote("联系核实");
        spec.setAiAnalyzedAt(analyzedAt);
        spec.setAiModelName("demo-model");

        var vo = ClueReportVO.from(clue);

        assertThat(vo.getSubmitterRole()).isEqualTo("亲属");
        assertThat(vo.getAiSummary()).isEqualTo("摘要");
        assertThat(vo.getAiTags()).containsExactly("南京", "车站");
        assertThat(vo.getAiPriority()).isEqualTo("HIGH");
        assertThat(vo.getAiSuggestedReply()).isEqualTo("感谢提供线索");
        assertThat(vo.getAiSuggestedProcessNote()).isEqualTo("联系核实");
        assertThat(vo.getAiAnalyzedAt()).isEqualTo(analyzedAt);
        assertThat(vo.getAiModelName()).isEqualTo("demo-model");
    }
}
