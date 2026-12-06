package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Trigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 매일 정해진 시각(KST)에 수집. 서버가 그 시각에 꺼져 있었다면 다음 시작 때 한 번 보충한다. */
@Component
public class CollectScheduler {
    private static final Logger log = LoggerFactory.getLogger(CollectScheduler.class);

    private final CollectService collect;
    private final JobRadarProperties props;

    public CollectScheduler(CollectService collect, JobRadarProperties props) {
        this.collect = collect;
        this.props = props;
    }

    @Scheduled(cron = "${jobradar.collect.cron:0 0 8 * * *}", zone = "Asia/Seoul")
    public void daily() {
        if (!collect.triggerAsync(Trigger.SCHEDULED)) log.warn("scheduled collect skipped: already running");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        if (props.collect().runOnStartup() && !collect.ranToday()) {
            log.info("no collect run today yet → starting one now");
            collect.triggerAsync(Trigger.STARTUP);
        }
    }
}
