package com.ttg.devknowledgeplatform.ai.pipeline;

import com.ttg.devknowledgeplatform.ai.dto.RagFilter;
import com.ttg.devknowledgeplatform.ai.dto.RagPipelineContext;
import com.ttg.devknowledgeplatform.ai.entity.ContentEmbedding;

/**
 * Shared helpers for the pipeline-stage tests: unit vectors with a known cosine similarity and
 * a minimal {@link RagPipelineContext}, so each test states its scenario in terms of scores.
 */
final class PipelineTestSupport {

    private PipelineTestSupport() {
    }

    /** A unit vector along the first axis; the "query" every scored chunk is compared against. */
    static float[] query() {
        return new float[] {1f, 0f};
    }

    /** A unit vector whose dot product with {@link #query()} is exactly {@code similarity}. */
    static float[] withSimilarity(float similarity) {
        return new float[] {similarity, (float) Math.sqrt(1.0 - similarity * similarity)};
    }

    static RagPipelineContext context() {
        RagPipelineContext ctx = new RagPipelineContext("question", null, RagFilter.none());
        ctx.setQueryEmbedding(query());
        return ctx;
    }

    static ContentEmbedding chunk(int contentItemId, float similarity) {
        ContentEmbedding ce = new ContentEmbedding();
        ce.setContentItemId(contentItemId);
        ce.setEmbedding(withSimilarity(similarity));
        return ce;
    }
}
