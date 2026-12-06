package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.match.Matcher;
import io.github.jin3402.jobradar.notify.JdInboxExporter;
import io.github.jin3402.jobradar.notify.WebhookNotifier;
import io.github.jin3402.jobradar.persistence.CollectRunEntity;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Status;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Trigger;
import io.github.jin3402.jobradar.persistence.CollectRunRepository;
import io.github.jin3402.jobradar.persistence.PostingEntity;
import io.github.jin3402.jobradar.persistence.PostingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 수집 파이프라인: 소스별 수집 → 매칭 → 저장(중복 제거) → 알림.
 * <ul>
 *   <li>한 번에 하나만 돈다 (스케줄과 수동 실행이 겹치면 뒤엣것은 거절)</li>
 *   <li>사이트 하나가 실패해도 나머지는 계속 돌고, 실행 기록에 PARTIAL로 남는다</li>
 *   <li>소스 단위로 트랜잭션을 나눠, 늦게 실패해도 앞 소스 결과는 저장된다</li>
 * </ul>
 */
@Service
public class CollectService {
    private static final Logger log = LoggerFactory.getLogger(CollectService.class);

    private final List<Source> sources;
    private final Matcher matcher;
    private final PostingRepository postings;
    private final CollectRunRepository runs;
    private final WebhookNotifier notifier;
    private final JobRadarProperties props;
    private final TransactionTemplate tx;
    private final ExecutorService executor;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public CollectService(List<Source> sources, Matcher matcher, PostingRepository postings, CollectRunRepository runs,
                          WebhookNotifier notifier, JobRadarProperties props, TransactionTemplate tx,
                          ExecutorService collectExecutor, Clock clock) {
        this.sources = sources;
        this.matcher = matcher;
        this.postings = postings;
        this.runs = runs;
        this.notifier = notifier;
        this.props = props;
        this.tx = tx;
        this.executor = collectExecutor;
        this.clock = clock;
    }

    public boolean isRunning() {
        return running.get();
    }

    /** 백그라운드로 시작. 이미 돌고 있으면 false. */
    public boolean triggerAsync(Trigger trigger) {
        if (!running.compareAndSet(false, true)) return false;
        executor.submit(() -> {
            try {
                runLocked(trigger);
            } finally {
                running.set(false);
            }
        });
        return true;
    }

    /** 동기 실행 (스케줄러·테스트용). 이미 돌고 있으면 null. */
    public CollectRunEntity run(Trigger trigger) {
        if (!running.compareAndSet(false, true)) return null;
        try {
            return runLocked(trigger);
        } finally {
            running.set(false);
        }
    }

    /** 오늘(KST 0시 이후) 성공·부분성공한 실행이 있는지. 서버 재시작 때 중복 수집을 막는다. */
    public boolean ranToday() {
        var midnight = LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant();
        return runs.existsByStartedAtAfterAndStatusNot(midnight, Status.FAILED);
    }

    private CollectRunEntity runLocked(Trigger trigger) {
        CollectRunEntity run = runs.save(CollectRunEntity.start(trigger, clock.instant()));
        LocalDate today = LocalDate.now(clock);
        LocalDate since = today.minusDays(props.collect().sinceDays());
        List<MatchResult> fresh = new ArrayList<>();
        Map<String, String> summary = new LinkedHashMap<>();
        int fetched = 0;
        int failed = 0;
        int attempted = 0;

        for (Source source : sources) {
            if (!props.collect().isSourceEnabled(source.id())) continue;
            if (!source.isEnabled()) {
                summary.put(source.id(), "건너뜀 (API 키 없음)");
                continue;
            }
            attempted++;
            try {
                List<Posting> list = source.fetch(since, props.collect().limitPerSource());
                List<MatchResult> newOnes = tx.execute(status -> save(list, today));
                fetched += list.size();
                fresh.addAll(newOnes);
                summary.put(source.id(), "수집 " + list.size() + " · 신규 " + newOnes.size());
                log.info("{}: fetched {}, new {}", source.id(), list.size(), newOnes.size());
            } catch (Exception e) {
                failed++;
                summary.put(source.id(), "실패: " + e.getMessage());
                log.error("{} failed", source.id(), e);
            }
        }

        Status status = attempted > 0 && failed == attempted ? Status.FAILED : failed > 0 ? Status.PARTIAL : Status.SUCCESS;
        int apply = (int) fresh.stream().filter(r -> r.decision() == Decision.APPLY).count();
        int review = (int) fresh.stream().filter(r -> r.decision() == Decision.REVIEW).count();
        run.finish(status, clock.instant(), fetched, fresh.size(), apply, review, summary.toString());
        runs.save(run);
        log.info("collect {} done: {} new (APPLY {}, REVIEW {})", status, fresh.size(), apply, review);

        afterRun(fresh);
        return run;
    }

    private List<MatchResult> save(List<Posting> list, LocalDate today) {
        List<MatchResult> newOnes = new ArrayList<>();
        for (Posting p : list) {
            MatchResult r = matcher.match(p, today);
            var existing = postings.findBySourceAndExternalId(p.source(), p.externalId());
            if (existing.isPresent()) {
                existing.get().apply(r, today);
            } else {
                postings.save(PostingEntity.firstSeen(r, today));
                newOnes.add(r);
            }
        }
        return newOnes;
    }

    private void afterRun(List<MatchResult> fresh) {
        if (notifier.isEnabled() && !fresh.isEmpty()) {
            try {
                notifier.send(fresh);
            } catch (Exception e) {
                log.warn("webhook failed: {}", e.getMessage());
            }
        }
        String inbox = props.alerts() == null ? null : props.alerts().inboxDir();
        if (inbox != null && !inbox.isBlank()) {
            for (MatchResult r : fresh) {
                if (r.decision() != Decision.APPLY) continue;
                try {
                    JdInboxExporter.export(Path.of(inbox), r);
                } catch (Exception e) {
                    log.warn("inbox export failed: {}", e.getMessage());
                }
            }
        }
    }
}
