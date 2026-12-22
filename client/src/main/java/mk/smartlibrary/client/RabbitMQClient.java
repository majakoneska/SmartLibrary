package mk.smartlibrary.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.*;
import mk.smartlibrary.common.LibraryMessage;
import mk.smartlibrary.common.MessageType;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public class RabbitMQClient implements AutoCloseable {

    private final Connection connection;
    private final Channel channel;
    private final String replyQueue;

    private final ObjectMapper mapper = new ObjectMapper();

    public RabbitMQClient(
            Consumer<LibraryMessage> responseHandler)
            throws Exception {

        ConnectionFactory factory = new ConnectionFactory();

        factory.setHost("localhost");
        factory.setPort(5672);
        factory.setUsername("library");
        factory.setPassword("library123");

        connection = factory.newConnection();
        channel = connection.createChannel();

        replyQueue = "client.reply." + UUID.randomUUID();

        channel.queueDeclare(
                replyQueue,
                false,
                true,
                true,
                null
        );

        channel.confirmSelect();

        channel.basicConsume(
                replyQueue,
                false,
                (consumerTag, delivery) -> {

                    try {
                        LibraryMessage response =
                                mapper.readValue(
                                        delivery.getBody(),
                                        LibraryMessage.class
                                );

                        responseHandler.accept(response);

                        channel.basicAck(
                                delivery.getEnvelope()
                                        .getDeliveryTag(),
                                false
                        );

                    } catch (Exception e) {

                        channel.basicNack(
                                delivery.getEnvelope()
                                        .getDeliveryTag(),
                                false,
                                false
                        );

                        e.printStackTrace();
                    }
                },
                consumerTag -> {
                }
        );
    }

    public synchronized void send(
            int libraryId,
            MessageType type,
            Map<String, Object> payload)
            throws Exception {

        String messageId = UUID.randomUUID().toString();

        LibraryMessage message = new LibraryMessage(
                messageId,
                messageId,
                type,
                replyQueue,
                payload
        );

        AMQP.BasicProperties properties =
                new AMQP.BasicProperties.Builder()
                        .contentType("application/json")
                        .contentEncoding("UTF-8")
                        .messageId(messageId)
                        .correlationId(messageId)
                        .replyTo(replyQueue)
                        .deliveryMode(2)
                        .build();

        String queue =
                "library." + libraryId + ".requests";

        channel.basicPublish(
                "",
                queue,
                properties,
                mapper.writeValueAsBytes(message)
        );

        channel.waitForConfirmsOrDie(5000);
    }

    @Override
    public void close() throws Exception {

        try {
            if (channel.isOpen()) {
                channel.close();
            }
        } finally {
            if (connection.isOpen()) {
                connection.close();
            }
        }
    }
}