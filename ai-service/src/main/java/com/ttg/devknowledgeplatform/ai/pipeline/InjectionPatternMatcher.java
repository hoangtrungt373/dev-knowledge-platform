package com.ttg.devknowledgeplatform.ai.pipeline;

import com.ttg.devknowledgeplatform.ai.config.GuardConfig;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Case-insensitive substring matcher for the configured prompt-injection phrases
 * ({@code app.ai.guards.injection-detection.patterns}). Shared by {@link PromptGuardStage} (the user
 * query) and {@link RetrievedContentGuardStage} (every retrieved chunk), which previously each
 * re-lowercased the whole pattern list on every call — once per chunk in the second case.
 *
 * <p>Patterns are lowercased once at startup. They are bound from configuration and never change at
 * runtime, so caching them is safe.
 */
@Component
@RequiredArgsConstructor
public class InjectionPatternMatcher {

    private final GuardConfig guards;

    private List<String> lowerCasePatterns = List.of();

    /** Caches the lowercase form of every configured pattern. */
    @PostConstruct
    void init() {
        lowerCasePatterns = guards.getInjectionDetection().getPatterns().stream()
                .map(String::toLowerCase)
                .toList();
    }

    /**
     * Finds the first configured pattern contained in the given text.
     *
     * @param text text to scan; compared case-insensitively
     * @return the matching pattern in lowercase, or empty if none matches (or none are configured)
     */
    public Optional<String> findMatch(String text) {
        if (lowerCasePatterns.isEmpty()) {
            return Optional.empty();
        }
        String lower = text.toLowerCase();
        return lowerCasePatterns.stream().filter(lower::contains).findFirst();
    }

    /**
     * Whether any pattern is configured at all, letting callers skip scanning work entirely.
     *
     * @return {@code true} when at least one pattern is configured
     */
    public boolean hasPatterns() {
        return !lowerCasePatterns.isEmpty();
    }
}
