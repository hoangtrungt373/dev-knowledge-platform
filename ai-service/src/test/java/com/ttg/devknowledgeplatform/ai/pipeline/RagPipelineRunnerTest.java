package com.ttg.devknowledgeplatform.ai.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.ttg.devknowledgeplatform.ai.dto.RagFilter;
import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;

/** Characterizes {@link RagPipelineRunner}: fixed stage order and stop-on-first-abort. */
class RagPipelineRunnerTest {

    private PromptGuardStage promptGuard;
    private ContextualizationStage contextualization;
    private EmbeddingStage embedding;
    private QueryAnomalyStage queryAnomaly;
    private RetrievalStage retrieval;
    private ScoringStage scoring;
    private RetrievalAnomalyStage retrievalAnomaly;
    private MmrStage mmr;
    private RetrievedContentGuardStage contentGuard;
    private EvidenceQualityStage evidence;
    private MessageBuildingStage messageBuilding;
    private RagPipelineRunner runner;

    @BeforeEach
    void setUp() {
        promptGuard = mock(PromptGuardStage.class);
        contextualization = mock(ContextualizationStage.class);
        embedding = mock(EmbeddingStage.class);
        queryAnomaly = mock(QueryAnomalyStage.class);
        retrieval = mock(RetrievalStage.class);
        scoring = mock(ScoringStage.class);
        retrievalAnomaly = mock(RetrievalAnomalyStage.class);
        mmr = mock(MmrStage.class);
        contentGuard = mock(RetrievedContentGuardStage.class);
        evidence = mock(EvidenceQualityStage.class);
        messageBuilding = mock(MessageBuildingStage.class);
        runner = new RagPipelineRunner(promptGuard, contextualization, embedding, queryAnomaly, retrieval,
                scoring, retrievalAnomaly, mmr, contentGuard, evidence, messageBuilding);
        runner.init();
    }

    private static RagPipelineContext ctx() {
        return new RagPipelineContext("q", null, RagFilter.none());
    }

    @Test
    void runsEveryStageInOrderWhenNothingAborts() {
        RagPipelineContext ctx = ctx();

        runner.run(ctx);

        InOrder order = inOrder(promptGuard, contextualization, embedding, queryAnomaly, retrieval, scoring,
                retrievalAnomaly, contentGuard, mmr, evidence, messageBuilding);
        order.verify(promptGuard).execute(ctx);
        order.verify(contextualization).execute(ctx);
        order.verify(embedding).execute(ctx);
        order.verify(queryAnomaly).execute(ctx);
        order.verify(retrieval).execute(ctx);
        order.verify(scoring).execute(ctx);
        order.verify(retrievalAnomaly).execute(ctx);
        order.verify(contentGuard).execute(ctx);
        order.verify(mmr).execute(ctx);
        order.verify(evidence).execute(ctx);
        order.verify(messageBuilding).execute(ctx);
        assertThat(ctx.isAborted()).isFalse();
    }

    @Test
    void stopsAtTheFirstAbortAndSkipsLaterStages() {
        doAnswer(inv -> {
            ((RagPipelineContext) inv.getArgument(0)).abort("no relevant info");
            return null;
        }).when(scoring).execute(any());
        RagPipelineContext ctx = ctx();

        runner.run(ctx);

        assertThat(ctx.isAborted()).isTrue();
        assertThat(ctx.getAbortReason()).isEqualTo("no relevant info");
        verify(retrieval).execute(ctx);
        verify(retrievalAnomaly, never()).execute(any());
        verify(mmr, never()).execute(any());
        verify(evidence, never()).execute(any());
        verify(messageBuilding, never()).execute(any());
    }
}
