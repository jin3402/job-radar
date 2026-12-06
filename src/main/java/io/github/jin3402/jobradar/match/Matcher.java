package io.github.jin3402.jobradar.match;


import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 규칙 기반 매칭 (0~100점). 점수마다 근거 문장을 남겨 리포트·웹에서 "왜 이 공고인지" 보여준다.
 *
 * <pre>
 *   기술 일치  50점  공고 기술 중 내가 가진 기술의 숙련도 가중합 / 공고 기술 수(3~6개로 보정)
 *   직무 일치  25점  제목·직무명에 roleKeywords가 있으면
 *   경력 적합  25점  신입 가능/요구 경력 ≤ maxCareerYears 이면 만점, 1~2년 초과면 일부
 *   관심 회사 +15점  watchCompanies에 있는 회사
 *   제외 키워드 → 무조건 SKIP, 요구 경력이 상한+2년 초과 → SKIP, 마감 지남 → SKIP
 *   기술이 하나도 안 겹치면 관심 회사가 아닌 한 SKIP (직무 키워드만으로는 추천하지 않는다)
 * </pre>
 */
public class Matcher {
    private final MatchingProfile profile;

    public Matcher(MatchingProfile profile) {
        this.profile = profile;
    }

    public MatchResult match(Posting p) {
        return match(p, java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")));
    }

    public MatchResult match(Posting p, java.time.LocalDate today) {
        List<String> reasons = new ArrayList<>();
        if (p.deadline() != null && p.deadline().isBefore(today)) {
            return new MatchResult(p, 0, Decision.SKIP, List.of(), List.of("마감됨 " + p.deadline()));
        }
        String text = p.searchableText().toLowerCase(Locale.ROOT);

        for (String ex : profile.excludeKeywords()) {
            if (text.contains(ex.toLowerCase(Locale.ROOT))) {
                return new MatchResult(p, 0, Decision.SKIP, List.of(), List.of("제외 키워드: " + ex));
            }
        }

        // 1) 기술
        Set<String> matched = new LinkedHashSet<>();
        double weightSum = 0;
        for (Map.Entry<String, Double> skill : profile.skills().entrySet()) {
            if (mentions(p, text, skill.getKey())) {
                matched.add(skill.getKey());
                weightSum += skill.getValue();
            }
        }
        int denominator = Math.max(3, Math.min(p.skills().isEmpty() ? 3 : p.skills().size(), 6));
        double skillScore = Math.min(1.0, weightSum / denominator) * 50;
        if (!matched.isEmpty()) reasons.add("기술 일치 " + matched);

        // 2) 직무
        String roleText = ((p.title() == null ? "" : p.title()) + " " + (p.category() == null ? "" : p.category()))
                .toLowerCase(Locale.ROOT);
        String role = profile.roleKeywords().stream()
                .filter(k -> roleMatches(roleText, k.toLowerCase(Locale.ROOT))).findFirst().orElse(null);
        double roleScore = role != null ? 25 : 0;
        if (role != null) reasons.add("직무 키워드: " + role);

        // 3) 경력
        double careerScore;
        boolean careerStretch = false;
        Integer min = p.minCareer();
        int cap = profile.maxCareerYears();
        if (p.newcomer() || min == null || min <= cap) {
            careerScore = 25;
            reasons.add(p.newcomer() ? "신입 가능" : min == null ? "경력 무관/미기재" : "요구 경력 " + min + "년");
        } else if (min <= cap + 2) {
            careerScore = 10;
            careerStretch = true;
            reasons.add("요구 경력 " + min + "년 (조금 높음)");
        } else {
            return new MatchResult(p, 0, Decision.SKIP, List.copyOf(matched), List.of("요구 경력 " + min + "년 초과"));
        }

        // 4) 관심 회사
        double bonus = 0;
        if (p.company() != null) {
            for (String w : profile.watchCompanies()) {
                if (isCompany(p.company(), w)) {
                    bonus = 15;
                    reasons.add("관심 회사: " + w);
                    break;
                }
            }
        }

        int score = (int) Math.round(Math.min(100, skillScore + roleScore + careerScore + bonus));
        // 기술 목록·본문이 있거나, 제목 등에서 기술이 하나라도 잡히면 "기술 정보 있음"
        boolean hasSkillInfo = !p.skills().isEmpty() || !matched.isEmpty()
                || (p.summary() != null && p.summary().length() >= 80);
        if (!hasSkillInfo) {
            // 잡다·캐치처럼 기술 스택이 없는 공고: 직무가 맞을 때만 올리고, 기술 확인이 안 되니 REVIEW까지만
            reasons.add("기술 정보 없음 (직무·경력으로만 판단)");
            if (role == null && bonus == 0) {
                return new MatchResult(p, Math.min(score, profile.reviewThreshold() - 1), Decision.SKIP, List.of(), reasons);
            }
        } else if (matched.isEmpty() && bonus == 0) {
            reasons.add("겹치는 기술 없음");
            return new MatchResult(p, Math.min(score, profile.reviewThreshold() - 1), Decision.SKIP, List.of(), reasons);
        }
        Decision decision = score >= profile.applyThreshold() ? Decision.APPLY
                : score >= profile.reviewThreshold() ? Decision.REVIEW : Decision.SKIP;
        // 경력이 모자라거나 기술을 확인할 수 없으면 점수가 높아도 사람이 판단하게 한다
        if (decision == Decision.APPLY && (careerStretch || !hasSkillInfo)) decision = Decision.REVIEW;
        return new MatchResult(p, score, decision, List.copyOf(matched), reasons);
    }

    /**
     * 회사명이 관심 회사인지. "26도라인"이 "라인"에 걸리지 않도록 법인 표기를 지운 뒤 앞부분 일치 또는 괄호 안 일치만 본다.
     * 예: "토스씨엑스" → 토스 O, "비바리퍼블리카(토스)" → 토스 O, "26도라인" → 라인 X
     */
    /** 영문 키워드("IT", "SW")는 단어 경계로, 한글 키워드는 부분 일치로 찾는다 ("IT"가 "digital"에 걸리지 않게). */
    static boolean roleMatches(String text, String keyword) {
        boolean ascii = keyword.chars().allMatch(c -> c < 128);
        return ascii ? containsWord(text, keyword) : text.contains(keyword);
    }

    public static boolean isCompany(String company, String watch) {
        String c = company.replaceAll("\\(주\\)|㈜|주식회사|\\s", "");
        String w = watch.replaceAll("\\s", "");
        return c.startsWith(w) || c.contains("(" + w);
    }

    /** 공고 기술 목록에 정확히 있거나, 본문 텍스트에 기술명/별칭이 있으면 일치로 본다. */
    private boolean mentions(Posting p, String lowerText, String skill) {
        List<String> names = new ArrayList<>();
        names.add(skill);
        names.addAll(profile.aliases().getOrDefault(skill, List.of()));
        for (String n : names) {
            String ln = n.toLowerCase(Locale.ROOT);
            if (p.skills().stream().anyMatch(s -> s.equalsIgnoreCase(n))) return true;
            if (containsWord(lowerText, ln)) return true;
        }
        return false;
    }

    /** "java"가 "javascript"에 걸리지 않도록 영문·숫자 경계를 확인한다. 한글과 붙은 경우("Java개발")는 경계로 본다. */
    static boolean containsWord(String text, String word) {
        int from = 0;
        while (true) {
            int i = text.indexOf(word, from);
            if (i < 0) return false;
            boolean leftOk = i == 0 || !isAsciiAlnum(text.charAt(i - 1));
            int end = i + word.length();
            boolean rightOk = end >= text.length() || !isAsciiAlnum(text.charAt(end));
            if (leftOk && rightOk) return true;
            from = i + 1;
        }
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }
}
