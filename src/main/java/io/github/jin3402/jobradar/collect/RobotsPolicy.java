package io.github.jin3402.jobradar.collect;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * robots.txt의 "User-agent: *" 그룹만 해석하는 간단한 구현.
 * 가장 긴 접두사 규칙이 이긴다 (Google 방식). 와일드카드(*)는 접두사 끝 처리만 지원한다.
 */
public class RobotsPolicy {

    @FunctionalInterface
    public interface Loader {
        String load(URI robotsUri) throws IOException;
    }

    record Rule(String prefix, boolean allow) {}

    record Rules(List<Rule> rules, Duration crawlDelay) {}

    private final Loader loader;
    private final Map<String, Rules> cache = new ConcurrentHashMap<>();

    public RobotsPolicy(Loader loader) {
        this.loader = loader;
    }

    public boolean isAllowed(URI uri) {
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        Rule best = null;
        for (Rule r : rulesFor(uri).rules()) {
            if (path.startsWith(r.prefix()) && (best == null || r.prefix().length() > best.prefix().length()
                    || (r.prefix().length() == best.prefix().length() && r.allow()))) {
                best = r;
            }
        }
        return best == null || best.allow();
    }

    public Duration crawlDelay(String host) {
        Rules r = cache.get(host);
        return r == null ? null : r.crawlDelay();
    }

    private Rules rulesFor(URI uri) {
        return cache.computeIfAbsent(uri.getHost(), host -> {
            try {
                return parse(loader.load(URI.create(uri.getScheme() + "://" + host + "/robots.txt")));
            } catch (IOException e) {
                return new Rules(List.of(), null); // robots.txt가 없으면 전부 허용
            }
        });
    }

    static Rules parse(String body) {
        List<Rule> rules = new ArrayList<>();
        Duration delay = null;
        boolean inStarGroup = false;
        boolean lastWasAgent = false;
        for (String raw : body.split("\\R")) {
            String line = raw.replaceAll("#.*", "").trim();
            if (line.isEmpty()) continue;
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            String key = line.substring(0, colon).trim().toLowerCase();
            String value = line.substring(colon + 1).trim();
            switch (key) {
                case "user-agent" -> {
                    boolean star = value.equals("*");
                    inStarGroup = lastWasAgent ? inStarGroup || star : star;
                    lastWasAgent = true;
                    continue;
                }
                case "allow", "disallow" -> {
                    if (inStarGroup && !value.isEmpty()) {
                        String prefix = value.endsWith("*") ? value.substring(0, value.length() - 1) : value;
                        prefix = prefix.replace("$", "");
                        rules.add(new Rule(prefix, key.equals("allow")));
                    }
                }
                case "crawl-delay" -> {
                    if (inStarGroup) {
                        try {
                            delay = Duration.ofMillis((long) (Double.parseDouble(value) * 1000));
                        } catch (NumberFormatException ignored) {
                            // 무시
                        }
                    }
                }
                default -> { }
            }
            lastWasAgent = false;
        }
        return new Rules(rules, delay);
    }
}
