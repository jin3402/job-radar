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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 점핏(사람인 개발자 채용). 웹 프론트가 쓰는 공개 JSON 목록을 최신 등록순으로 읽는다.
 * 목록 응답에 기술 스택·경력·신입 여부가 다 있어서 상세 페이지를 열 필요가 없다.
 */
@Component
public class JumpitSource implements Source {
    private static final String LIST_URL = "https://jumpit-api.saramin.co.kr/api/positions?sort=reg_dt&highlight=false&page=%d";
    private static final String DETAIL_URL = "https://jumpit.saramin.co.kr/position/%s";

    private final HttpFetcher http;
    private final ObjectMapper json = new ObjectMapper();
    private final int maxPages;

    @Autowired
    public JumpitSource(HttpFetcher http, JobRadarProperties props) {
        this(http, props.collect().jumpitMaxPages());
    }

    public JumpitSource(HttpFetcher http, int maxPages) {
        this.http = http;
        this.maxPages = maxPages;
    }

    @Override
    public String id() {
        return "jumpit";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws IOException {
        List<Posting> out = new ArrayList<>();
        for (int page = 1; page <= maxPages && out.size() < limit; page++) {
            JsonNode positions = json.readTree(http.get(LIST_URL.formatted(page))).path("result").path("positions");
            if (!positions.isArray() || positions.isEmpty()) break;
            for (JsonNode p : positions) {
                if (out.size() >= limit) break;
                out.add(parse(p));
            }
        }
        return out;
    }

    static Posting parse(JsonNode p) {
        String id = p.path("id").asText();
        boolean alwaysOpen = p.path("alwaysOpen").asBoolean(false);
        LocalDate deadline = null;
        String closedAt = p.path("closedAt").asText("");
        if (!alwaysOpen && closedAt.length() >= 10) {
            deadline = LocalDateTime.parse(closedAt).toLocalDate();
        }
        return new Posting(
                "jumpit", id, PostingKind.JOB,
                DETAIL_URL.formatted(id),
                p.path("title").asText(),
                p.path("companyName").asText(),
                p.path("jobCategory").asText(null),
                texts(p.path("techStacks")),
                texts(p.path("locations")),
                p.hasNonNull("minCareer") ? p.get("minCareer").asInt() : null,
                p.hasNonNull("maxCareer") ? p.get("maxCareer").asInt() : null,
                p.path("newcomer").asBoolean(false),
                deadline, null, null, null);
    }

    private static List<String> texts(JsonNode arr) {
        List<String> out = new ArrayList<>();
        arr.forEach(n -> out.add(n.asText()));
        return out;
    }
}
