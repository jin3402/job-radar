package io.github.jin3402.jobradar.config;

import io.github.jin3402.jobradar.collect.HttpFetcher;
import io.github.jin3402.jobradar.match.Matcher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class AppConfig {

    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Bean
    Clock clock() {
        return Clock.system(KST);
    }

    @Bean
    HttpFetcher httpFetcher(JobRadarProperties props) {
        return new HttpFetcher(props.collect().defaultDelay());
    }

    @Bean
    Matcher matcher(JobRadarProperties props) {
        return new Matcher(props.profile());
    }

    /** 수집은 한 번에 하나만. 수동 실행(API)도 이 스레드에서 돈다. */
    @Bean(destroyMethod = "shutdownNow")
    ExecutorService collectExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "collect");
            t.setDaemon(true);
            return t;
        });
    }
}
