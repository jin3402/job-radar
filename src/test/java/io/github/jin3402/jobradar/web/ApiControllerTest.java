package io.github.jin3402.jobradar.web;

import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.match.Matcher;
import io.github.jin3402.jobradar.persistence.PostingEntity;
import io.github.jin3402.jobradar.persistence.PostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiControllerTest {

    @Autowired MockMvc mvc;
    @Autowired PostingRepository postings;
    @Autowired Matcher matcher;
    @Autowired java.time.Clock clock; // 앱과 같은 KST 시계 (CI는 UTC라 자정 근처에 날짜가 갈린다)

    long id;

    @BeforeEach
    void seed() {
        postings.deleteAll();
        Posting p = new Posting("fake", "9", PostingKind.JOB, "https://example.com/9", "AI 백엔드 개발자", "토스씨엑스",
                null, List.of("Python", "React"), List.of(), 0, 0, true, null, null, null, null);
        MatchResult r = matcher.match(p, LocalDate.now(clock));
        id = postings.save(PostingEntity.firstSeen(r, LocalDate.now(clock))).getId();
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/postings")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void listsActivePostingsWithWatchFlag() throws Exception {
        mvc.perform(get("/api/postings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("AI 백엔드 개발자"))
                .andExpect(jsonPath("$[0].watched").value(true))
                .andExpect(jsonPath("$[0].isNew").value(true));
    }

    @Test
    @WithMockUser
    void hiddenPostingDisappearsFromDefaultList() throws Exception {
        mvc.perform(patch("/api/postings/" + id).with(csrf())
                        .contentType("application/json").content("{\"status\":\"HIDDEN\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/postings")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/postings?status=HIDDEN")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @WithMockUser
    void patchWithoutCsrfIsRejected() throws Exception {
        mvc.perform(patch("/api/postings/" + id).contentType("application/json").content("{\"status\":\"HIDDEN\"}"))
                .andExpect(status().isForbidden());
    }
}
