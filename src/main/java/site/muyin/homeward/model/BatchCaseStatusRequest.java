package site.muyin.homeward.model;

import java.util.List;
import lombok.Data;

@Data
public class BatchCaseStatusRequest {

    private List<String> names;

    /** publish | mark-found | archive */
    private String action;
}
