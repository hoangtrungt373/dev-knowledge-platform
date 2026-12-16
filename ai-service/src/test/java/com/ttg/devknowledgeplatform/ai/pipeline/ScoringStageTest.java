package com.ttg.devknowledgeplatform.ai.pipeline;

import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.chunk;
import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.context;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ttg.devknowledgeplatform.ai.config.RetrievalConfig;
import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;

/** Characterizes {@link ScoringStage}: threshold filtering, ordering and the abort path. */
class ScoringStageTest {

    private ScoringStage stage;

    @BeforeEach
    void setUp() {
        RetrievalConfig retrieval = new RetrievalConfig();
        retrieval.setSimilarityThreshold(0.50f);
        stage = new ScoringStage(retrieval);
    }

    @Test
    void keepsOnlyChunksAtOrAboveThresholdSortedBestFirst() {
        RagPipelineContext ctx = context();
        ctx.setCandidates(List.of(chunk(1, 0.55f), chunk(2, 0.30f), chunk(3, 0.70f)));

        stage.process(ctx);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getScoredChunks())
                .extracting(sc -> sc.chunk().getContentItemId())
                .containsExactly(3, 1);
    }

    @Test
    void abortsWithNoContextAnswerWhenNothingClearsThreshold() {
        RagPipelineContext ctx = context();
        ctx.setCandidates(List.of(chunk(1, 0.40f), chunk(2, 0.20f)));

        stage.process(ctx);

        assertThat(ctx.isAborted()).isTrue();
        assertThat(ctx.getAbortReason()).isEqualTo(RagPipelineContext.NO_CONTEXT_ANSWER);
        assertThat(ctx.getScoredChunks()).isNull();
    }

    @Test
    void effectiveThresholdFromAnomalyStageOverridesConfiguredDefault() {
        RagPipelineContext ctx = context();
        ctx.setEffectiveSimilarityThreshold(0.60f);
        ctx.setCandidates(List.of(chunk(1, 0.55f), chunk(2, 0.65f)));

        stage.process(ctx);

        assertThat(ctx.getScoredChunks())
                .extracting(sc -> sc.chunk().getContentItemId())
                .containsExactly(2);
    }

    @Test
    void chunkExactlyAtThresholdIsKept() {
        RagPipelineContext ctx = context();
        ctx.setCandidates(List.of(chunk(1, 0.50f)));

        stage.process(ctx);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getScoredChunks()).hasSize(1);
    }
}
