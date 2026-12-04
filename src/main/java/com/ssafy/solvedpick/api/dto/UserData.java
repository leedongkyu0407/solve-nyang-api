package com.ssafy.solvedpick.api.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * solved.ac API v4 {@code GET /api/v4/users/{handle}} 응답 중 사용하는 필드
 */
@Getter
@ToString
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserData {
    private Integer solvedCount;
    @JsonProperty("class")
    private Integer memberClass;
    private Integer tier;
    private Integer maxStreak;

    /** 레벨(0~30)별 푼 문제 수. index = level */
    private List<Integer> ratingProblemsHistogram;

    private Metadata metadata;

    /** 사용자가 solved.ac 프로필에 설정한 이름 (계정 인증 코드 확인용) */
    public String getName() {
        return metadata == null ? null : metadata.getName();
    }

    /** 레벨별 히스토그램을 기존 포인트 계산 형식(level, solved 목록)으로 변환 */
    public SolvedProblemsApiResponse toSolvedProblems() {
        SolvedProblemsApiResponse problems = new SolvedProblemsApiResponse();
        if (ratingProblemsHistogram == null) {
            return problems;
        }
        for (int level = 0; level < ratingProblemsHistogram.size(); level++) {
            problems.add(new ProblemData(level, ratingProblemsHistogram.get(level)));
        }
        return problems;
    }

    @Getter
    @ToString
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Metadata {
        private String name;
    }
}
