package mk.smartlibrary.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import mk.smartlibrary.common.LibraryMessage;
import mk.smartlibrary.common.MessageType;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class TransferHandler {

    private final LibraryService service;
    private final RabbitTemplate rabbitTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    public TransferHandler(
            LibraryService service,
            RabbitTemplate rabbitTemplate) {

        this.service = service;
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendEvent(
            int targetLibrary,
            LibraryMessage message)
            throws Exception {

        MessageProperties properties =
                new MessageProperties();

        properties.setContentType("application/json");
        properties.setContentEncoding("UTF-8");
        properties.setMessageId(message.messageId());
        properties.setCorrelationId(message.correlationId());

        properties.setDeliveryMode(
                MessageDeliveryMode.PERSISTENT
        );

        rabbitTemplate.send(
                "",
                "library." + targetLibrary + ".events",
                new Message(
                        mapper.writeValueAsBytes(message),
                        properties
                )
        );
    }

    @RabbitListener(queues = "#{eventQueue.name}")
    public void handleEvent(Message incoming)
            throws Exception {

        LibraryMessage event = mapper.readValue(
                incoming.getBody(),
                LibraryMessage.class
        );

        Map<String, Object> payload = event.payload();

        String requestId =
                payload.get("requestId").toString();

        switch (event.type()) {

            case TRANSFER_REQUEST -> {

                long bookId = Long.parseLong(
                        payload.get("bookId").toString()
                );

                int requesterLibrary = Integer.parseInt(
                        payload.get("requesterLibrary").toString()
                );

                boolean available =
                        service.isBookAvailable(bookId);

                MessageType responseType = available
                        ? MessageType.TRANSFER_APPROVED
                        : MessageType.TRANSFER_REJECTED;

                LibraryMessage response = new LibraryMessage(
                        UUID.randomUUID().toString(),
                        event.correlationId(),
                        responseType,
                        null,
                        Map.of(
                                "requestId", requestId,
                                "bookId", bookId
                        )
                );

                sendEvent(requesterLibrary, response);
            }

            case TRANSFER_APPROVED -> {

                service.updateTransferStatus(
                        requestId, "APPROVED"
                );

                System.out.println(
                        "Transfer approved: " + requestId
                );
            }

            case TRANSFER_REJECTED -> {

                service.updateTransferStatus(
                        requestId, "REJECTED"
                );

                System.out.println(
                        "Transfer rejected: " + requestId
                );
            }

            default -> System.out.println(
                    "Unknown event: " + event.type()
            );
        }
    }
}