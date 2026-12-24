package site.muyin.homeward.model;

import lombok.Data;

@Data
public class DuplicateCheckRequest {

    /** 排除自身，可空 */
    private String name;

    private String title;

    private String personName;

    private String gender;

    private String birthDate;

    private String missingDate;

    private Integer missingAge;

    private Integer currentAge;

    private String missingLocation;

    private String hometown;

    private String sourceUrl;
}
