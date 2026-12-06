package io.github.jin3402.jobradar.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * 사이트와 무관하게 정규화된 공고 1건.
 *
 * @param source      수집 소스 id (예: jumpit, wishket)
 * @param externalId  소스 내부 id. (source, externalId)가 중복 판단 키
 * @param minCareer   요구 최소 경력(년). 알 수 없으면 null
 * @param budget      프리랜서 예상 금액 등 자유 텍스트
 * @param applyChannel 지원 방법. null이면 소스 기본값
 */
public record Posting(
        String source,
        String externalId,
        PostingKind kind,
        String url,
        String title,
        String company,
        String category,
        List<String> skills,
        List<String> locations,
        Integer minCareer,
        Integer maxCareer,
        boolean newcomer,
        LocalDate deadline,
        String budget,
        String duration,
        String summary,
        ApplyChannel applyChannel) {

    public Posting {
        skills = skills == null ? List.of() : List.copyOf(skills);
        locations = locations == null ? List.of() : List.copyOf(locations);
        if (applyChannel == null) applyChannel = ApplyChannel.defaultFor(source);
    }

    /** 지원 방법을 모르는 소스용: 소스 기본값을 쓴다. */
    public Posting(String source, String externalId, PostingKind kind, String url, String title, String company,
                   String category, List<String> skills, List<String> locations, Integer minCareer,
                   Integer maxCareer, boolean newcomer, LocalDate deadline, String budget, String duration,
                   String summary) {
        this(source, externalId, kind, url, title, company, category, skills, locations, minCareer, maxCareer,
                newcomer, deadline, budget, duration, summary, null);
    }

    public String key() {
        return source + ":" + externalId;
    }

    /** 매칭에 쓰는 검색용 텍스트 (제목 + 직무 + 요약). */
    public String searchableText() {
        return String.join(" ",
                nullToEmpty(title), nullToEmpty(category), nullToEmpty(summary), String.join(" ", skills));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
