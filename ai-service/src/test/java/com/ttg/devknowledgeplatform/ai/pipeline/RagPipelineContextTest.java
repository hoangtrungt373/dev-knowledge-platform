package com.ttg.devknowledgeplatform.ai.pipeline;

import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins down {@link RagPipelineContext#getAbortedStage()}, the single source of truth for "which
 * stage aborted" shared by the runner's trace log, the Micrometer tag and the persisted metrics.
 */
class RagPipelineContextTest {

    @Test
    void abortedStage_isEmptyWhenPipelineDidNotAbort() {
        RagPipelineContext ctx = PipelineTestSupport.context();
        ctx.recordSpan("EmbeddingStage", 5, false);

        assertThat(ctx.getAbortedStage()).isEmpty();
    }

    @Test
    void abortedStage_isTheStageWhoseSpanWasFlagged() {
        RagPipelineContext ctx = PipelineTestSupport.context();
        ctx.recordSpan("PromptGuardStage", 1, false);
        ctx.recordSpan("ScoringStage", 2, true);
        ctx.abort("no context");

        assertThat(ctx.getAbortedStage()).contains("ScoringStage");
    }

    @Test
    void abortedStage_isUnknownWhenAbortedWithoutAFlaggedSpan() {
        RagPipelineContext ctx = PipelineTestSupport.context();
        ctx.abort("outside a stage");

        assertThat(ctx.getAbortedStage()).contains("unknown");
    }
}
