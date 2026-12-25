package mk.smartlibrary.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import mk.smartlibrary.common.LibraryMessage;
import mk.smartlibrary.common.MessageType;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class MessageHandler {

    private final LibraryService service;
    private final RabbitTemplate rabbitTemplate;
    private final TransferHandler transferHandler;
    private final NotificationPushService notificationPushService;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${library.id}")
    private int libraryId;

    public MessageHandler(
            LibraryService service,
            RabbitTemplate rabbitTemplate,
            TransferHandler transferHandler,
            NotificationPushService notificationPushService) {

        this.service = service;
        this.rabbitTemplate = rabbitTemplate;
        this.transferHandler = transferHandler;
        this.notificationPushService = notificationPushService;
    }

    @RabbitListener(queues = "#{requestQueue.name}")
    public void handleRequest(Message incoming)
            throws Exception {

        LibraryMessage request = mapper.readValue(
                incoming.getBody(),
                LibraryMessage.class
        );

        Map<String, Object> payload = request.payload();

        MessageType responseType;
        Map<String, Object> result;

        switch (request.type()) {

            case LOGIN_REQUEST -> {

                String username = text(payload, "username");

                var users = service.login(username);

                notificationPushService.registerLogin(
                        request.replyTo(),
                        username,
                        !users.isEmpty()
                );

                responseType = MessageType.LOGIN_RESPONSE;

                result = Map.of(
                        "users", users,
                        "libraryId", libraryId,
                        "username", username
                );
            }

            case SEARCH_BOOK -> {
                responseType = MessageType.SEARCH_RESULT;
                result = Map.of(
                        "books",
                        service.searchBooks(
                                text(payload, "title"),
                                text(payload, "author"),
                                text(payload, "category")
                        )
                );
            }

            case RESERVE_BOOK -> {

                long bookId = number(payload, "bookId");
                String username = text(payload, "username");

                responseType = MessageType.RESERVATION_RESPONSE;

                result = service.reserveBook(bookId, username);

                if ("NO_AVAILABLE_COPIES".equals(result.get("reason"))) {

                    result = requestTransfer(
                            request,
                            bookId,
                            username
                    );

                    responseType = MessageType.TRANSFER_REQUEST;
                }
            }

            case BORROW_BOOK -> {
                responseType = MessageType.BORROW_RESPONSE;

                result = service.borrowBook(
                        number(payload, "copyId"),
                        text(payload, "username")
                );
            }

            case RETURN_BOOK -> {
                responseType = MessageType.RETURN_RESPONSE;

                result = service.returnBook(
                        number(payload, "copyId"),
                        text(payload, "username")
                );
            }

            case JOIN_WAITING_LIST -> {
                responseType =
                        MessageType.WAITING_LIST_RESPONSE;

                result = service.joinWaitingList(
                        number(payload, "bookId"),
                        text(payload, "username")
                );
            }

            case GET_NOTIFICATIONS -> {
                responseType = MessageType.NOTIFICATION;

                result = Map.of(
                        "notifications",
                        service.getNotifications(
                                text(payload, "username")
                        )
                );
            }
            case TRANSFER_REQUEST -> {

                responseType = MessageType.TRANSFER_REQUEST;

                result = requestTransfer(
                        request,
                        number(payload, "bookId"),
                        text(payload, "username")
                );
            }
            case CONFIRM_TRANSFER -> {

                responseType = MessageType.CONFIRM_TRANSFER_RESPONSE;

                String requestId = text(payload, "requestId");
                String username = text(payload, "username");

                result = service.confirmTransfer(
                        requestId,
                        username
                );

                if (Boolean.TRUE.equals(result.get("success"))
                        && "COMPLETION_PENDING".equals(result.get("status"))) {

                    int sourceLibrary =
                            ((Number) result.get("sourceLibrary")).intValue();

                    long sourceCopyId =
                            ((Number) result.get("sourceCopyId")).longValue();

                    LibraryMessage event = new LibraryMessage(
                            UUID.randomUUID().toString(),
                            request.correlationId(),
                            MessageType.TRANSFER_COMPLETE_REQUEST,
                            null,
                            Map.of(
                                    "requestId", requestId,
                                    "requesterLibrary", libraryId,
                                    "sourceCopyId", sourceCopyId
                            )
                    );

                    transferHandler.sendEvent(sourceLibrary, event);

                    System.out.println(
                            "Transfer completion requested: " + requestId
                    );
                }
            }
            case ADD_BOOK -> {

                responseType = MessageType.ADD_BOOK_RESPONSE;

                result = service.addBook(
                        text(payload, "username"),
                        text(payload, "title"),
                        text(payload, "author"),
                        text(payload, "category"),
                        Double.parseDouble(text(payload, "price")),
                        Integer.parseInt(text(payload, "copies"))
                );
            }
            case COMPARE_PRICES -> {
                responseType = MessageType.PRICE_RESULT;

                result = Map.of(
                        "libraryId", libraryId,
                        "prices",
                        service.comparePrices(
                                text(payload, "title")
                        )
                );
            }

            default -> {
                responseType = MessageType.ERROR;

                result = Map.of(
                        "success", false,
                        "message", "Unsupported request"
                );
            }
        }

        sendResponse(request, responseType, result);
    }
    private Map<String, Object> requestTransfer(
            LibraryMessage request,
            long bookId,
            String username) throws Exception {

        if (service.login(username).isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "User not found"
            );
        }

        var books = service.getBookIdentity(bookId);

        if (books.isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "Book not found"
            );
        }

        Map<String, Object> book = books.getFirst();

        int sourceLibrary = libraryId == 1 ? 2 : 1;
        String requestId = request.messageId();

        Map<String, Object> result = service.createTransfer(
                requestId,
                bookId,
                sourceLibrary,
                libraryId,
                username
        );

        LibraryMessage event = new LibraryMessage(
                UUID.randomUUID().toString(),
                request.correlationId(),
                MessageType.TRANSFER_REQUEST,
                null,
                Map.of(
                        "requestId", requestId,
                        "bookId", bookId,
                        "title", book.get("title"),
                        "author", book.get("author"),
                        "requesterLibrary", libraryId,
                        "username", username
                )
        );

        transferHandler.sendEvent(sourceLibrary, event);

        System.out.println(
                "Transfer requested from Library "
                        + sourceLibrary
                        + " to Library "
                        + libraryId
        );

        return result;
    }
    private void sendResponse(
            LibraryMessage request,
            MessageType responseType,
            Map<String, Object> payload)
            throws Exception {

        if (request.replyTo() == null
                || request.replyTo().isBlank()) {
            return;
        }

        LibraryMessage response = new LibraryMessage(
                UUID.randomUUID().toString(),
                request.correlationId(),
                responseType,
                null,
                payload
        );

        MessageProperties properties =
                new MessageProperties();

        properties.setContentType("application/json");
        properties.setContentEncoding("UTF-8");

        properties.setMessageId(response.messageId());
        properties.setCorrelationId(
                response.correlationId()
        );

        properties.setDeliveryMode(
                MessageDeliveryMode.PERSISTENT
        );

        Message outgoing = new Message(
                mapper.writeValueAsBytes(response),
                properties
        );

        rabbitTemplate.send(
                "",
                request.replyTo(),
                outgoing
        );
    }

    private String text(
            Map<String, Object> payload,
            String key) {

        Object value = payload.get(key);

        return value == null ? "" : value.toString();
    }

    private long number(
            Map<String, Object> payload,
            String key) {

        return Long.parseLong(
                payload.get(key).toString()
        );
    }
}