package com.ttg.devknowledgeplatform.ai.pipeline;

import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.chunk;
import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.context;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ttg.devknowledgeplatform.ai.config.GuardConfig;
import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;
import com.ttg.devknowledgeplatform.ai.dto.ScoredChunk;

/** Characterizes {@link EvidenceQualityStage} with the calibrated defaults (min 1 chunk, mean 0.55). */
class EvidenceQualityStageTest {

    private static final String INSUFFICIENT = "not enough evidence";

    private EvidenceQualityStage stage;

    @BeforeEach
    void setUp() {
        GuardConfig guards = new GuardConfig();
        guards.setEvidenceMinChunks(1);
        guards.setEvidenceMeanThreshold(0.55f);
        guards.setEvidenceInsufficientAnswer(INSUFFICIENT);
        stage = new EvidenceQualityStage(guards);
    }

    private static RagPipelineContext withSelected(float... scores) {
        RagPipelineContext ctx = context();
        ctx.setSelectedChunks(java.util.stream.IntStream.range(0, scores.length)
                .mapToObj(i -> new ScoredChunk(chunk(i, scores[i]), scores[i]))
                .toList());
        return ctx;
    }

    @Test
    void passesWhenMeanMeetsThreshold() {
        RagPipelineContext ctx = withSelected(0.60f);

        stage.process(ctx);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getEvidenceMeanScore()).isEqualTo(0.60f);
    }

    @Test
    void abortsWhenMeanBelowThresholdButStillRecordsTheMean() {
        RagPipelineContext ctx = withSelected(0.50f);

        stage.process(ctx);

        assertThat(ctx.isAborted()).isTrue();
        assertThat(ctx.getAbortReason()).isEqualTo(INSUFFICIENT);
        assertThat(ctx.getEvidenceMeanScore()).isEqualTo(0.50f);
    }

    @Test
    void abortsWhenNoChunksSelected() {
        RagPipelineContext ctx = withSelected();
        ctx.setSelectedChunks(List.of());

        stage.process(ctx);

        assertThat(ctx.isAborted()).isTrue();
        assertThat(ctx.getEvidenceMeanScore()).isNull();
    }

    @Test
    void mixedChunksAreJudgedOnTheirMean() {
        RagPipelineContext ctx = withSelected(0.70f, 0.50f); // mean 0.60

        stage.process(ctx);

        assertThat(ctx.isAborted()).isFalse();
    }

    @Test
    void minChunksGuardAbortsRegardlessOfScore() {
        GuardConfig strict = new GuardConfig();
        strict.setEvidenceMinChunks(2);
        strict.setEvidenceMeanThreshold(0.55f);
        strict.setEvidenceInsufficientAnswer(INSUFFICIENT);
        RagPipelineContext ctx = withSelected(0.95f);

        new EvidenceQualityStage(strict).process(ctx);

        assertThat(ctx.isAborted()).isTrue();
    }
}
