package io.github.jin3402.jobradar.collect;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class RobotsPolicyTest {
    private static final String ROBOTS = """
            User-agent: GPTBot
            Disallow: /

            User-agent: *
            Crawl-delay: 5
            Allow: /project/
            Disallow: /api/
            Disallow: /search
            Allow: /dashboard/b2b
            Disallow: /dashboard/
            """;

    @Test
    void appliesStarGroupLongestMatch() {
        RobotsPolicy policy = new RobotsPolicy(uri -> ROBOTS);
        assertTrue(policy.isAllowed(URI.create("https://a.com/project/1/")));
        assertFalse(policy.isAllowed(URI.create("https://a.com/api/v4/jobs")));
        assertFalse(policy.isAllowed(URI.create("https://a.com/search?q=x")));
        assertTrue(policy.isAllowed(URI.create("https://a.com/dashboard/b2b")));
        assertFalse(policy.isAllowed(URI.create("https://a.com/dashboard/x")));
        assertEquals(Duration.ofSeconds(5), policy.crawlDelay("a.com"));
    }
}
