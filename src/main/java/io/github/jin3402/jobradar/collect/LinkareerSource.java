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

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 링커리어 (인턴·일경험·교육). 활동 sitemap의 마지막 파일들에서 가장 최근 id를 고르고,
 * 상세 페이지에 서버가 넣어 둔 Apollo 캐시에서 활동 정보를 읽는다.
 * 대외활동(유형 1)·공모전(유형 3)은 취업과 거리가 멀어 뺀다. 담당자 연락처 등 개인정보는 읽지 않는다.
 */
@Component
public class LinkareerSource implements Source {
    private static final Logger log = LoggerFactory.getLogger(LinkareerSource.class);
    private static final String INDEX = "https://linkareer.com/sitemap/sitemapindex.xml";
    private static final Pattern ACTIVITY_SITEMAP = Pattern.compile("/sitemap/activities/(\\d+)\\.xml");
    private static final Pattern ACTIVITY = Pattern.compile("/activity/(\\d+)");
    private static final Map<Integer, String> TYPES = Map.of(1, "대외활동", 3, "공모전", 5, "인턴", 6, "교육·일경험");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final HttpFetcher http;
    private final int detailLimit;

    public LinkareerSource(HttpFetcher http, JobRadarProperties props) {
        this.http = http;
        this.detailLimit = props.collect().detailLimitPerSource();
    }

    @Override
    public String id() {
        return "linkareer";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        List<Integer> files = new ArrayList<>();
        Matcher fm = ACTIVITY_SITEMAP.matcher(http.get(INDEX));
        while (fm.find()) files.add(Integer.parseInt(fm.group(1)));
        files.sort(Comparator.reverseOrder());
        List<Long> ids = new ArrayList<>();
        for (int f : files.stream().limit(2).toList()) {
            Matcher am = ACTIVITY.matcher(http.get("https://linkareer.com/sitemap/activities/" + f + ".xml"));
            while (am.find()) ids.add(Long.parseLong(am.group(1)));
        }
        ids.sort(Comparator.reverseOrder());
        int budget = Math.min(limit, detailLimit);
        List<Posting> out = new ArrayList<>();
        for (Long id : ids.stream().distinct().limit(budget).toList()) {
            String url = "https://linkareer.com/activity/" + id;
            try {
                Posting p = parseDetail(url, String.valueOf(id), http.get(url));
                if (p != null) out.add(p);
            } catch (Exception e) {
                log.warn("linkareer detail failed {}: {}", url, e.getMessage());
            }
        }
        log.info("linkareer: {} of {} newest activities kept (인턴·일경험·교육)", out.size(), budget);
        return out;
    }

    static Posting parseDetail(String url, String id, String html) throws Exception {
        Element script = Jsoup.parse(html).selectFirst("script#__NEXT_DATA__");
        if (script == null) return null;
        JsonNode state = JSON.readTree(script.data()).path("props").path("pageProps").path("__APOLLO_STATE__");
        JsonNode a = state.path("Activity:" + id);
        if (a.isMissingNode()) return null;
        int type = a.path("activityTypeID").asInt(-1);
        if (type != 5 && type != 6) return null; // 인턴·교육·일경험만 (대외활동·공모전·동아리 제외)
        if (!"OPEN".equals(a.path("status").asText("OPEN"))) return null;

        List<String> categories = new ArrayList<>();
        for (JsonNode ref : a.path("categories")) {
            String name = state.path(ref.path("__ref").asText()).path("name").asText(null);
            if (name != null && !categories.contains(name)) categories.add(name);
        }
        for (JsonNode ref : a.path("jobTypes")) {
            String name = state.path(ref.path("__ref").asText()).path("name").asText(null);
            if (name != null && !categories.contains(name)) categories.add(name);
        }
        List<String> regions = new ArrayList<>();
        for (JsonNode r : a.path("regions")) regions.add(r.path("name").asText());
        LocalDate deadline = a.hasNonNull("recruitCloseAt")
                ? Instant.ofEpochMilli(a.get("recruitCloseAt").asLong()).atZone(KST).toLocalDate() : null;
        String typeName = TYPES.getOrDefault(type, "활동(유형 " + type + ")");
        return new Posting("linkareer", id, PostingKind.JOB, url,
                a.path("title").asText(), a.path("organizationName").asText(null),
                typeName + (categories.isEmpty() ? "" : " · " + String.join(", ", categories)),
                List.of(), regions, 0, null, true, deadline, null, null, null);
    }
}
