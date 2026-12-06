package io.github.jin3402.jobradar.persistence;

import io.github.jin3402.jobradar.domain.ApplyChannel;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.domain.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "posting")
public class PostingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String source;
    private String externalId;
    @Enumerated(EnumType.STRING)
    private PostingKind kind;
    private String url;
    private String title;
    private String company;
    private String category;
    @Convert(converter = StringListConverter.class)
    private List<String> skills;
    @Convert(converter = StringListConverter.class)
    private List<String> locations;
    private Integer minCareer;
    private Integer maxCareer;
    private boolean newcomer;
    private LocalDate deadline;
    private String budget;
    private String duration;
    private String summary;
    @Enumerated(EnumType.STRING)
    private ApplyChannel applyChannel;
    private int score;
    @Enumerated(EnumType.STRING)
    private Decision decision;
    @Convert(converter = StringListConverter.class)
    @Column(name = "matched")
    private List<String> matchedSkills;
    @Convert(converter = StringListConverter.class)
    private List<String> reasons;
    @Enumerated(EnumType.STRING)
    private UserStatus userStatus = UserStatus.NONE;
    private LocalDate firstSeen;
    private LocalDate lastSeen;

    protected PostingEntity() {
    }

    public static PostingEntity firstSeen(MatchResult r, LocalDate today) {
        PostingEntity e = new PostingEntity();
        e.source = r.posting().source();
        e.externalId = r.posting().externalId();
        e.firstSeen = today;
        e.apply(r, today);
        return e;
    }

    /** 다시 수집됐을 때 공고 내용·점수만 갱신. 처음 본 날과 내 상태(userStatus)는 유지한다. */
    public void apply(MatchResult r, LocalDate today) {
        Posting p = r.posting();
        kind = p.kind();
        url = p.url();
        title = cut(p.title(), 500);
        company = cut(p.company(), 300);
        category = cut(p.category(), 300);
        skills = p.skills();
        locations = p.locations();
        minCareer = p.minCareer();
        maxCareer = p.maxCareer();
        newcomer = p.newcomer();
        deadline = p.deadline();
        budget = cut(p.budget(), 200);
        duration = cut(p.duration(), 200);
        summary = cut(p.summary(), 2000);
        applyChannel = p.applyChannel();
        score = r.score();
        decision = r.decision();
        matchedSkills = r.matchedSkills();
        reasons = r.reasons();
        lastSeen = today;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    public Posting toPosting() {
        return new Posting(source, externalId, kind, url, title, company, category, skills, locations,
                minCareer, maxCareer, newcomer, deadline, budget, duration, summary, applyChannel);
    }

    public Long getId() { return id; }
    public String getSource() { return source; }
    public PostingKind getKind() { return kind; }
    public String getUrl() { return url; }
    public String getTitle() { return title; }
    public String getCompany() { return company; }
    public String getCategory() { return category; }
    public List<String> getSkills() { return skills; }
    public List<String> getLocations() { return locations; }
    public Integer getMinCareer() { return minCareer; }
    public Integer getMaxCareer() { return maxCareer; }
    public boolean isNewcomer() { return newcomer; }
    public LocalDate getDeadline() { return deadline; }
    public String getBudget() { return budget; }
    public String getDuration() { return duration; }
    public String getSummary() { return summary; }
    public ApplyChannel getApplyChannel() { return applyChannel == null ? ApplyChannel.defaultFor(source) : applyChannel; }
    public int getScore() { return score; }
    public Decision getDecision() { return decision; }
    public List<String> getMatchedSkills() { return matchedSkills; }
    public List<String> getReasons() { return reasons; }
    public UserStatus getUserStatus() { return userStatus; }
    public LocalDate getFirstSeen() { return firstSeen; }
    public LocalDate getLastSeen() { return lastSeen; }

    public void setUserStatus(UserStatus userStatus) { this.userStatus = userStatus; }
}
