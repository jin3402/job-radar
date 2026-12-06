package io.github.jin3402.jobradar.match;

import io.github.jin3402.jobradar.match.MatchingProfile;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MatcherTest {
    private final MatchingProfile profile = new MatchingProfile("t",
            Map.of("Python", 1.0, "React", 1.0, "FastAPI", 0.8, "Java", 0.4),
            Map.of("React", List.of("리액트")),
            List.of("백엔드", "AI"), List.of("영업"), List.of("토스"), 1, 70, 45);
    private final Matcher matcher = new Matcher(profile);

    private Posting job(String title, String company, List<String> skills, Integer minCareer, boolean newcomer) {
        return new Posting("t", title, PostingKind.JOB, "https://x", title, company, null, skills, List.of(),
                minCareer, minCareer, newcomer, null, null, null, null);
    }

    @Test
    void strongFitIsApply() {
        MatchResult r = matcher.match(job("AI 백엔드 개발자", "A", List.of("Python", "FastAPI", "React"), 0, true));
        assertEquals(Decision.APPLY, r.decision());
        assertTrue(r.matchedSkills().containsAll(List.of("Python", "FastAPI", "React")));
    }

    @Test
    void tooSeniorIsSkip() {
        MatchResult r = matcher.match(job("AI 백엔드", "A", List.of("Python"), 7, false));
        assertEquals(Decision.SKIP, r.decision());
    }

    @Test
    void excludeKeywordWins() {
        assertEquals(Decision.SKIP, matcher.match(job("IT 솔루션 영업", "A", List.of("Python"), 0, true)).decision());
    }

    @Test
    void javaDoesNotMatchJavaScript() {
        MatchResult r = matcher.match(job("프론트", "A", List.of("JavaScript"), 0, true));
        assertFalse(r.matchedSkills().contains("Java"));
    }

    @Test
    void koreanAliasAndKoreanBoundary() {
        MatchResult r = matcher.match(job("리액트 개발자 Python개발", "A", List.of(), 0, true));
        assertTrue(r.matchedSkills().containsAll(List.of("React", "Python")));
    }

    @Test
    void watchCompanyGetsBonus() {
        int base = matcher.match(job("백엔드", "B", List.of("Python"), 0, true)).score();
        int watched = matcher.match(job("백엔드", "비바리퍼블리카(토스)", List.of("Python"), 0, true)).score();
        assertEquals(base + 15, watched);
    }

    @Test
    void noSkillOverlapIsSkipEvenWithRoleKeyword() {
        MatchResult r = matcher.match(job("AI 서비스 홍보영상 제작", "A", List.of("Premiere"), 0, true));
        assertEquals(Decision.SKIP, r.decision());
    }

    @Test
    void expiredIsSkip() {
        Posting p = new Posting("t", "x", PostingKind.JOB, "u", "AI 백엔드", "A", null, List.of("Python"), List.of(),
                0, 0, true, java.time.LocalDate.of(2026, 1, 1), null, null, null);
        assertEquals(Decision.SKIP, matcher.match(p, java.time.LocalDate.of(2026, 12, 6)).decision());
    }

    @Test
    void watchCompanyMatchesPrefixOnly() {
        assertTrue(Matcher.isCompany("토스씨엑스", "토스"));
        assertTrue(Matcher.isCompany("㈜비바리퍼블리카(토스)", "토스"));
        assertFalse(Matcher.isCompany("26도라인", "라인"));
    }

    @Test
    void careerStretchCapsAtReview() {
        MatchResult r = matcher.match(job("AI 백엔드", "토스", List.of("Python", "FastAPI", "React"), 3, false));
        assertEquals(Decision.REVIEW, r.decision());
    }

    @Test
    void postingWithoutSkillInfoIsJudgedByRoleAndCappedAtReview() {
        MatchResult r = matcher.match(job("AI 백엔드 신입", "A", List.of(), 0, true));
        assertEquals(Decision.REVIEW, r.decision());
        MatchResult other = matcher.match(job("품질관리 계약직", "A", List.of(), 0, true));
        assertEquals(Decision.SKIP, other.decision(), "직무도 안 맞으면 제외");
    }

    @Test
    void asciiRoleKeywordUsesWordBoundary() {
        assertTrue(Matcher.roleMatches("ai 서비스 개발", "ai"));
        assertFalse(Matcher.roleMatches("email 마케팅", "ai"));
    }
}
