package com.ttg.devknowledgeplatform.ai.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ttg.devknowledgeplatform.ai.config.ChatModelsConfig;
import com.ttg.devknowledgeplatform.ai.exception.AiErrorCode;
import com.ttg.devknowledgeplatform.common.exception.ApiException;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;

/** Characterizes {@link ChatModelResolverImpl}: default fallback and unsupported-model rejection. */
class ChatModelResolverImplTest {

    private final ChatLanguageModel defaultBlocking = mock(ChatLanguageModel.class);
    private final ChatLanguageModel otherBlocking = mock(ChatLanguageModel.class);
    private final StreamingChatLanguageModel defaultStreaming = mock(StreamingChatLanguageModel.class);
    private ChatModelResolverImpl resolver;

    @BeforeEach
    void setUp() {
        ChatModelsConfig config = new ChatModelsConfig();
        config.setDefaultModel("default-model");
        resolver = new ChatModelResolverImpl(
                Map.of("default-model", defaultBlocking, "other-model", otherBlocking),
                Map.of("default-model", defaultStreaming),
                config);
    }

    @Test
    void nullModelIdFallsBackToTheConfiguredDefault() {
        assertThat(resolver.resolveModelId(null)).isEqualTo("default-model");
        assertThat(resolver.resolveBlocking(null)).isSameAs(defaultBlocking);
        assertThat(resolver.resolveStreaming(null)).isSameAs(defaultStreaming);
    }

    @Test
    void explicitModelIdSelectsThatModel() {
        assertThat(resolver.resolveBlocking("other-model")).isSameAs(otherBlocking);
    }

    @Test
    void unknownModelIsRejectedWithModelUnsupported() {
        assertThatThrownBy(() -> resolver.resolveBlocking("nope"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AiErrorCode.AI_MODEL_UNSUPPORTED));
    }

    @Test
    void modelWithoutAStreamingVariantIsRejectedForStreaming() {
        assertThatThrownBy(() -> resolver.resolveStreaming("other-model"))
                .isInstanceOf(ApiException.class);
    }
}
