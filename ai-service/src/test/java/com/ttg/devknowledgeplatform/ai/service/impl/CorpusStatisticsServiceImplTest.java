package com.ttg.devknowledgeplatform.ai.service.impl;

import com.ttg.devknowledgeplatform.ai.dto.RagFilter;
import com.ttg.devknowledgeplatform.ai.enums.ParamKey;
import com.ttg.devknowledgeplatform.ai.repository.ContentEmbeddingRepository;
import com.ttg.devknowledgeplatform.ai.service.SysParamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Centroid refresh behaviour when content exists versus when the corpus has been emptied. */
class CorpusStatisticsServiceImplTest {

    private ContentEmbeddingRepository repository;
    private SysParamService sysParams;
    private CorpusStatisticsServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ContentEmbeddingRepository.class);
        sysParams = mock(SysParamService.class);
        service = new CorpusStatisticsServiceImpl(repository, sysParams);
    }

    @Test
    void refresh_withNoEmbeddings_clearsEveryStoredCentroid() {
        // all four computeXxx() calls return null by default = empty corpus
        service.refresh();

        verify(sysParams).delete(ParamKey.CENTROID_ALL);
        verify(sysParams).delete(ParamKey.CENTROID_ARTICLE);
        verify(sysParams).delete(ParamKey.CENTROID_QUESTION_ANSWER);
        verify(sysParams).delete(ParamKey.CENTROID_BLOG_POST);
        verify(sysParams, never()).upsert(any(), any());
        assertThat(service.getCentroidFor(RagFilter.none())).isEmpty();
    }

    @Test
    void refresh_withEmbeddings_persistsTheCentroidAndServesIt() {
        when(repository.computeGlobalCentroid()).thenReturn("[1.0,0.0]");
        when(sysParams.getValue(ParamKey.CENTROID_ALL)).thenReturn(Optional.of("[1.0,0.0]"));

        service.refresh();

        verify(sysParams).upsert(ParamKey.CENTROID_ALL, "[1.0,0.0]");
        verify(sysParams, never()).delete(ParamKey.CENTROID_ALL);
        assertThat(service.getCentroidFor(RagFilter.none())).isPresent();
    }
}
