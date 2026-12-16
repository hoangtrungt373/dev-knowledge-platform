package com.ttg.devknowledgeplatform.ai.mapper;

import com.ttg.devknowledgeplatform.ai.dto.chat.ChatSessionHistoryDto;
import com.ttg.devknowledgeplatform.ai.entity.ChatMessage;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Maps persisted {@link ChatMessage} rows to the REST history DTOs. Replaces the hand-written
 * stream mapping that used to sit in {@code ChatController}, per the project rule that DTO/entity
 * conversion always goes through MapStruct.
 *
 * <p>The {@code role} enum maps to its name ({@code "USER"}/{@code "ASSISTANT"}) by MapStruct's
 * built-in enum-to-String conversion, which is what the GUI already expects.
 */
@Mapper(componentModel = "spring")
public interface ChatHistoryMapper {

    /**
     * Converts one message.
     *
     * @param message the persisted message
     * @return its API representation
     */
    ChatSessionHistoryDto.MessageDto toDto(ChatMessage message);

    /**
     * Converts a session's messages, preserving order.
     *
     * @param messages messages already ordered by turn index ascending
     * @return the API representations in the same order
     */
    List<ChatSessionHistoryDto.MessageDto> toDtos(List<ChatMessage> messages);
}
