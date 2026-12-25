package mk.smartlibrary.server;

public record NotificationEvent(
        String username,
        String message
) {
}