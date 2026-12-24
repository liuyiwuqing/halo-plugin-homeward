package site.muyin.homeward.model;

import lombok.Data;

@Data
public class AiOrganizeRequest {

    /** application | clue */
    private String kind;

    private String personName;

    private String missingDate;

    private String missingLocation;

    private String content;

    private String submitterRole;
}
