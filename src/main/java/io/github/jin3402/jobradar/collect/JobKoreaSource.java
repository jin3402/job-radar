package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.domain.ApplyChannel;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 잡코리아. 서버가 그려 주는 채용정보 목록 1페이지(약 40건)만 읽는다. 상세 페이지는 열지 않는다.
 * 공식 API가 없고 크롤링 판례(잡코리아 v. 사람인)의 당사자라, 요청을 하루 1번·목록 1장으로 최소화했다.
 */
@Component
public class JobKoreaSource implements Source {
    private static final String LIST = "https://www.jobkorea.co.kr/recruit/joblist?menucode=duty";
    private static final Pattern YEARS = Pattern.compile("경력\\s*(\\d+)\\s*년");

    private final HttpFetcher http;

    public JobKoreaSource(HttpFetcher http) {
        this.http = http;
    }

    @Override
    public String id() {
        return "jobkorea";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        List<Posting> all = parseList(http.get(LIST));
        return all.size() > limit ? all.subList(0, limit) : all;
    }

    static List<Posting> parseList(String html) {
        Document doc = Jsoup.parse(html, "https://www.jobkorea.co.kr");
        List<Posting> out = new ArrayList<>();
        for (Element row : doc.select("tr:has(input[name=gno])")) {
            String gno = row.selectFirst("input[name=gno]").id().replaceAll("\\D", "");
            Element titleLink = row.selectFirst("td.tplTit strong a");
            Element companyLink = row.selectFirst("td.tplCo a");
            if (gno.isEmpty() || titleLink == null) continue;
            List<String> cells = row.select("td.tplTit p.etc span.cell").eachText().stream()
                    .filter(s -> !s.isBlank()).distinct().toList();
            String career = cells.isEmpty() ? "" : cells.get(0);
            Integer min = null;
            Matcher m = YEARS.matcher(career);
            if (m.find()) min = Integer.parseInt(m.group(1));
            else if (career.contains("신입") || career.contains("무관")) min = 0;
            Element dsc = row.selectFirst("td.tplTit p.dsc");
            List<String> keywords = dsc == null ? List.of()
                    : Arrays.stream(dsc.text().split("\\s*,\\s*")).filter(s -> !s.isBlank()).distinct().toList();
            LocalDate deadline = null;
            Element braze = row.selectFirst("[data-brazeinfo]");
            if (braze != null) {
                String[] parts = braze.attr("data-brazeinfo").split("\\|");
                if (parts.length > 4) deadline = JobPostingLd.date(parts[4]);
            }
            // 목록 행의 버튼으로 지원 방법을 안다: 즉시지원(.dev-btn-apply) / 홈페이지 지원(.devApplyEtc)
            ApplyChannel channel = row.selectFirst(".dev-btn-apply") != null ? ApplyChannel.PLATFORM
                    : row.selectFirst(".devApplyEtc") != null ? ApplyChannel.HOMEPAGE : ApplyChannel.UNKNOWN;
            out.add(new Posting("jobkorea", gno, PostingKind.JOB,
                    "https://www.jobkorea.co.kr/Recruit/GI_Read/" + gno,
                    titleLink.attr("title").isBlank() ? titleLink.text() : titleLink.attr("title"),
                    companyLink == null ? null : companyLink.text(),
                    String.join(" · ", cells), keywords,
                    cells.size() > 2 ? List.of(cells.get(2)) : List.of(),
                    min, null, career.contains("신입"), deadline, null, null, null, channel));
        }
        return out;
    }
}
