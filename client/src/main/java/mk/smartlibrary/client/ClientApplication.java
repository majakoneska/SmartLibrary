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
import java.util.HashMap;

public class ClientApplication extends Application {
    private final PasswordField passwordField = new PasswordField();

    private String sessionToken;

    private String loggedInRole;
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
                    logoutCurrentSession();
                }
        );

        libraryBox.valueProperty().addListener(
                (obs, oldValue, newValue) -> {
                    logoutCurrentSession();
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
        Button logoutButton = new Button("Logout");
        Button registerButton = new Button("Register");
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
        Button myReservationsButton = new Button("My Reservations");
        Button myLoansButton = new Button("My Loans");
        Button clearButton = new Button("Clear Results");

        loginButton.setOnAction(e -> {

            if (usernameField.getText().isBlank()
                    || passwordField.getText().isBlank()) {

                outputArea.appendText(
                        "Enter username and password.\n"
                );

                return;
            }

            send(
                    MessageType.LOGIN_REQUEST,
                    Map.of(
                            "username", usernameField.getText(),
                            "password", passwordField.getText()
                    )
            );

            passwordField.clear();
        });
        logoutButton.setOnAction(e -> logoutCurrentSession());
        registerButton.setOnAction(e -> showRegisterDialog());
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
        myReservationsButton.setOnAction(e -> {

            if (loggedInUsername == null) {
                outputArea.appendText(
                        "Please login first.\n"
                );
                return;
            }

            send(MessageType.GET_MY_RESERVATIONS, Map.of(
                    "username", loggedInUsername
            ));
        });

        myLoansButton.setOnAction(e -> {

            if (loggedInUsername == null) {
                outputArea.appendText(
                        "Please login first.\n"
                );
                return;
            }

            send(MessageType.GET_MY_LOANS, Map.of(
                    "username", loggedInUsername
            ));
        });

        clearButton.setOnAction(e -> outputArea.clear());

        GridPane form = new GridPane();

        form.setHgap(10);
        form.setVgap(10);
        passwordField.setPromptText("Enter password");

        form.add(new Label("Password:"), 0, 8);
        form.add(passwordField, 1, 8);
        form.add(new Label("Library:"), 0, 0);
        form.add(libraryBox, 1, 0);

        form.add(new Label("Username:"), 0, 1);
        form.add(usernameField, 1, 1);
        form.add(loginButton, 2, 8);
        form.add(logoutButton, 3, 8);
        form.add(registerButton, 4, 8);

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
                myReservationsButton,
                myLoansButton,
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
            loggedInRole = null;
            sessionToken = null;

            if (Boolean.TRUE.equals(payload.get("success"))
                    && payload.get("users") instanceof List<?> users
                    && !users.isEmpty()
                    && payload.get("libraryId") instanceof Number id
                    && payload.get("sessionToken") instanceof String token
                    && !token.isBlank()
                    && usernameField.getText().equals(payload.get("username"))
                    && libraryBox.getValue().equals(id.intValue())) {

                loggedInUsername = payload.get("username").toString();

                loggedInLibrary = id.intValue();

                loggedInRole = payload.get("role").toString();

                sessionToken = token;

                outputArea.appendText(
                        "\nLOGIN SUCCESSFUL\n"
                                + "Username: " + loggedInUsername + "\n"
                                + "Role: " + loggedInRole + "\n"
                                + "Library: " + loggedInLibrary + "\n\n"
                );

            } else {

                outputArea.appendText(
                        "\nLOGIN FAILED\n"
                                + "Invalid credentials or library selection.\n\n"
                );
            }

            return;
        }

        if (response.type() == MessageType.NOTIFICATION
                && Boolean.TRUE.equals(payload.get("push"))) {

            if (sessionToken == null
                    || loggedInUsername == null
                    || loggedInLibrary == null
                    || !loggedInUsername.equals(payload.get("username"))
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
    private void showRegisterDialog() {

        Dialog<ButtonType> dialog = new Dialog<>();

        dialog.setTitle("Smart Library - Registration");

        dialog.setHeaderText(
                "Create a new user in Library " + libraryBox.getValue()
        );

        TextField newUsername = new TextField();

        TextField fullName = new TextField();

        PasswordField newPassword = new PasswordField();

        PasswordField confirmPassword = new PasswordField();

        GridPane registerForm = new GridPane();

        registerForm.setHgap(10);
        registerForm.setVgap(10);
        registerForm.setPadding(new Insets(20));

        registerForm.add(new Label("Username:"), 0, 0);
        registerForm.add(newUsername, 1, 0);

        registerForm.add(new Label("Full name:"), 0, 1);
        registerForm.add(fullName, 1, 1);

        registerForm.add(new Label("Password:"), 0, 2);
        registerForm.add(newPassword, 1, 2);

        registerForm.add(new Label("Confirm password:"), 0, 3);
        registerForm.add(confirmPassword, 1, 3);

        dialog.getDialogPane().setContent(registerForm);

        dialog.getDialogPane().getButtonTypes().addAll(
                ButtonType.OK,
                ButtonType.CANCEL
        );

        dialog.showAndWait().ifPresent(result -> {

            if (result == ButtonType.OK) {

                String username = newUsername.getText().trim();
                String name = fullName.getText().trim();
                String password = newPassword.getText();

                if (username.isBlank() || name.isBlank()) {

                    outputArea.appendText(
                            "ERROR: Complete all fields.\n"
                    );

                    return;
                }

                if (password.length() < 15
                        || password.length() > 128) {

                    outputArea.appendText(
                            "ERROR: Password must contain 15-128 characters.\n"
                    );

                    return;
                }

                if (!password.equals(confirmPassword.getText())) {

                    outputArea.appendText(
                            "ERROR: Passwords do not match.\n"
                    );

                    return;
                }

                send(
                        MessageType.REGISTER_REQUEST,
                        Map.of(
                                "username", username,
                                "fullName", name,
                                "password", password
                        )
                );
            }
        });

        newPassword.clear();
        confirmPassword.clear();
    }
    private void logoutCurrentSession() {

        String token = sessionToken;
        Integer library = loggedInLibrary;

        sessionToken = null;
        loggedInUsername = null;
        loggedInLibrary = null;
        loggedInRole = null;

        if (token != null && library != null) {

            try {

                client.send(
                        library,
                        MessageType.LOGOUT_REQUEST,
                        Map.of("sessionToken", token)
                );

                outputArea.clear();

                outputArea.appendText(
                        "Logout requested.\n"
                );

            } catch (Exception e) {

                outputArea.clear();

                outputArea.appendText(
                        "Local session cleared. Server logout failed.\n"
                );
            }
        }
    }
    private void send(
            MessageType type,
            Map<String, Object> payload) {

        try {

            Map<String, Object> data = new HashMap<>(payload);

            if (type != MessageType.LOGIN_REQUEST
                    && type != MessageType.REGISTER_REQUEST
                    && type != MessageType.COMPARE_PRICES) {

                if (sessionToken == null
                        || loggedInLibrary == null
                        || !loggedInLibrary.equals(libraryBox.getValue())) {

                    outputArea.appendText(
                            "Please login first.\n"
                    );

                    return;
                }

                data.put("sessionToken", sessionToken);
            }

            client.send(
                    libraryBox.getValue(),
                    type,
                    data
            );

            outputArea.appendText(
                    "Request sent to Library "
                            + libraryBox.getValue()
                            + ": " + type + "\n"
            );

        } catch (Exception e) {

            outputArea.appendText(
                    "Error: " + e.getMessage() + "\n"
            );
        }
    }

    @Override
    public void stop() throws Exception {

        if (client != null) {
            try {
                logoutCurrentSession();
            } finally {
                client.close();
            }
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}