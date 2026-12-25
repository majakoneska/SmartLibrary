package mk.smartlibrary.client;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import mk.smartlibrary.common.LibraryMessage;
import java.util.List;

import mk.smartlibrary.common.MessageType;

import java.util.Map;

public class ClientApplication extends Application {

    private RabbitMQClient client;
    private String loggedInUsername;
    private Integer loggedInLibrary;

    private final ComboBox<Integer> libraryBox =
            new ComboBox<>();

    private final TextField usernameField =
            new TextField("student");

    private final TextField titleField = new TextField();
    private final TextField authorField = new TextField();
    private final TextField categoryField = new TextField();
    private final TextField bookIdField = new TextField();
    private final TextField copyIdField = new TextField();
    private final TextField transferIdField = new TextField();

    private final TextArea outputArea = new TextArea();

    @Override
    public void start(Stage stage) throws Exception {

        outputArea.setEditable(false);
        outputArea.setWrapText(true);

        client = new RabbitMQClient(response ->
                Platform.runLater(() ->
                        handleResponse(response)
                )
        );

        libraryBox.getItems().addAll(1, 2);
        libraryBox.setValue(1);
        usernameField.textProperty().addListener(
                (obs, oldValue, newValue) -> {
                    loggedInUsername = null;
                    loggedInLibrary = null;
                }
        );

        libraryBox.valueProperty().addListener(
                (obs, oldValue, newValue) -> {
                    loggedInUsername = null;
                    loggedInLibrary = null;
                }
        );

        titleField.setPromptText("Book title");
        authorField.setPromptText("Author");
        categoryField.setPromptText("Category");
        bookIdField.setPromptText("Book ID");
        copyIdField.setPromptText("Copy ID");
        transferIdField.setPromptText("Transfer Request ID");
        transferIdField.setPrefColumnCount(30);

        Label heading = new Label("SMART LIBRARY");

        heading.setStyle("""
                -fx-font-size: 28px;
                -fx-font-weight: bold;
                -fx-text-fill: #243b53;
                """);

        Button loginButton = new Button("Login");
        Button searchButton = new Button("Search");
        Button reserveButton = new Button("Reserve");
        Button borrowButton = new Button("Borrow");
        Button returnButton = new Button("Return");
        Button waitingButton = new Button("Join Waiting List");
        Button notificationButton = new Button("Notifications");
        Button pricesButton = new Button("Compare Prices");
        Button transferButton = new Button("Request Transfer");
        Button confirmTransferButton = new Button("Confirm Transfer");
        Button addBookButton = new Button("Add Book");
        Button clearButton = new Button("Clear Results");

        loginButton.setOnAction(e ->
                send(MessageType.LOGIN_REQUEST, Map.of(
                        "username", usernameField.getText()
                ))
        );

        searchButton.setOnAction(e ->
                send(MessageType.SEARCH_BOOK, Map.of(
                        "title", titleField.getText(),
                        "author", authorField.getText(),
                        "category", categoryField.getText()
                ))
        );

        reserveButton.setOnAction(e ->
                send(MessageType.RESERVE_BOOK, Map.of(
                        "bookId", bookIdField.getText(),
                        "username", usernameField.getText()
                ))
        );

        borrowButton.setOnAction(e ->
                send(MessageType.BORROW_BOOK, Map.of(
                        "copyId", copyIdField.getText(),
                        "username", usernameField.getText()
                ))
        );

        returnButton.setOnAction(e ->
                send(MessageType.RETURN_BOOK, Map.of(
                        "copyId", copyIdField.getText(),
                        "username", usernameField.getText()
                ))
        );

        waitingButton.setOnAction(e ->
                send(MessageType.JOIN_WAITING_LIST, Map.of(
                        "bookId", bookIdField.getText(),
                        "username", usernameField.getText()
                ))
        );

        notificationButton.setOnAction(e ->
                send(MessageType.GET_NOTIFICATIONS, Map.of(
                        "username", usernameField.getText()
                ))
        );

        pricesButton.setOnAction(e -> {
            try {
                outputArea.appendText(
                        "Comparing library prices...\n"
                );

                client.send(
                        1,
                        MessageType.COMPARE_PRICES,
                        Map.of("title", titleField.getText())
                );

                client.send(
                        2,
                        MessageType.COMPARE_PRICES,
                        Map.of("title", titleField.getText())
                );

            } catch (Exception ex) {
                outputArea.appendText(
                        "ERROR: " + ex.getMessage() + "\n"
                );
            }
        });
        transferButton.setOnAction(e ->
                send(MessageType.TRANSFER_REQUEST, Map.of(
                        "bookId", bookIdField.getText(),
                        "username", usernameField.getText()
                ))
        );
        confirmTransferButton.setOnAction(e -> {

            String requestId = transferIdField.getText().trim();

            if (requestId.isEmpty()) {

                outputArea.appendText(
                        "ERROR: Enter Transfer Request ID.\n"
                );

                return;
            }

            send(MessageType.CONFIRM_TRANSFER, Map.of(
                    "requestId", requestId,
                    "username", usernameField.getText()
            ));
        });
        addBookButton.setOnAction(e -> {

            Dialog<ButtonType> dialog = new Dialog<>();

            dialog.setTitle("Librarian Panel");
            dialog.setHeaderText("Add a new book");

            TextField newTitle = new TextField();
            TextField newAuthor = new TextField();
            TextField newCategory = new TextField();
            TextField newPrice = new TextField();
            TextField newCopies = new TextField("1");

            GridPane bookForm = new GridPane();

            bookForm.setHgap(10);
            bookForm.setVgap(10);
            bookForm.setPadding(new Insets(20));

            bookForm.add(new Label("Title:"), 0, 0);
            bookForm.add(newTitle, 1, 0);

            bookForm.add(new Label("Author:"), 0, 1);
            bookForm.add(newAuthor, 1, 1);

            bookForm.add(new Label("Category:"), 0, 2);
            bookForm.add(newCategory, 1, 2);

            bookForm.add(new Label("Price:"), 0, 3);
            bookForm.add(newPrice, 1, 3);

            bookForm.add(new Label("Number of copies:"), 0, 4);
            bookForm.add(newCopies, 1, 4);

            dialog.getDialogPane().setContent(bookForm);

            dialog.getDialogPane().getButtonTypes().addAll(
                    ButtonType.OK,
                    ButtonType.CANCEL
            );

            dialog.showAndWait().ifPresent(result -> {

                if (result == ButtonType.OK) {

                    try {

                        double price = Double.parseDouble(
                                newPrice.getText()
                        );

                        int copies = Integer.parseInt(
                                newCopies.getText()
                        );

                        send(MessageType.ADD_BOOK, Map.of(
                                "username", usernameField.getText(),
                                "title", newTitle.getText(),
                                "author", newAuthor.getText(),
                                "category", newCategory.getText(),
                                "price", price,
                                "copies", copies
                        ));

                    } catch (NumberFormatException ex) {

                        outputArea.appendText(
                                "ERROR: Invalid price or copies.\n"
                        );
                    }
                }
            });
        });
        clearButton.setOnAction(e -> outputArea.clear());

        GridPane form = new GridPane();

        form.setHgap(10);
        form.setVgap(10);

        form.add(new Label("Library:"), 0, 0);
        form.add(libraryBox, 1, 0);

        form.add(new Label("Username:"), 0, 1);
        form.add(usernameField, 1, 1);
        form.add(loginButton, 2, 1);

        form.add(new Label("Title:"), 0, 2);
        form.add(titleField, 1, 2);

        form.add(new Label("Author:"), 0, 3);
        form.add(authorField, 1, 3);

        form.add(new Label("Category:"), 0, 4);
        form.add(categoryField, 1, 4);

        form.add(searchButton, 2, 4);

        form.add(new Label("Book ID:"), 0, 5);
        form.add(bookIdField, 1, 5);
        form.add(reserveButton, 2, 5);

        form.add(new Label("Copy ID:"), 0, 6);
        form.add(copyIdField, 1, 6);

        form.add(new Label("Transfer ID:"), 0, 7);
        form.add(transferIdField, 1, 7);
        form.add(confirmTransferButton, 2, 7);

        FlowPane actions = new FlowPane(10, 10);

        actions.getChildren().addAll(
                borrowButton,
                returnButton,
                waitingButton,
                notificationButton,
                pricesButton,
                transferButton,
                addBookButton,
                clearButton
        );

        VBox root = new VBox(
                15,
                heading,
                form,
                actions,
                new Label("Server Responses:"),
                outputArea
        );

        root.setPadding(new Insets(20));

        root.setStyle("""
                -fx-background-color: #f0f4f8;
                -fx-font-size: 13px;
                """);

        VBox.setVgrow(outputArea, Priority.ALWAYS);

        Scene scene = new Scene(root, 850, 700);

        stage.setTitle("Smart Library System");
        stage.setScene(scene);
        stage.show();

        outputArea.appendText(
                "Connected to RabbitMQ successfully.\n\n"
        );
    }
    private void handleResponse(LibraryMessage response) {

        Map<String, Object> payload = response.payload();

        if (response.type() == MessageType.LOGIN_RESPONSE) {

            loggedInUsername = null;
            loggedInLibrary = null;

            if (payload.get("users") instanceof List<?> users
                    && !users.isEmpty()
                    && payload.get("libraryId") instanceof Number id
                    && usernameField.getText().equals(
                    payload.get("username"))
                    && libraryBox.getValue().equals(id.intValue())) {

                loggedInUsername =
                        payload.get("username").toString();

                loggedInLibrary = id.intValue();
            }
        }

        if (response.type() == MessageType.NOTIFICATION
                && Boolean.TRUE.equals(payload.get("push"))) {

            if (loggedInUsername == null
                    || loggedInLibrary == null
                    || !loggedInUsername.equals(
                    payload.get("username"))
                    || !(payload.get("libraryId") instanceof Number id)
                    || loggedInLibrary.intValue() != id.intValue()) {

                return;
            }

            outputArea.appendText(
                    "\nNEW NOTIFICATION\n"
                            + payload.get("message")
                            + "\n\n"
            );

            return;
        }

        outputArea.appendText(
                response.type() + "\n"
                        + payload + "\n\n"
        );
    }
    private void send(
            MessageType type,
            Map<String, Object> payload) {

        try {

            client.send(
                    libraryBox.getValue(),
                    type,
                    payload
            );

            outputArea.appendText(
                    "Request sent to Library "
                            + libraryBox.getValue()
                            + ": " + type + "\n"
            );

        } catch (Exception e) {

            outputArea.appendText(
                    "ERROR: " + e.getMessage() + "\n"
            );
        }
    }

    @Override
    public void stop() throws Exception {

        if (client != null) {
            client.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}