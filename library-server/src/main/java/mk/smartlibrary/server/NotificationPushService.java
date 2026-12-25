package mk.smartlibrary.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import mk.smartlibrary.common.LibraryMessage;
import mk.smartlibrary.common.MessageType;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

import java.util.Map;
import java.util.UUID;

@Service
public class NotificationPushService {

    private final RabbitTemplate rabbitTemplate;
    private final SessionService sessionService;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${library.id}")
    private int libraryId;

    public NotificationPushService(
            RabbitTemplate rabbitTemplate,
            SessionService sessionService) {

        this.rabbitTemplate = rabbitTemplate;
        this.sessionService = sessionService;
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void onNotification(NotificationEvent event) {

        for (String queue :
                sessionService.getActiveQueues(event.username())) {

            try {

                LibraryMessage notification = new LibraryMessage(
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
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
                properties.setMessageId(notification.messageId());
                properties.setCorrelationId(
                        notification.correlationId()
                );

                rabbitTemplate.send(
                        "",
                        queue,
                        new Message(
                                mapper.writeValueAsBytes(notification),
                                properties
                        )
                );

            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}