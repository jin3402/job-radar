package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.domain.UserStatus;
import io.github.jin3402.jobradar.persistence.CollectRunEntity;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Status;
import io.github.jin3402.jobradar.persistence.CollectRunEntity.Trigger;
import io.github.jin3402.jobradar.persistence.CollectRunRepository;
import io.github.jin3402.jobradar.persistence.PostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollectServiceTest {

    /** 네트워크 없이 파이프라인을 검증하기 위한 가짜 소스. */
    static class FakeSource implements Source {
        final List<Posting> next = new ArrayList<>();
        boolean fail;

        @Override
        public String id() {
            return "fake";
        }

        @Override
        public List<Posting> fetch(LocalDate since, int limit) {
            if (fail) throw new IllegalStateException("blocked");
            return List.copyOf(next);
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        FakeSource fakeSource() {
            return new FakeSource();
        }
    }

    @Autowired CollectService service;
    @Autowired FakeSource fake;
    @Autowired PostingRepository postings;
    @Autowired CollectRunRepository runs;

    static Posting posting(String id, String title, List<String> skills) {
        return new Posting("fake", id, PostingKind.JOB, "https://example.com/" + id, title, "테스트회사", null, skills,
                List.of("서울"), 0, 0, true, null, null, null, null);
    }

    @BeforeEach
    void reset() {
        postings.deleteAll();
        runs.deleteAll();
        fake.next.clear();
        fake.fail = false;
    }

    @Test
    void savesNewPostingsAndDeduplicatesOnNextRun() {
        fake.next.add(posting("1", "AI 백엔드 개발자", List.of("Python", "FastAPI", "React")));
        fake.next.add(posting("2", "영상 편집", List.of("Premiere")));

        CollectRunEntity first = service.run(Trigger.MANUAL);
        assertEquals(Status.SUCCESS, first.getStatus());
        assertEquals(2, first.getNewCount());
        assertEquals(1, first.getApplyCount());

        CollectRunEntity second = service.run(Trigger.MANUAL);
        assertEquals(0, second.getNewCount(), "같은 공고는 다시 신규로 세지 않는다");
        assertEquals(2, postings.count());
    }

    @Test
    void keepsUserStatusWhenRecollected() {
        fake.next.add(posting("1", "AI 백엔드 개발자", List.of("Python", "FastAPI", "React")));
        service.run(Trigger.MANUAL);
        var e = postings.findBySourceAndExternalId("fake", "1").orElseThrow();
        e.setUserStatus(UserStatus.APPLIED);
        postings.save(e);

        service.run(Trigger.MANUAL);
        var again = postings.findBySourceAndExternalId("fake", "1").orElseThrow();
        assertEquals(UserStatus.APPLIED, again.getUserStatus());
        assertEquals(Decision.APPLY, again.getDecision());
    }

    @Test
    void sourceFailureIsRecordedNotThrown() {
        fake.fail = true;
        CollectRunEntity run = service.run(Trigger.MANUAL);
        assertEquals(Status.FAILED, run.getStatus());
        assertTrue(run.getSourceSummary().contains("blocked"));
        assertFalse(service.ranToday(), "실패한 실행은 '오늘 수집함'으로 치지 않는다");
    }
}
