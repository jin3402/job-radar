package io.github.jin3402.jobradar.collect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jin3402.jobradar.collect.HttpFetcher;
import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 사람인 공식 오픈 API (https://oapi.saramin.co.kr). jobradar.collect.saramin-access-key(환경변수 SARAMIN_ACCESS_KEY)가 있어야 동작한다.
 * 키는 사람인 오픈API 사이트에서 신청·승인받는다. 키가 없으면 파이프라인이 이 소스를 건너뛴다.
 *
 * <p>job_mid_cd=2 (IT개발·데이터), 등록일순(sort=pd)으로 가져온다.
 * 응답 필드는 공식 가이드 기준이며, 키 발급 후 실제 응답으로 한 번 검증해야 한다.
 */
@Component
public class SaraminApiSource implements Source {
    private static final String URL = "https://oapi.saramin.co.kr/job-search?access-key=%s&job_mid_cd=2&sort=pd&count=%d&start=%d&fields=posting-date,expiration-date,keyword-code,count";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final HttpFetcher http;
    private final String accessKey;
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    public SaraminApiSource(HttpFetcher http, JobRadarProperties props) {
        this(http, props.collect().saraminAccessKey());
    }

    public SaraminApiSource(HttpFetcher http, String accessKey) {
        this.http = http;
        this.accessKey = accessKey;
    }

    @Override
    public String id() {
        return "saramin";
    }

    @Override
    public boolean isEnabled() {
        return accessKey != null && !accessKey.isBlank();
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws IOException {
        List<Posting> out = new ArrayList<>();
        int pageSize = Math.min(limit, 110);
        for (int start = 0; out.size() < limit; start++) {
            String body = http.get(URL.formatted(URLEncoder.encode(accessKey, StandardCharsets.UTF_8), pageSize, start),
                    java.util.Map.of("Accept", "application/json"));
            JsonNode jobs = json.readTree(body).path("jobs").path("job");
            if (!jobs.isArray() || jobs.isEmpty()) break;
            boolean reachedOld = false;
            for (JsonNode j : jobs) {
                LocalDate posted = epochDate(j.path("posting-timestamp"));
                if (posted != null && posted.isBefore(since)) {
                    reachedOld = true;
                    break;
                }
                out.add(parse(j));
                if (out.size() >= limit) break;
            }
            if (reachedOld) break;
        }
        return out;
    }

    static Posting parse(JsonNode j) {
        JsonNode pos = j.path("position");
        String exp = pos.path("experience-level").path("name").asText("");
        Integer min = pos.path("experience-level").hasNonNull("min") ? pos.path("experience-level").get("min").asInt() : null;
        Integer max = pos.path("experience-level").hasNonNull("max") ? pos.path("experience-level").get("max").asInt() : null;
        List<String> skills = Arrays.stream(j.path("keyword").asText("").split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
        return new Posting(
                "saramin", j.path("id").asText(), PostingKind.JOB,
                j.path("url").asText(),
                pos.path("title").asText(),
                j.path("company").path("detail").path("name").asText(),
                pos.path("job-code").path("name").asText(null),
                skills,
                List.of(pos.path("location").path("name").asText("").replace("&gt;", ">")),
                min, max,
                exp.contains("신입"),
                epochDate(j.path("expiration-timestamp")),
                j.path("salary").path("name").asText(null), null, null);
    }

    private static LocalDate epochDate(JsonNode n) {
        if (n == null || n.isMissingNode() || n.asText().isBlank()) return null;
        return Instant.ofEpochSecond(n.asLong()).atZone(KST).toLocalDate();
    }
}
