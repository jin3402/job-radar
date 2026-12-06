package io.github.jin3402.jobradar.domain;

import java.util.List;

/** 공고 1건에 대한 점수와 그 근거. 근거(reasons)를 남겨 "왜 추천했는지" 설명할 수 있게 한다. */
public record MatchResult(Posting posting, int score, Decision decision, List<String> matchedSkills, List<String> reasons) {
    public MatchResult {
        matchedSkills = List.copyOf(matchedSkills);
        reasons = List.copyOf(reasons);
    }
}
