package io.github.jin3402.jobradar.web;

import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.domain.UserStatus;
import io.github.jin3402.jobradar.match.Matcher;
import io.github.jin3402.jobradar.persistence.PostingEntity;
import io.github.jin3402.jobradar.persistence.PostingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 대시보드 조회. 진행 중인 공고는 많아야 수천 건이라 DB에서 기간으로 자른 뒤 나머지 필터는 메모리에서 한다.
 */
@Service
public class PostingQueryService {

    /** decision 필터: NOT_SKIP(기본) / APPLY / REVIEW / SKIP / ALL. status 필터: ACTIVE(기본, 숨김 제외) / INTERESTED / APPLIED / HIDDEN / ALL. */
    public record Filter(String decision, PostingKind kind, String source, String q, boolean onlyNew,
                         boolean onlyWatch, String status, String sort) {}

    private final PostingRepository postings;
    private final JobRadarProperties props;
    private final Clock clock;

    public PostingQueryService(PostingRepository postings, JobRadarProperties props, Clock clock) {
        this.postings = postings;
        this.props = props;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PostingDto> search(Filter f) {
        LocalDate today = LocalDate.now(clock);
        String q = f.q() == null ? "" : f.q().trim().toLowerCase(Locale.ROOT);
        Comparator<PostingDto> order = switch (f.sort() == null ? "score" : f.sort()) {
            case "new" -> Comparator.comparing(PostingDto::firstSeen).reversed()
                    .thenComparing(Comparator.comparingInt(PostingDto::score).reversed());
            case "deadline" -> Comparator.comparing(PostingDto::deadline, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparingInt(PostingDto::score).reversed();
        };
        return postings.findActive(today, today.minusDays(props.collect().activeDays())).stream()
                .map(e -> PostingDto.of(e, today, isWatched(e)))
                .filter(d -> decisionMatches(f.decision(), d.decision()))
                .filter(d -> statusMatches(f.status(), d.status()))
                .filter(d -> f.kind() == null || d.kind() == f.kind())
                .filter(d -> f.source() == null || f.source().isBlank() || d.source().equals(f.source()))
                .filter(d -> !f.onlyNew() || d.isNew())
                .filter(d -> !f.onlyWatch() || d.watched())
                .filter(d -> q.isEmpty() || haystack(d).contains(q))
                .sorted(order)
                .toList();
    }

    private boolean isWatched(PostingEntity e) {
        return e.getCompany() != null && props.profile().watchCompanies().stream()
                .anyMatch(w -> Matcher.isCompany(e.getCompany(), w));
    }

    private static boolean decisionMatches(String filter, Decision d) {
        if (filter == null || filter.isBlank() || filter.equals("NOT_SKIP")) return d != Decision.SKIP;
        return filter.equals("ALL") || filter.equals(d.name());
    }

    private static boolean statusMatches(String filter, UserStatus s) {
        if (filter == null || filter.isBlank() || filter.equals("ACTIVE")) return s != UserStatus.HIDDEN;
        return filter.equals("ALL") || filter.equals(s.name());
    }

    private static String haystack(PostingDto d) {
        return String.join(" ", d.title() == null ? "" : d.title(), d.company() == null ? "" : d.company(),
                d.category() == null ? "" : d.category(), String.join(" ", d.skills())).toLowerCase(Locale.ROOT);
    }
}
