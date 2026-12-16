package com.ttg.devknowledgeplatform.ai.mapper;

import com.ttg.devknowledgeplatform.ai.dto.chat.ChatSessionHistoryDto.MessageDto;
import com.ttg.devknowledgeplatform.ai.entity.ChatMessage;
import com.ttg.devknowledgeplatform.ai.enums.ChatMessageRole;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the MapStruct-generated {@link ChatHistoryMapper} keeps the wire format the GUI relies
 * on: role as its enum name, content and turn index copied, order preserved.
 */
class ChatHistoryMapperTest {

    private final ChatHistoryMapper mapper = Mappers.getMapper(ChatHistoryMapper.class);

    @Test
    void toDtos_mapsRoleAsNameAndKeepsOrder() {
        ChatMessage q = message(ChatMessageRole.USER, "What is a HashMap?", 0);
        ChatMessage a = message(ChatMessageRole.ASSISTANT, "A key-value structure.", 1);

        List<MessageDto> dtos = mapper.toDtos(List.of(q, a));

        assertThat(dtos).containsExactly(
                new MessageDto("USER", "What is a HashMap?", 0),
                new MessageDto("ASSISTANT", "A key-value structure.", 1));
    }

    private static ChatMessage message(ChatMessageRole role, String content, int turnIndex) {
        ChatMessage m = new ChatMessage();
        m.setRole(role);
        m.setContent(content);
        m.setTurnIndex(turnIndex);
        return m;
    }
}
