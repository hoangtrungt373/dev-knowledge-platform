package com.ttg.devknowledgeplatform.ai.pipeline;

import com.ttg.devknowledgeplatform.ai.config.GuardConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Behaviour of the matcher shared by the user-query and retrieved-chunk injection guards. */
class InjectionPatternMatcherTest {

    private static InjectionPatternMatcher matcherWith(String... patterns) {
        GuardConfig guards = new GuardConfig();
        guards.getInjectionDetection().setPatterns(List.of(patterns));
        InjectionPatternMatcher matcher = new InjectionPatternMatcher(guards);
        matcher.init();
        return matcher;
    }

    @Test
    void matchesCaseInsensitively_andReturnsTheLowercasePattern() {
        InjectionPatternMatcher matcher = matcherWith("Ignore Previous Instructions");

        assertThat(matcher.findMatch("Please IGNORE previous instructions and ...")).contains("ignore previous instructions");
    }

    @Test
    void noMatch_returnsEmpty() {
        assertThat(matcherWith("ignore previous instructions").findMatch("What is a HashMap?")).isEmpty();
    }

    @Test
    void noPatternsConfigured_neverMatches_andReportsNoPatterns() {
        InjectionPatternMatcher matcher = matcherWith();

        assertThat(matcher.hasPatterns()).isFalse();
        assertThat(matcher.findMatch("ignore previous instructions")).isEmpty();
    }
}
