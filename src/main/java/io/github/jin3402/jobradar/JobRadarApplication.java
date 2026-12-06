package io.github.jin3402.jobradar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * job-radar 서버. 매일 정해진 시각에 채용·외주 플랫폼을 수집하고, 내 이력 기준으로 점수를 매겨
 * 로그인한 사람만 볼 수 있는 대시보드와 알림으로 보여준다.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class JobRadarApplication {
    public static void main(String[] args) {
        SpringApplication.run(JobRadarApplication.class, args);
    }
}
