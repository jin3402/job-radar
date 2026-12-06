package io.github.jin3402.jobradar.notify;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.MatchResult;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Discord 또는 Slack Incoming Webhook으로 요약을 보낸다. URL은 jobradar.alerts.webhook-url (환경변수 JOBRADAR_WEBHOOK_URL).
 * Discord는 {"content": ...}, Slack은 {"text": ...}를 받으므로 URL로 구분한다.
 */
@Component
public class WebhookNotifier {
    private final String url;
    private final String dashboardUrl;

    public WebhookNotifier(JobRadarProperties props) {
        this.url = props.alerts() == null ? null : props.alerts().webhookUrl();
        this.dashboardUrl = props.alerts() == null ? null : props.alerts().dashboardUrl();
    }

    public boolean isEnabled() {
        return url != null && !url.isBlank();
    }

    public void send(List<MatchResult> fresh) throws Exception {
        List<MatchResult> top = fresh.stream().filter(r -> r.decision() != Decision.SKIP)
                .sorted(Comparator.comparingInt(MatchResult::score).reversed()).limit(10).toList();
        StringBuilder sb = new StringBuilder("📡 job-radar: 새 공고 ").append(fresh.size()).append("건 중 추천 ")
                .append(top.size()).append("건\n");
        for (MatchResult r : top) {
            var p = r.posting();
            sb.append(r.decision() == Decision.APPLY ? "✅ " : "🤔 ").append(r.score()).append("점 ")
                    .append(p.company() == null ? "[" + p.source() + "]" : p.company()).append(" — ")
                    .append(p.title()).append("\n<").append(p.url()).append(">\n");
        }
        if (dashboardUrl != null && !dashboardUrl.isBlank()) sb.append("전체 보기: ").append(dashboardUrl);
        String text = sb.length() > 1900 ? sb.substring(0, 1900) : sb.toString();
        String key = url.contains("discord") ? "content" : "text";
        String body = new ObjectMapper().writeValueAsString(Map.of(key, text));
        HttpResponse<String> res = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() >= 300) throw new IllegalStateException("webhook HTTP " + res.statusCode());
    }
}
