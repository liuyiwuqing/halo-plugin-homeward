package site.muyin.homeward.model;

import java.util.List;
import lombok.Data;

@Data
public class DuplicateCandidateVO {

    private String name;

    private String slug;

    private String title;

    private String personName;

    private String status;

    private int score;

    private List<String> reasons;
}
