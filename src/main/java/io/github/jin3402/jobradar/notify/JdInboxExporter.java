package io.github.jin3402.jobradar.notify;

import io.github.jin3402.jobradar.domain.MatchResult;
import io.github.jin3402.jobradar.domain.Posting;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * APPLY 공고를 취준 워크스페이스의 02_jd/inbox/회사_직무.md 형식으로 떨군다.
 * 그 뒤 자소서 초안·매칭결과는 기존 /jd-apply 워크플로가 이어서 만든다 (지원 단계의 "반자동" 연결점).
 */
public class JdInboxExporter {

    public static Path export(Path inboxDir, MatchResult r) throws IOException {
        Files.createDirectories(inboxDir);
        Posting p = r.posting();
        String company = p.company() == null || p.company().isBlank() ? p.source() : p.company();
        String name = safe(company) + "_" + safe(p.title()) + ".md";
        Path file = inboxDir.resolve(name);
        if (Files.exists(file)) return file;
        String body = """
                # %s — %s

                - 출처: %s (%s)
                - URL: %s
                - 마감: %s
                - 기술: %s
                - 경력: %s
                - 금액/기간: %s / %s
                - job-radar 점수: %d (%s)

                ## 요약 (수집 원문 일부)
                %s

                > job-radar 자동 수집. 상세 요강은 URL에서 확인 후 /jd-apply로 분석·자소서 작성.
                """.formatted(company, p.title(), p.source(), p.kind(), p.url(),
                p.deadline() == null ? "상시/미기재" : p.deadline(),
                String.join(", ", p.skills()),
                p.newcomer() ? "신입 가능" : p.minCareer() == null ? "미기재" : p.minCareer() + "~" + p.maxCareer() + "년",
                p.budget() == null ? "-" : p.budget(), p.duration() == null ? "-" : p.duration(),
                r.score(), String.join(", ", r.reasons()),
                p.summary() == null ? "(목록에 요약 없음)" : p.summary());
        Files.writeString(file, body);
        return file;
    }

    private static String safe(String s) {
        String v = s == null ? "untitled" : s.replaceAll("[\\\\/:*?\"<>|\\s]+", "").replaceAll("[()\\[\\]㈜]", "");
        return v.length() > 40 ? v.substring(0, 40) : v;
    }
}
