package io.github.jin3402.jobradar.collect;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** sitemap.xml에서 (URL, lastmod)를 읽어 최근 것부터 고른다. 위시켓·잡다·이랜서가 공통으로 쓴다. */
public final class SitemapReader {

    public record Entry(String url, LocalDate lastmod) {}

    private SitemapReader() {
    }

    public static List<Entry> parse(String xml) {
        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        List<Entry> out = new ArrayList<>();
        for (Element url : doc.select("url")) {
            Element loc = url.selectFirst("loc");
            if (loc == null) continue;
            Element lm = url.selectFirst("lastmod");
            out.add(new Entry(loc.text().trim(), lm == null ? null : JobPostingLd.date(lm.text().trim())));
        }
        return out;
    }

    /** urlFilter에 맞고 lastmod가 since 이후인 항목을 최신순으로 최대 limit개. */
    public static List<Entry> recent(List<Entry> all, Predicate<String> urlFilter, LocalDate since, int limit) {
        return all.stream()
                .filter(e -> urlFilter.test(e.url()))
                .filter(e -> e.lastmod() != null && !e.lastmod().isBefore(since))
                .sorted(Comparator.comparing(Entry::lastmod).reversed())
                .limit(limit)
                .toList();
    }
}
