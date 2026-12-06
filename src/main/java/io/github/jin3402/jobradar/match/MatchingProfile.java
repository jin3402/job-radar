package io.github.jin3402.jobradar.match;


import java.util.List;
import java.util.Map;

/**
 * 매칭 기준이 되는 내 이력 요약. application.yml의 jobradar.profile에서 바인딩된다.
 *
 * @param skills         기술 → 숙련도 가중치(0~1). 예: Python: 1.0, Java: 0.4
 * @param roleKeywords   지원하고 싶은 직무 키워드 (제목·직무명에서 찾음)
 * @param excludeKeywords 이 단어가 있으면 무조건 SKIP
 * @param watchCompanies 가고 싶은 회사. 공고가 뜨면 점수를 올리고 웹에서 따로 표시한다 (이직할 때도 그대로 쓴다)
 * @param maxCareerYears 내가 감당 가능한 요구 경력 상한 (신입이면 0~1)
 * @param applyThreshold 이 점수 이상이면 APPLY
 * @param reviewThreshold 이 점수 이상이면 REVIEW
 */
public record MatchingProfile(
        String name,
        Map<String, Double> skills,
        Map<String, List<String>> aliases,
        List<String> roleKeywords,
        List<String> excludeKeywords,
        List<String> watchCompanies,
        int maxCareerYears,
        int applyThreshold,
        int reviewThreshold) {

    public MatchingProfile {
        skills = skills == null ? Map.of() : Map.copyOf(skills);
        aliases = aliases == null ? Map.of() : Map.copyOf(aliases);
        roleKeywords = roleKeywords == null ? List.of() : List.copyOf(roleKeywords);
        excludeKeywords = excludeKeywords == null ? List.of() : List.copyOf(excludeKeywords);
        watchCompanies = watchCompanies == null ? List.of() : List.copyOf(watchCompanies);
        if (applyThreshold == 0) applyThreshold = 70;
        if (reviewThreshold == 0) reviewThreshold = 45;
    }

}
