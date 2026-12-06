package io.github.jin3402.jobradar.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 수집 1회 실행 기록. "자동화가 실제로 매일 돌았는가"를 대시보드에서 확인하는 근거. */
@Entity
@Table(name = "collect_run")
public class CollectRunEntity {

    public enum Trigger { SCHEDULED, STARTUP, MANUAL }

    public enum Status { RUNNING, SUCCESS, PARTIAL, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type")
    private Trigger trigger;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Instant startedAt;
    private Instant finishedAt;
    private int fetchedCount;
    private int newCount;
    private int applyCount;
    private int reviewCount;
    private String sourceSummary;

    protected CollectRunEntity() {
    }

    public static CollectRunEntity start(Trigger trigger, Instant now) {
        CollectRunEntity r = new CollectRunEntity();
        r.trigger = trigger;
        r.status = Status.RUNNING;
        r.startedAt = now;
        return r;
    }

    public void finish(Status status, Instant now, int fetched, int fresh, int apply, int review, String summary) {
        this.status = status;
        this.finishedAt = now;
        this.fetchedCount = fetched;
        this.newCount = fresh;
        this.applyCount = apply;
        this.reviewCount = review;
        this.sourceSummary = summary;
    }

    public Long getId() { return id; }
    public Trigger getTrigger() { return trigger; }
    public Status getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public int getFetchedCount() { return fetchedCount; }
    public int getNewCount() { return newCount; }
    public int getApplyCount() { return applyCount; }
    public int getReviewCount() { return reviewCount; }
    public String getSourceSummary() { return sourceSummary; }
}
