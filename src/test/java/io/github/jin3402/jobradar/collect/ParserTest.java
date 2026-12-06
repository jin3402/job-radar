package io.github.jin3402.jobradar.collect;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParserTest {

    @Test
    void parsesJumpitListItem() throws Exception {
        String json = """
                {"id":55756617,"jobCategory":"서버/백엔드 개발자","title":"백엔드 개발자","companyName":"패스트레인",
                 "techStacks":["Docker","Java"],"newcomer":false,"minCareer":7,"maxCareer":13,
                 "locations":["서울 강남구"],"alwaysOpen":false,"closedAt":"2027-01-04T23:59:59"}""";
        Posting p = JumpitSource.parse(new ObjectMapper().readTree(json));
        assertEquals("jumpit:55756617", p.key());
        assertEquals("https://jumpit.saramin.co.kr/position/55756617", p.url());
        assertEquals(List.of("Docker", "Java"), p.skills());
        assertEquals(7, p.minCareer());
        assertEquals(LocalDate.of(2027, 1, 4), p.deadline());
    }

    @Test
    void parsesWishketDetail() {
        // 실제 위시켓 상세 페이지 구조(2026-12)를 줄인 픽스처
        String html = """
                <html><head><title>테스트 프로젝트 · 위시켓(Wishket) - 프로젝트</title>
                <meta name="description" content="프로젝트 소개: React 대시보드 개발"></head><body>
                <span>모집 중</span>
                <div><span>모집 마감일:</span><span>2026.12.18.</span></div>
                <h1>React 기반 관리자 대시보드 개발</h1>
                <div><div><span>레벨</span></div><span>주니어</span></div>
                <div><div><span>경력</span></div><span>0~2년 차</span></div>
                <div><div><span>예상 금액</span></div><span>3,000,000원</span></div>
                <div><span>예상 기간</span><div><span>30일</span></div></div>
                <div><span>근무 위치</span><div><span>원격</span></div></div>
                <div data-testid="design-system-skill-chip"><img alt="icon"><span>React · 0~3년</span></div>
                <div data-testid="design-system-skill-chip"><img alt="icon"><span>TypeScript · 0~3년</span></div>
                </body></html>""";
        Posting p = WishketSource.parseDetail("https://project.wishket.com/project/160006/", html);
        assertNotNull(p);
        assertEquals("160006", p.externalId());
        assertEquals(PostingKind.FREELANCE, p.kind());
        assertEquals("React 기반 관리자 대시보드 개발", p.title());
        assertEquals(List.of("React", "TypeScript"), p.skills());
        assertEquals(0, p.minCareer());
        assertEquals(LocalDate.of(2026, 12, 18), p.deadline());
        assertEquals("3,000,000원", p.budget());
        assertEquals("30일", p.duration());
        assertEquals(List.of("원격"), p.locations());
    }
}
