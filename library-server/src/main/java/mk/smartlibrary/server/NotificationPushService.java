package mk.smartlibrary.server;

import com.fasterxml.jackson.databind.ObjectMapper;

import mk.smartlibrary.common.LibraryMessage;
import mk.smartlibrary.common.MessageType;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class NotificationPushService {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper mapper = new ObjectMapper();

    private final Map<String, String> usersByQueue =
            new ConcurrentHashMap<>();

    @Value("${library.id}")
    private int libraryId;

    public NotificationPushService(
            RabbitTemplate rabbitTemplate) {

        this.rabbitTemplate = rabbitTemplate;
    }

    public void registerLogin(
            String replyQueue,
            String username,
            boolean successful) {

        if (replyQueue == null
                || !replyQueue.startsWith("client.reply.")) {
            return;
        }

        usersByQueue.remove(replyQueue);

        if (successful) {
            usersByQueue.put(replyQueue, username);
        }
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT)
    public void onNotification(NotificationEvent event) {

        usersByQueue.forEach((queue, username) -> {

            if (!username.equals(event.username())) {
                return;
            }

            try {

                String messageId =
                        UUID.randomUUID().toString();

                LibraryMessage notification =
                        new LibraryMessage(
                                messageId,
                                messageId,
                                MessageType.NOTIFICATION,
                                null,
                                Map.of(
                                        "push", true,
                                        "libraryId", libraryId,
                                        "username", event.username(),
                                        "message", event.message()
                                )
                        );

                MessageProperties properties =
                        new MessageProperties();

                properties.setContentType("application/json");
                properties.setContentEncoding("UTF-8");
                properties.setMessageId(messageId);

                rabbitTemplate.send(
                        "",
                        queue,
                        new Message(
                                mapper.writeValueAsBytes(notification),
                                properties
                        )
                );

                System.out.println(
                        "Notification sent to " + username
                );

            } catch (Exception e) {

                System.out.println(
                        "Notification push failed: "
                                + e.getMessage()
                );
            }
        });
    }
}