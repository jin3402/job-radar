package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 캐치. 서버가 그려 주는 채용 메인·카테고리 페이지에서 공고 링크를 모으고,
 * 상세 페이지의 schema.org JobPosting과 설명 메타(신입 | 정규직 | 직무 | 학력 | 연봉 | 지역)를 읽는다.
 * 전체 목록은 스크립트로 로드돼 여기서는 메인에 노출된 공고만 잡힌다.
 */
@Component
public class CatchSource implements Source {
    private static final Logger log = LoggerFactory.getLogger(CatchSource.class);
    private static final List<String> LIST_PAGES = List.of(
            "https://www.catch.co.kr/NCS/RecruitCategory",
            "https://www.catch.co.kr/NCS/RecruitSearch",
            "https://www.catch.co.kr/NCS/RecruitInformation");
    private static final Pattern DETAIL = Pattern.compile("/NCS/RecruitInfoDetails/(\\d+)");
    private static final Pattern BRACKET = Pattern.compile("^\\[([^\\]]+)\\]\\s*(.*)$");

    private final HttpFetcher http;
    private final int detailLimit;

    public CatchSource(HttpFetcher http, JobRadarProperties props) {
        this.http = http;
        http.setHostDelay("www.catch.co.kr", java.time.Duration.ofSeconds(3)); // 1.5초 간격에서 429가 나서 늦춘다
        this.detailLimit = props.collect().detailLimitPerSource();
    }

    @Override
    public String id() {
        return "catch";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        Set<String> ids = new LinkedHashSet<>();
        for (String page : LIST_PAGES) {
            Matcher m = DETAIL.matcher(http.get(page));
            while (m.find()) ids.add(m.group(1));
        }
        log.info("catch: {} posting links on list pages", ids.size());
        List<Posting> out = new ArrayList<>();
        for (String id : ids.stream().limit(Math.min(limit, detailLimit)).toList()) {
            String url = "https://www.catch.co.kr/NCS/RecruitInfoDetails/" + id;
            try {
                Posting p = parseDetail(url, id, http.get(url));
                if (p != null) out.add(p);
            } catch (Exception e) {
                log.warn("catch detail failed {}: {}", url, e.getMessage());
            }
        }
        return out;
    }

    static Posting parseDetail(String url, String id, String html) {
        Document doc = Jsoup.parse(html, url);
        var ld = JobPostingLd.from(doc).orElse(null);
        if (ld == null) return null;
        String company = ld.organization();
        String title = ld.title();
        Matcher b = BRACKET.matcher(title);
        if (b.find()) {
            if (company == null || company.isBlank()) company = b.group(1).trim();
            title = b.group(2).trim();
        }
        Element meta = doc.selectFirst("meta[name=description]");
        String desc = meta == null ? null : meta.attr("content").trim();
        String salary = null;
        if (desc != null) {
            for (String part : desc.split("\\s*\\|\\s*")) {
                if (part.startsWith("연봉")) salary = part.replaceFirst("^연봉\\s*:?\\s*", "");
            }
        }
        return new Posting("catch", id, PostingKind.JOB, url, title, company, desc, List.of(), ld.locations(),
                ld.minCareerYears(), null, ld.newcomer(), ld.validThrough(), salary, null, null);
    }
}
