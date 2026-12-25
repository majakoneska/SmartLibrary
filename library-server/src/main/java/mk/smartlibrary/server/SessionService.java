package mk.smartlibrary.server;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class SessionService {

    private final SecureRandom random = new SecureRandom();

    private final Map<String, Session> sessions =
            new HashMap<>();

    public record Session(
            String username,
            String role,
            String replyQueue,
            Instant expiresAt
    ) {
    }

    // CREATE SESSION
    public synchronized String createSession(
            String username,
            String role,
            String replyQueue) {

        if (replyQueue == null
                || !replyQueue.startsWith("client.reply.")) {
            throw new IllegalArgumentException(
                    "Invalid reply queue"
            );
        }

        removeExpiredSessions();

        invalidateQueue(replyQueue);

        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);

        Session session = new Session(
                username,
                role,
                replyQueue,
                Instant.now().plus(Duration.ofHours(8))
        );

        sessions.put(token, session);

        return token;
    }

    // VALIDATE SESSION
    public synchronized Optional<Session> getSession(
            String token, String replyQueue) {

        removeExpiredSessions();

        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        Session session = sessions.get(token);

        if (session == null
                || !session.replyQueue().equals(replyQueue)) {

            return Optional.empty();
        }

        return Optional.of(session);
    }

    // LOGOUT
    public synchronized boolean logout(
            String token, String replyQueue) {

        if (getSession(token, replyQueue).isEmpty()) {
            return false;
        }

        sessions.remove(token);

        return true;
    }

    // REMOVE OLD SESSION FOR THE SAME CLIENT
    public synchronized void invalidateQueue(
            String replyQueue) {

        sessions.entrySet().removeIf(entry ->
                entry.getValue().replyQueue().equals(replyQueue)
        );
    }

    // GET ACTIVE CLIENT QUEUES FOR NOTIFICATIONS
    public synchronized List<String> getActiveQueues(
            String username) {

        removeExpiredSessions();

        return sessions.values().stream()
                .filter(session ->
                        session.username().equals(username))
                .map(Session::replyQueue)
                .distinct()
                .toList();
    }

    // REMOVE EXPIRED SESSIONS
    private void removeExpiredSessions() {

        Instant now = Instant.now();

        sessions.entrySet().removeIf(entry ->
                !entry.getValue().expiresAt().isAfter(now)
        );
    }
}