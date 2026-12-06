package io.github.jin3402.jobradar.collect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 잡다. robots.txt가 공개한 server-sitemap.xml의 공고(/position/N/jd)를 lastmod 최신순으로 고르고,
 * 상세 페이지에 서버가 넣어 둔 데이터(__NEXT_DATA__)에서 회사·직무·신입/경력·마감일을 읽는다.
 * 기술 스택 정보는 없다 → 매칭은 직무·경력으로만 하고 REVIEW까지만 올라간다.
 */
@Component
public class JobdaSource implements Source {
    private static final Logger log = LoggerFactory.getLogger(JobdaSource.class);
    private static final String SITEMAP = "https://www.jobda.im/server-sitemap.xml";
    private static final Pattern POSITION = Pattern.compile("/position/(\\d+)/jd$");
    private static final Pattern DOT_DATE = Pattern.compile("(\\d{4})\\.(\\d{2})\\.(\\d{2})");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpFetcher http;
    private final int detailLimit;

    public JobdaSource(HttpFetcher http, JobRadarProperties props) {
        this.http = http;
        this.detailLimit = props.collect().detailLimitPerSource();
    }

    @Override
    public String id() {
        return "jobda";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        var entries = SitemapReader.recent(SitemapReader.parse(http.get(SITEMAP)),
                u -> POSITION.matcher(u).find(), since, Math.min(limit, detailLimit));
        log.info("jobda: {} recent positions since {}", entries.size(), since);
        List<Posting> out = new ArrayList<>();
        for (var e : entries) {
            try {
                Posting p = parseDetail(e.url(), http.get(e.url()));
                if (p != null) out.add(p);
            } catch (Exception ex) {
                log.warn("jobda detail failed {}: {}", e.url(), ex.getMessage());
            }
        }
        return out;
    }

    static Posting parseDetail(String url, String html) throws Exception {
        Element script = Jsoup.parse(html).selectFirst("script#__NEXT_DATA__");
        if (script == null) return null;
        JsonNode props = JSON.readTree(script.data()).path("props").path("pageProps");
        if (props.path("isUnavailable").asBoolean(false)) return null;
        JsonNode d = null;
        for (JsonNode q : props.path("dehydratedState").path("queries")) {
            if (q.path("state").path("data").has("positionSn")) {
                d = q.path("state").path("data");
                break;
            }
        }
        if (d == null) return null;
        String positionTitle = d.path("positionTitle").asText("");
        String[] parts = positionTitle.split("\\s*·\\s*");
        String recruitment = d.path("recruitmentTypeText").asText("");
        LocalDate deadline = null;
        Matcher m = DOT_DATE.matcher(d.path("closingDateTime").asText(""));
        if (m.find()) deadline = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        String company = d.path("companyName").asText(null);
        return new Posting("jobda", d.path("positionSn").asText(), PostingKind.JOB, url,
                positionTitle,
                company,
                String.join(" · ", List.of(d.path("jobGroup").asText(""), d.path("jobTitle").asText(""), recruitment)),
                List.of(),
                parts.length > 1 ? List.of(parts[parts.length - 1]) : List.of(),
                recruitment.contains("경력") && !recruitment.contains("신입") ? null : 0, null,
                recruitment.contains("신입"),
                deadline, null, null, null);
    }
}
