package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 워크넷(고용24) 채용정보 Open API. 키가 있어야 동작한다.
 * <ul>
 *   <li>고용24에서 직접 받은 키: 기본 URL 그대로, 파라미터 authKey</li>
 *   <li>공공데이터포털에서 받은 키: jobradar.collect.worknet-url / worknet-key-param 을 포털 안내대로 바꾼다</li>
 * </ul>
 * 공공누리 제4유형(출처표시·비상업·변경금지) → 개인용으로만 쓰고, 대시보드에 "출처: 워크넷"을 남긴다.
 */
@Component
public class WorknetApiSource implements Source {
    private static final Pattern YY_MM_DD = Pattern.compile("(\\d{2,4})-(\\d{2})-(\\d{2})");
    private static final Pattern YEARS = Pattern.compile("(\\d+)\\s*년");

    private final HttpFetcher http;
    private final String key;
    private final String baseUrl;
    private final String keyParam;

    @Autowired
    public WorknetApiSource(HttpFetcher http, JobRadarProperties props) {
        this(http, props.collect().worknetKey(), props.collect().worknetUrl(), props.collect().worknetKeyParam());
    }

    public WorknetApiSource(HttpFetcher http, String key, String baseUrl, String keyParam) {
        this.http = http;
        this.key = key;
        this.baseUrl = baseUrl;
        this.keyParam = keyParam;
    }

    @Override
    public String id() {
        return "worknet";
    }

    @Override
    public boolean isEnabled() {
        return key != null && !key.isBlank();
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        List<Posting> out = new ArrayList<>();
        int display = Math.min(100, limit);
        for (int page = 1; out.size() < limit && page <= 10; page++) {
            String url = baseUrl + "?" + keyParam + "=" + URLEncoder.encode(key, StandardCharsets.UTF_8)
                    + "&callTp=L&returnType=XML&startPage=" + page + "&display=" + display;
            List<Posting> batch = parseList(http.get(url), since);
            if (batch.isEmpty()) break;
            for (Posting p : batch) {
                if (out.size() < limit) out.add(p);
            }
        }
        return out;
    }

    /** 목록 XML(&lt;wanted&gt; 반복) → Posting. since 이전 등록 공고는 뺀다. */
    static List<Posting> parseList(String xml, LocalDate since) {
        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        Element err = doc.selectFirst("error, messageCd");
        if (err != null && doc.select("wanted").isEmpty() && !err.text().isBlank()) {
            throw new IllegalStateException("worknet API 오류: " + doc.text());
        }
        List<Posting> out = new ArrayList<>();
        for (Element w : doc.select("wanted")) {
            LocalDate reg = date(text(w, "regDt"));
            if (reg != null && reg.isBefore(since)) continue;
            String career = text(w, "career");
            Integer min = null;
            if (career != null) {
                Matcher m = YEARS.matcher(career);
                if (m.find()) min = Integer.parseInt(m.group(1));
                else if (career.contains("신입") || career.contains("관계없음")) min = 0;
            }
            String sal = text(w, "salTpNm");
            if (text(w, "sal") != null) sal = (sal == null ? "" : sal + " ") + text(w, "sal");
            out.add(new Posting("worknet", text(w, "wantedAuthNo"), PostingKind.JOB,
                    text(w, "wantedInfoUrl"), text(w, "title"), text(w, "company"),
                    text(w, "indTpNm"), List.of(),
                    text(w, "region") == null ? List.of() : List.of(text(w, "region")),
                    min, null, career != null && (career.contains("신입") || career.contains("관계없음")),
                    date(text(w, "closeDt")), sal, null, null));
        }
        return out;
    }

    private static String text(Element parent, String tag) {
        Element e = parent.selectFirst(tag);
        return e == null || e.text().isBlank() ? null : e.text().trim();
    }

    /** "26-12-31", "2026-12-31" → 날짜. "채용시까지" 등은 null. */
    static LocalDate date(String s) {
        if (s == null) return null;
        Matcher m = YY_MM_DD.matcher(s);
        if (!m.find()) return null;
        int y = Integer.parseInt(m.group(1));
        return LocalDate.of(y < 100 ? 2000 + y : y, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
    }
}
