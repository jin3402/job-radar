package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.domain.ApplyChannel;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 실제 페이지 구조(2026-12)를 줄여 만든 합성 픽스처로 각 파서를 검증한다. */
class NewSourcesParserTest {

    @Test
    void jobdaReadsNextData() throws Exception {
        String html = """
                <html><body><script id="__NEXT_DATA__" type="application/json">
                {"props":{"pageProps":{"isUnavailable":false,"dehydratedState":{"queries":[{"state":{"data":{
                 "positionSn":269006,"companyName":"테스트전자","positionTitle":"신입 · 백엔드 개발 · 서울(성동구)",
                 "jobGroup":"개발","jobTitle":"백엔드","recruitmentTypeText":"신입/경력",
                 "closingDateTime":"2026.12.16(수) 23:59"}}}]}}}}
                </script></body></html>""";
        Posting p = JobdaSource.parseDetail("https://www.jobda.im/position/269006/jd", html);
        assertEquals("269006", p.externalId());
        assertEquals("테스트전자", p.company());
        assertTrue(p.newcomer());
        assertEquals(LocalDate.of(2026, 12, 16), p.deadline());
        assertEquals(List.of("서울(성동구)"), p.locations());
        assertTrue(p.category().contains("백엔드"));
    }

    @Test
    void catchReadsJsonLdAndMeta() {
        String html = """
                <html><head>
                <meta name="description" content="신입 | 정규직 | 백엔드, 데이터 | 대졸(4년)↑ | 연봉: 4,000만원 이상 | 서울 송파구">
                <script type="application/ld+json">{"@context":"http://schema.org","@type":"JobPosting",
                 "title":"[테스트소프트] 2027년 신입 개발자 채용","datePosted":"2026-12-01T00:58:46.000Z",
                 "validThrough":"2026-12-14T23:59:59+09:00","experienceRequirements":["신입"],
                 "jobLocation":[{"@type":"Place","address":{"addressRegion":"서울","addressLocality":"송파구"}}]}</script>
                </head><body></body></html>""";
        Posting p = CatchSource.parseDetail("https://www.catch.co.kr/NCS/RecruitInfoDetails/1", "1", html);
        assertEquals("테스트소프트", p.company());
        assertEquals("2027년 신입 개발자 채용", p.title());
        assertEquals(LocalDate.of(2026, 12, 14), p.deadline());
        assertEquals("4,000만원 이상", p.budget());
        assertTrue(p.newcomer());
        assertEquals(0, p.minCareer());
    }

    @Test
    void elancerReadsJsonLd() {
        String html = """
                <html><head><script type="application/ld+json">{"@context":"http://schema.org","@type":"JobPosting",
                 "title":"[중급/JAVA/6개월/종로구] 금융권 시스템 구축","validThrough":"2026-12-12",
                 "experienceRequirements":"경력 5년","description":"필요Spec: Java / Spring, Oracle",
                 "jobLocation":[{"@type":"Place","address":{"addressRegion":"서울특별시","addressLocality":"종로구"}}]}</script>
                </head></html>""";
        Posting p = ElancerSource.parseDetail("https://www.elancer.co.kr/project_detail/1070564", html);
        assertEquals("1070564", p.externalId());
        assertEquals(PostingKind.FREELANCE, p.kind());
        assertEquals(5, p.minCareer());
        assertEquals("6개월", p.duration());
        assertEquals("IT 프리랜서 · 중급", p.category());
        assertTrue(p.summary().contains("Spring"));
    }

    @Test
    void linkareerKeepsInternAndSkipsContests() throws Exception {
        String intern = apollo("100", 5, "OPEN");
        Posting p = LinkareerSource.parseDetail("https://linkareer.com/activity/100", "100", intern);
        assertNotNull(p);
        assertTrue(p.category().startsWith("인턴"));
        assertTrue(p.category().contains("IT/개발"));
        assertNull(LinkareerSource.parseDetail("u", "100", apollo("100", 3, "OPEN")), "공모전은 제외");
        assertNull(LinkareerSource.parseDetail("u", "100", apollo("100", 2, "OPEN")), "동아리 등 다른 유형도 제외");
        assertNull(LinkareerSource.parseDetail("u", "100", apollo("100", 5, "CLOSED")), "마감은 제외");
    }

    private static String apollo(String id, int type, String status) {
        return """
                <html><body><script id="__NEXT_DATA__" type="application/json">
                {"props":{"pageProps":{"__APOLLO_STATE__":{
                  "Category:1":{"name":"IT/개발"},
                  "Activity:%s":{"id":"%s","title":"테스트 IT 인턴","organizationName":"테스트랩","activityTypeID":%d,
                   "status":"%s","categories":[{"__ref":"Category:1"}],"jobTypes":[],
                   "regions":[{"name":"서울"}],"recruitCloseAt":1797001199999,
                   "managerPhoneNumber":"010-0000-0000"}}}}}
                </script></body></html>""".formatted(id, id, type, status);
    }

    @Test
    void jobKoreaReadsListRows() {
        String html = """
                <table><tr>
                 <th><input type="checkbox" id="ckb_normal_50442797" name="gno"></th>
                 <td class="tplCo"><a href="/Recruit/Co_Read/C/1">테스트정보</a></td>
                 <td class="tplTit"><div class="titBx"><strong><a href="/Recruit/GI_Read/50442797" title="Java 백엔드 개발자 채용">Java 백엔드 개발자 채용</a></strong>
                  <button data-brazeinfo="Java 백엔드 개발자 채용|50442797|1|2026-11-27|2026-12-20|테스트정보|1"></button>
                  <p class="etc"><span class="cell">신입·경력</span><span class="cell">학력무관</span><span class="cell">서울 강남구</span><span class="cell">정규직</span></p>
                  <p class="dsc">Java, Spring, MySQL, Java</p></div></td>
                 <td class="odd"><button type="button" class="tplBtn dev-btn-apply"><span>즉시지원</span></button></td>
                </tr></table>""";
        List<Posting> list = JobKoreaSource.parseList(html);
        assertEquals(1, list.size());
        Posting p = list.get(0);
        assertEquals("50442797", p.externalId());
        assertEquals("테스트정보", p.company());
        assertEquals(List.of("Java", "Spring", "MySQL"), p.skills());
        assertEquals(LocalDate.of(2026, 12, 20), p.deadline());
        assertTrue(p.newcomer());
        assertEquals(List.of("서울 강남구"), p.locations());
        assertEquals(ApplyChannel.PLATFORM, p.applyChannel(), "즉시지원 버튼 → 간편 지원");
        Posting homepage = JobKoreaSource.parseList(html.replace("dev-btn-apply", "devApplyEtc")).get(0);
        assertEquals(ApplyChannel.HOMEPAGE, homepage.applyChannel());
    }

    @Test
    void worknetParsesListXml() {
        String xml = """
                <wantedRoot><total>1</total><wanted>
                 <wantedAuthNo>K123</wantedAuthNo><company>테스트공단</company><title>전산직 신입 채용</title>
                 <salTpNm>연봉</salTpNm><sal>3000만원 이상</sal><region>서울 중구</region><career>신입</career>
                 <regDt>26-12-05</regDt><closeDt>26-12-31</closeDt><wantedInfoUrl>https://www.work24.go.kr/x</wantedInfoUrl>
                 <indTpNm>공공행정</indTpNm></wanted></wantedRoot>""";
        List<Posting> list = WorknetApiSource.parseList(xml, LocalDate.of(2026, 12, 4));
        assertEquals(1, list.size());
        assertEquals(LocalDate.of(2026, 12, 31), list.get(0).deadline());
        assertTrue(list.get(0).newcomer());
        assertTrue(WorknetApiSource.parseList(xml, LocalDate.of(2026, 12, 6)).isEmpty(), "since 이전 등록은 제외");
    }
}
