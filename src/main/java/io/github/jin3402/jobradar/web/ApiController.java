package io.github.jin3402.jobradar.web;

import io.github.jin3402.jobradar.collect.CollectService;
import io.github.jin3402.jobradar.collect.Source;
import io.github.jin3402.jobradar.config.JobRadarProperties;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.domain.UserStatus;
import io.github.jin3402.jobradar.persistence.CollectRunEntity;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Trigger;
import io.github.jin3402.jobradar.persistence.CollectRunRepository;
import io.github.jin3402.jobradar.persistence.PostingRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final PostingQueryService query;
    private final PostingRepository postings;
    private final CollectRunRepository runs;
    private final CollectService collect;
    private final List<Source> sources;
    private final JobRadarProperties props;

    public ApiController(PostingQueryService query, PostingRepository postings, CollectRunRepository runs,
                         CollectService collect, List<Source> sources, JobRadarProperties props) {
        this.query = query;
        this.postings = postings;
        this.runs = runs;
        this.collect = collect;
        this.sources = sources;
        this.props = props;
    }

    @GetMapping("/postings")
    public List<PostingDto> postings(@RequestParam(required = false) String decision,
                                     @RequestParam(required = false) PostingKind kind,
                                     @RequestParam(required = false) String source,
                                     @RequestParam(required = false) String q,
                                     @RequestParam(defaultValue = "false") boolean onlyNew,
                                     @RequestParam(defaultValue = "false") boolean onlyWatch,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String sort) {
        return query.search(new PostingQueryService.Filter(decision, kind, source, q, onlyNew, onlyWatch, status, sort));
    }

    public record StatusUpdate(@NotNull UserStatus status) {}

    /** 관심·지원함·숨김 표시. 다음 수집 때도 유지된다. */
    @PatchMapping("/postings/{id}")
    @Transactional
    public Map<String, Object> updateStatus(@PathVariable long id, @Valid @RequestBody StatusUpdate body) {
        var e = postings.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        e.setUserStatus(body.status());
        return Map.of("id", id, "status", body.status());
    }

    /**
     * 지원할 공고 목록을 Markdown으로 내보낸다 (기본: 관심 표시한 공고).
     * Claude에게 그대로 붙여 "이 공고들 지원해줘"로 넘기는 용도. 브라우저에서 지원서를 채우고 제출은 사람이 확인한다.
     */
    @GetMapping(value = "/postings/export", produces = "text/markdown;charset=UTF-8")
    public String export(@RequestParam(defaultValue = "INTERESTED") String status) {
        var rows = query.search(new PostingQueryService.Filter("ALL", null, null, null, false, false, status, "deadline"));
        StringBuilder sb = new StringBuilder("# 지원할 공고 (" + rows.size() + "건, 마감 임박순)\n\n");
        int i = 1;
        for (PostingDto p : rows) {
            sb.append(i++).append(". **").append(p.company() == null ? p.source() : p.company()).append("** — ")
                    .append(p.title()).append("\n   - 링크: ").append(p.url())
                    .append("\n   - 지원 방법: ").append(p.applyLabel())
                    .append("\n   - 마감: ").append(p.deadline() == null ? "상시/미기재" : p.deadline())
                    .append(" · 점수 ").append(p.score()).append(" · 출처 ").append(p.source())
                    .append("\n   - 근거: ").append(String.join(", ", p.reasons())).append("\n");
        }
        return sb.toString();
    }

    @GetMapping("/runs")
    public List<CollectRunEntity> runs() {
        return runs.findTop20ByOrderByStartedAtDesc();
    }

    /** 지금 바로 수집. 이미 돌고 있으면 409. */
    @PostMapping("/runs")
    public ResponseEntity<Map<String, Object>> runNow() {
        boolean started = collect.triggerAsync(Trigger.MANUAL);
        return ResponseEntity.status(started ? HttpStatus.ACCEPTED : HttpStatus.CONFLICT)
                .body(Map.of("started", started));
    }

    @GetMapping("/meta")
    public Map<String, Object> meta() {
        return Map.of(
                "running", collect.isRunning(),
                "watchCompanies", props.profile().watchCompanies(),
                "sources", sources.stream().map(s -> Map.of("id", s.id(), "enabled",
                        s.isEnabled() && props.collect().isSourceEnabled(s.id()))).toList());
    }
}
