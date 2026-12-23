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
import org.springframework.beans.factory.annotation.Value;
import java.util.Map;
import java.util.UUID;

@Component
public class TransferHandler {

    private final LibraryService service;
    private final RabbitTemplate rabbitTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    @Value("${library.id}")
    private int libraryId;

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

                String title = payload.getOrDefault(
                        "title", ""
                ).toString();

                String author = payload.getOrDefault(
                        "author", ""
                ).toString();

                String username = payload.get("username").toString();

                Map<String, Object> result =
                        service.prepareOutgoingTransfer(
                                requestId,
                                bookId,
                                title,
                                author,
                                requesterLibrary,
                                username
                        );

                boolean approved = Boolean.TRUE.equals(
                        result.get("success")
                );

                MessageType responseType = approved
                        ? MessageType.TRANSFER_APPROVED
                        : MessageType.TRANSFER_REJECTED;

                Map<String, Object> responsePayload;

                if (approved) {
                    responsePayload = Map.of(
                            "requestId", requestId,
                            "bookId", bookId,
                            "sourceCopyId", result.get("copyId")
                    );
                } else {
                    responsePayload = Map.of(
                            "requestId", requestId,
                            "bookId", bookId
                    );
                }

                LibraryMessage response = new LibraryMessage(
                        UUID.randomUUID().toString(),
                        event.correlationId(),
                        responseType,
                        null,
                        responsePayload
                );

                sendEvent(requesterLibrary, response);

                System.out.println(
                        "Outgoing transfer: "
                                + requestId
                                + " - "
                                + result.get("status")
                );
            }



            case TRANSFER_APPROVED -> {

                long sourceCopyId = Long.parseLong(
                        payload.get("sourceCopyId").toString()
                );

                service.recordTransferDecision(
                        requestId,
                        "APPROVED",
                        sourceCopyId
                );

                System.out.println(
                        "Transfer approved: " + requestId
                                + ", source copy: " + sourceCopyId
                );
            }

            case TRANSFER_REJECTED -> {

                service.recordTransferDecision(
                        requestId,
                        "REJECTED",
                        null
                );

                System.out.println(
                        "Transfer rejected: " + requestId
                );
            }
            case TRANSFER_COMPLETE_REQUEST -> {

                int requesterLibrary = Integer.parseInt(
                        payload.get("requesterLibrary").toString()
                );

                long sourceCopyId = Long.parseLong(
                        payload.get("sourceCopyId").toString()
                );

                Map<String, Object> result =
                        service.completeOutgoingTransfer(
                                requestId,
                                requesterLibrary,
                                sourceCopyId
                        );

                if (Boolean.TRUE.equals(result.get("success"))) {

                    LibraryMessage response = new LibraryMessage(
                            UUID.randomUUID().toString(),
                            event.correlationId(),
                            MessageType.TRANSFER_COMPLETED,
                            null,
                            Map.of(
                                    "requestId", requestId,
                                    "sourceLibrary", libraryId,
                                    "sourceCopyId", sourceCopyId
                            )
                    );

                    sendEvent(requesterLibrary, response);

                    System.out.println(
                            "Outgoing transfer completed: " + requestId
                    );

                } else {
                    System.out.println(
                            "Transfer completion failed: "
                                    + result.get("message")
                    );
                }
            }

            case TRANSFER_COMPLETED -> {

                int sourceLibrary = Integer.parseInt(
                        payload.get("sourceLibrary").toString()
                );

                long sourceCopyId = Long.parseLong(
                        payload.get("sourceCopyId").toString()
                );

                Map<String, Object> result =
                        service.completeIncomingTransfer(
                                requestId,
                                sourceLibrary,
                                sourceCopyId
                        );

                System.out.println(
                        "Incoming transfer result: " + result
                );
            }
            default -> System.out.println(
                    "Unknown event: " + event.type()
            );
        }
    }
}