package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.collect.HttpFetcher;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.slf4j.Logger;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 위시켓 외주 프로젝트.
 * robots.txt가 공개한 sitemap-project.xml에서 최근 lastmod 프로젝트 URL을 고르고,
 * 비로그인으로 보이는 상세 페이지(제목·기술·기간·금액·마감일·소개 앞부분)만 파싱한다.
 * robots.txt의 Crawl-delay: 5를 지킨다.
 */
@Component
public class WishketSource implements Source {
    private static final Logger log = LoggerFactory.getLogger(WishketSource.class);
    private static final String SITEMAP = "https://www.wishket.com/sitemap-project.xml";
    private static final Pattern ID = Pattern.compile("/project/(\\d+)/?");
    private static final Pattern YEARS = Pattern.compile("(\\d+)\\s*~\\s*(\\d+)\\s*년");
    private static final DateTimeFormatter DOT_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private final HttpFetcher http;

    public WishketSource(HttpFetcher http) {
        this.http = http;
        http.setHostDelay("www.wishket.com", Duration.ofSeconds(5));
        http.setHostDelay("project.wishket.com", Duration.ofSeconds(5));
    }

    @Override
    public String id() {
        return "wishket";
    }

    @Override
    public List<Posting> fetch(LocalDate since, int limit) throws Exception {
        Document sitemap = Jsoup.parse(http.get(SITEMAP), "", Parser.xmlParser());
        List<String> urls = new ArrayList<>();
        for (Element url : sitemap.select("url")) {
            String lastmod = url.selectFirst("lastmod") == null ? "" : url.selectFirst("lastmod").text();
            if (lastmod.length() >= 10 && !LocalDate.parse(lastmod.substring(0, 10)).isBefore(since)) {
                urls.add(url.selectFirst("loc").text());
            }
            if (urls.size() >= limit) break;
        }
        log.info("wishket: {} recent project urls since {}", urls.size(), since);
        List<Posting> out = new ArrayList<>();
        for (String url : urls) {
            try {
                Posting p = parseDetail(url, http.get(url));
                if (p != null) out.add(p);
            } catch (Exception e) {
                log.warn("wishket detail failed {}: {}", url, e.getMessage());
            }
        }
        return out;
    }

    /** 상세 HTML → Posting. 모집 마감된 프로젝트는 null. */
    static Posting parseDetail(String url, String html) {
        Document doc = Jsoup.parse(html, url);
        String text = doc.body().text();
        if (text.contains("모집 완료") && !text.contains("모집 중")) return null;

        Matcher idm = ID.matcher(url);
        String id = idm.find() ? idm.group(1) : url;
        Element h1 = doc.selectFirst("h1");
        String title = h1 != null ? h1.text() : doc.title().replaceAll("\\s*[·|]\\s*위시켓.*$", "");

        List<String> skills = new ArrayList<>();
        for (Element chip : doc.select("[data-testid=design-system-skill-chip] span")) {
            skills.add(chip.text().replaceAll("\\s*·.*$", "").trim());
        }

        String level = labelValue(doc, "경력");
        Integer minCareer = null;
        Integer maxCareer = null;
        if (level != null) {
            Matcher m = YEARS.matcher(level);
            if (m.find()) {
                minCareer = Integer.parseInt(m.group(1));
                maxCareer = Integer.parseInt(m.group(2));
            }
        }

        LocalDate deadline = null;
        String deadlineText = labelValue(doc, "모집 마감일:");
        if (deadlineText != null) {
            Matcher m = Pattern.compile("(\\d{4}\\.\\d{2}\\.\\d{2})").matcher(deadlineText);
            if (m.find()) deadline = LocalDate.parse(m.group(1), DOT_DATE);
        }

        Element desc = doc.selectFirst("meta[name=description]");
        String location = labelValue(doc, "근무 위치");
        return new Posting(
                "wishket", id, PostingKind.FREELANCE, url, title, null,
                labelValue(doc, "레벨"),
                skills,
                location == null ? List.of() : List.of(location),
                minCareer, maxCareer, minCareer != null && minCareer == 0,
                deadline,
                labelValue(doc, "예상 금액"),
                labelValue(doc, "예상 기간"),
                desc == null ? null : desc.attr("content").trim());
    }

    /**
     * "라벨" 텍스트만 가진 요소를 찾고, 그 라벨을 감싼 가장 가까운 컨테이너에서 라벨을 뺀 나머지를 값으로 본다.
     * 위시켓은 Tailwind 클래스만 쓰고 의미 있는 class/id가 없어서 텍스트 라벨 기준으로 찾는다.
     */
    static String labelValue(Document doc, String label) {
        for (Element el : doc.getElementsMatchingOwnText("^\\s*" + Pattern.quote(label) + "\\s*$")) {
            Element container = el.parent();
            while (container != null && container.text().trim().equals(el.text().trim())) {
                container = container.parent();
            }
            if (container == null) continue;
            String value = container.text().trim().substring(container.text().trim().indexOf(el.text().trim()) + el.text().trim().length()).trim();
            if (!value.isEmpty() && value.length() < 200) return value;
        }
        return null;
    }
}
