package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 이랜서 (IT 프리랜서·SI 상주). sitemap.xml의 project_detail을 lastmod 최신순으로 고르고,
 * 상세 페이지의 schema.org JobPosting을 읽는다. 본문(필요 Spec)을 요약으로 저장해 기술 매칭에 쓴다.
 */
@Component
public class ElancerSource implements Source {
    private static final Logger log = LoggerFactory.getLogger(ElancerSource.class);
    private static final String SITEMAP = "https://www.elancer.co.kr/sitemap.xml";
    private static final Pattern DETAIL = Pattern.compile("/project_detail/(\\d+)");
    private static final Pattern MONTHS = Pattern.compile("(\\d+\\s*개월)");
    private static final Pattern HEAD = Pattern.compile("^\\[([^\\]]+)\\]");

    private final HttpFetcher http;
    private final int detailLimit;

    public ElancerSource(HttpFetcher http, JobRadarProperties props) {
        this.http = http;
        this.detailLimit = props.collect().detailLimitPerSource();
    }

    @Override
    public String id() {
        return "elancer";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        var entries = SitemapReader.recent(SitemapReader.parse(http.get(SITEMAP)),
                u -> DETAIL.matcher(u).find(), since, Math.min(limit, detailLimit));
        log.info("elancer: {} recent projects since {}", entries.size(), since);
        List<Posting> out = new ArrayList<>();
        for (var e : entries) {
            try {
                Posting p = parseDetail(e.url(), http.get(e.url()));
                if (p != null) out.add(p);
            } catch (Exception ex) {
                log.warn("elancer detail failed {}: {}", e.url(), ex.getMessage());
            }
        }
        return out;
    }

    static Posting parseDetail(String url, String html) {
        var ld = JobPostingLd.from(Jsoup.parse(html, url)).orElse(null);
        if (ld == null) return null;
        Matcher idm = DETAIL.matcher(url);
        String id = idm.find() ? idm.group(1) : url;
        String level = null;
        String duration = null;
        Matcher head = HEAD.matcher(ld.title());
        if (head.find()) {
            String[] tokens = head.group(1).split("/");
            level = tokens[0].trim();
            Matcher mm = MONTHS.matcher(head.group(1));
            if (mm.find()) duration = mm.group(1);
        }
        return new Posting("elancer", id, PostingKind.FREELANCE, url, ld.title(), null,
                level == null ? "IT 프리랜서" : "IT 프리랜서 · " + level, List.of(), ld.locations(),
                ld.minCareerYears(), null, ld.newcomer(), ld.validThrough(), null, duration, ld.description());
    }
}
