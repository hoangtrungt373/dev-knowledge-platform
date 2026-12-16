package com.ttg.devknowledgeplatform.ai.pipeline;

import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.context;
import static com.ttg.devknowledgeplatform.ai.pipeline.PipelineTestSupport.withSimilarity;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ttg.devknowledgeplatform.ai.config.GuardConfig;
import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;
import com.ttg.devknowledgeplatform.ai.service.CorpusStatisticsService;

/**
 * Characterizes {@link QueryAnomalyStage}'s three bands with the calibrated defaults
 * (hard 0.15, soft 0.25, soft retrieval floor 0.60). The query is the first unit axis, so the
 * centroid's first component is the query-to-centroid similarity.
 */
class QueryAnomalyStageTest {

    private CorpusStatisticsService corpus;
    private QueryAnomalyStage stage;

    @BeforeEach
    void setUp() {
        corpus = mock(CorpusStatisticsService.class);
        GuardConfig guards = new GuardConfig();
        guards.setAnomalyHardThreshold(0.15f);
        guards.setAnomalySoftThreshold(0.25f);
        guards.setAnomalySoftSimilarityThreshold(0.60f);
        guards.setOutOfScopeAnswer("out of scope");
        stage = new QueryAnomalyStage(corpus, guards);
    }

    private RagPipelineContext runWithCentroidSimilarity(float similarity) {
        when(corpus.getCentroidFor(any())).thenReturn(Optional.of(withSimilarity(similarity)));
        RagPipelineContext ctx = context();
        stage.process(ctx);
        return ctx;
    }

    @Test
    void offTopicQueryBelowHardThresholdAborts() {
        RagPipelineContext ctx = runWithCentroidSimilarity(0.10f);

        assertThat(ctx.isAborted()).isTrue();
        assertThat(ctx.getAbortReason()).isEqualTo("out of scope");
    }

    @Test
    void borderlineQueryRaisesTheRetrievalFloorWithoutAborting() {
        RagPipelineContext ctx = runWithCentroidSimilarity(0.20f);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getEffectiveSimilarityThreshold()).isEqualTo(0.60f);
    }

    @Test
    void inDomainQueryIsLeftUntouched() {
        RagPipelineContext ctx = runWithCentroidSimilarity(0.45f);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getEffectiveSimilarityThreshold()).isNull();
    }

    @Test
    void missingCentroidSkipsTheCheck() {
        when(corpus.getCentroidFor(any())).thenReturn(Optional.empty());
        RagPipelineContext ctx = context();

        stage.process(ctx);

        assertThat(ctx.isAborted()).isFalse();
        assertThat(ctx.getEffectiveSimilarityThreshold()).isNull();
    }
}
