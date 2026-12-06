package io.github.jin3402.jobradar.collect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 상세 페이지의 schema.org JobPosting(JSON-LD)을 읽는다.
 * 검색엔진용 표준 데이터라 사이트 화면 구조가 바뀌어도 잘 안 깨진다. 캐치·이랜서가 제공한다.
 */
public record JobPostingLd(String title, String description, LocalDate datePosted, LocalDate validThrough,
                           String employmentType, String experience, String organization, List<String> locations) {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern YEARS = Pattern.compile("(\\d+)\\s*년");

    public static Optional<JobPostingLd> from(Document doc) {
        for (Element script : doc.select("script[type=application/ld+json]")) {
            try {
                JsonNode root = JSON.readTree(script.data());
                for (JsonNode n : root.isArray() ? root : List.of(root)) {
                    if ("JobPosting".equals(n.path("@type").asText())) return Optional.of(parse(n));
                }
            } catch (Exception ignored) {
                // 깨진 JSON-LD는 건너뛴다
            }
        }
        return Optional.empty();
    }

    static JobPostingLd parse(JsonNode n) {
        List<String> locations = new ArrayList<>();
        for (JsonNode place : n.path("jobLocation").isArray() ? n.path("jobLocation") : List.of(n.path("jobLocation"))) {
            JsonNode a = place.path("address");
            String loc = (a.path("addressRegion").asText("") + " " + a.path("addressLocality").asText("")).trim();
            if (!loc.isEmpty()) locations.add(loc);
        }
        return new JobPostingLd(
                n.path("title").asText("").trim(),
                n.path("description").asText(null),
                date(n.path("datePosted").asText(null)),
                date(n.path("validThrough").asText(null)),
                joined(n.path("employmentType")),
                joined(n.path("experienceRequirements")),
                n.path("hiringOrganization").path("name").asText(null),
                locations);
    }

    /** "신입" → 0, "경력 9년" → 9, 모르면 null. */
    public Integer minCareerYears() {
        if (experience == null) return null;
        if (experience.contains("신입") && !experience.contains("경력")) return 0;
        Matcher m = YEARS.matcher(experience);
        return m.find() ? Integer.parseInt(m.group(1)) : null;
    }

    public boolean newcomer() {
        return experience != null && experience.contains("신입");
    }

    private static String joined(JsonNode n) {
        if (n.isMissingNode() || n.isNull()) return null;
        if (!n.isArray()) return n.asText();
        List<String> parts = new ArrayList<>();
        n.forEach(x -> parts.add(x.isTextual() ? x.asText() : x.path("name").asText(x.toString())));
        return String.join(", ", parts);
    }

    static LocalDate date(String s) {
        if (s == null || s.length() < 10) return null;
        try {
            return s.length() > 10 ? OffsetDateTime.parse(s.replace("Z", "+00:00").replaceAll("\\.\\d+", ""))
                    .atZoneSameInstant(java.time.ZoneId.of("Asia/Seoul")).toLocalDate() : LocalDate.parse(s);
        } catch (Exception e) {
            try {
                return LocalDate.parse(s.substring(0, 10));
            } catch (Exception e2) {
                return null;
            }
        }
    }
}
