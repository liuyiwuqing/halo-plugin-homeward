package site.muyin.homeward.model;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
public class BatchCaseStatusResult {

    private int updated;

    private List<Failure> failed = new ArrayList<>();

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Failure {

        private String name;

        private String message;
    }
}
