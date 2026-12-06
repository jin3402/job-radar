package io.github.jin3402.jobradar.collect;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 예의 바른 HTTP 클라이언트.
 * <ul>
 *   <li>호스트별 최소 요청 간격(crawl-delay)을 지킨다</li>
 *   <li>robots.txt가 막은 경로는 요청하지 않는다</li>
 *   <li>429·5xx는 지수 백오프로 최대 3번 재시도한다</li>
 * </ul>
 * 봇 차단(403, CAPTCHA)은 우회하지 않고 그대로 실패로 돌려준다.
 */
public class HttpFetcher {
    private static final Logger log = LoggerFactory.getLogger(HttpFetcher.class);
    public static final String USER_AGENT = "job-radar/0.1 (+https://github.com/jin3402/job-radar; personal job alert bot)";
    private static final int MAX_ATTEMPTS = 3;

    private final HttpClient client;
    private final RobotsPolicy robots;
    private final Duration defaultDelay;
    private final Map<String, Long> lastRequestAt = new ConcurrentHashMap<>();
    private final Map<String, Duration> hostDelays = new ConcurrentHashMap<>();

    public HttpFetcher(Duration defaultDelay) {
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.defaultDelay = defaultDelay;
        this.robots = new RobotsPolicy(this::rawGet);
    }

    /** 사이트가 robots.txt에 적은 Crawl-delay 등을 반영해 호스트별 간격을 지정. */
    public void setHostDelay(String host, Duration delay) {
        hostDelays.put(host, delay);
    }

    public String get(String url) throws IOException {
        return get(url, Map.of());
    }

    public String get(String url, Map<String, String> headers) throws IOException {
        URI uri = URI.create(url);
        if (!robots.isAllowed(uri)) {
            throw new IOException("robots.txt disallows " + url);
        }
        Duration robotsDelay = robots.crawlDelay(uri.getHost());
        if (robotsDelay != null) hostDelays.merge(uri.getHost(), robotsDelay, (a, b) -> a.compareTo(b) >= 0 ? a : b);

        IOException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            throttle(uri.getHost());
            HttpResponse<String> res = send(uri, headers);
            int code = res.statusCode();
            if (code >= 200 && code < 300) return res.body();
            last = new IOException("HTTP " + code + " for " + url);
            if (code != 429 && code < 500) break; // 4xx(403 포함)는 재시도하지 않는다
            sleep(Duration.ofSeconds(2L << attempt));
            log.warn("retry {}/{} {} ({})", attempt, MAX_ATTEMPTS, url, code);
        }
        throw last;
    }

    /** robots.txt 자체를 받을 때 쓰는, 정책 검사 없는 요청. */
    String rawGet(URI uri) throws IOException {
        throttle(uri.getHost());
        HttpResponse<String> res = send(uri, Map.of());
        return res.statusCode() == 200 ? res.body() : "";
    }

    private HttpResponse<String> send(URI uri, Map<String, String> headers) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "ko-KR,ko;q=0.9");
        headers.forEach(b::header);
        try {
            return client.send(b.GET().build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    private synchronized void throttle(String host) {
        Duration delay = hostDelays.getOrDefault(host, defaultDelay);
        long now = System.currentTimeMillis();
        long prev = lastRequestAt.getOrDefault(host, 0L);
        long wait = prev + delay.toMillis() - now;
        if (wait > 0) sleep(Duration.ofMillis(wait));
        lastRequestAt.put(host, System.currentTimeMillis());
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
