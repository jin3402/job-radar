package io.github.jin3402.jobradar.config;

import io.github.jin3402.jobradar.match.MatchingProfile;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/** application.yml의 jobradar.* 설정 전체. */
@ConfigurationProperties("jobradar")
public record JobRadarProperties(MatchingProfile profile, Collect collect, Alerts alerts, Admin admin) {

    /**
     * @param cron            수집 시각 (Asia/Seoul). 기본 매일 08:00
     * @param runOnStartup    서버 시작 시 오늘 수집 기록이 없으면 바로 한 번 수집
     * @param enabledSources  비어 있으면 전부, 아니면 이 id만 수집
     * @param detailLimitPerSource 상세 페이지를 하나씩 열어야 하는 소스(잡다·캐치·이랜서·링커리어)의 하루 상한
     * @param activeDays      대시보드에 보일 공고: 마지막으로 확인된 지 n일 이내
     */
    public record Collect(
            @DefaultValue("0 0 8 * * *") String cron,
            @DefaultValue("true") boolean runOnStartup,
            @DefaultValue("2") int sinceDays,
            @DefaultValue("100") int limitPerSource,
            @DefaultValue("1500ms") Duration defaultDelay,
            @DefaultValue("10") int jumpitMaxPages,
            List<String> enabledSources,
            String saraminAccessKey,
            String worknetKey,
            @DefaultValue("https://www.work24.go.kr/cm/openApi/call/wk/callOpenApiSvcInfo210L01.do") String worknetUrl,
            @DefaultValue("authKey") String worknetKeyParam,
            @DefaultValue("40") int detailLimitPerSource,
            @DefaultValue("14") int activeDays) {
        public Collect {
            enabledSources = enabledSources == null ? List.of() : List.copyOf(enabledSources);
        }

        public boolean isSourceEnabled(String id) {
            return enabledSources.isEmpty() || enabledSources.contains(id);
        }
    }

    /**
     * @param webhookUrl   Discord/Slack Incoming Webhook (선택)
     * @param dashboardUrl 알림에 붙일 대시보드 주소 (선택)
     * @param inboxDir     APPLY 공고를 02_jd/inbox 형식으로 떨굴 폴더 (선택, 로컬 실행용)
     */
    public record Alerts(String webhookUrl, String dashboardUrl, String inboxDir) {}

    /** 대시보드 로그인 계정. password가 비어 있으면 시작할 때 임시 비밀번호를 만들어 로그에 한 번 찍는다. */
    public record Admin(@DefaultValue("admin") String username, String password) {}
}
