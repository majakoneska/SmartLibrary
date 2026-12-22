package mk.smartlibrary.common;

import java.util.Map;

public record LibraryMessage(
        String messageId,
        String correlationId,
        MessageType type,
        String replyTo,
        Map<String, Object> payload
) {
}