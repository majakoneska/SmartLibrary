package mk.smartlibrary.server;

import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    @Value("${library.id}")
    private int libraryId;

    @Bean
    public Queue requestQueue() {
        return new Queue(
                "library." + libraryId + ".requests",
                true
        );
    }

    @Bean
    public Queue eventQueue() {
        return new Queue(
                "library." + libraryId + ".events",
                true
        );
    }
}