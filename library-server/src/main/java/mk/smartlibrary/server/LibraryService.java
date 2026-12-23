package mk.smartlibrary.server;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
public class LibraryService {

    private final JdbcTemplate jdbc;

    public LibraryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // SEARCH BOOKS
    public List<Map<String, Object>> searchBooks(
            String title,
            String author,
            String category) {

        return jdbc.queryForList("""
                SELECT b.id, b.title, b.author,
                       b.category, b.price,
                       COUNT(c.id) FILTER (
                           WHERE c.status = 'AVAILABLE'
                       ) AS available
                FROM books b
                LEFT JOIN book_copies c ON b.id = c.book_id
                WHERE LOWER(b.title) LIKE LOWER(?)
                  AND LOWER(b.author) LIKE LOWER(?)
                  AND LOWER(b.category) LIKE LOWER(?)
                GROUP BY b.id
                ORDER BY b.title
                """,
                "%" + title + "%",
                "%" + author + "%",
                "%" + category + "%"
        );
    }

    // LOGIN
    public List<Map<String, Object>> login(String username) {

        return jdbc.queryForList("""
                SELECT id, username, full_name, role
                FROM users
                WHERE username = ?
                """, username);
    }

    // RESERVE BOOK
    @Transactional
    public Map<String, Object> reserveBook(
            long bookId, String username) {

        Boolean userExists = jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM users
                WHERE username = ?
            )
            """, Boolean.class, username);

        if (!Boolean.TRUE.equals(userExists)) {
            return Map.of(
                    "success", false,
                    "reason", "USER_NOT_FOUND",
                    "message", "User not found"
            );
        }

        Boolean bookExists = jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM books
                WHERE id = ?
            )
            """, Boolean.class, bookId);

        if (!Boolean.TRUE.equals(bookExists)) {
            return Map.of(
                    "success", false,
                    "reason", "BOOK_NOT_FOUND",
                    "message", "Book not found"
            );
        }

        List<Long> copies = jdbc.queryForList("""
            SELECT id
            FROM book_copies
            WHERE book_id = ?
              AND status = 'AVAILABLE'
            ORDER BY id
            LIMIT 1
            FOR UPDATE
            """, Long.class, bookId);

        if (copies.isEmpty()) {
            return Map.of(
                    "success", false,
                    "reason", "NO_AVAILABLE_COPIES",
                    "message", "No available copies"
            );
        }

        long copyId = copies.getFirst();

        jdbc.update("""
            UPDATE book_copies
            SET status = 'RESERVED'
            WHERE id = ?
            """, copyId);

        jdbc.update("""
            INSERT INTO reservations
            (copy_id, username, status)
            VALUES (?, ?, 'ACTIVE')
            """, copyId, username);

        return Map.of(
                "success", true,
                "copyId", copyId,
                "message", "Book reserved successfully"
        );
    }   // BORROW BOOK
    @Transactional
    public Map<String, Object> borrowBook(
            long copyId, String username) {

        int updated = jdbc.update("""
                UPDATE book_copies
                SET status = 'BORROWED'
                WHERE id = ?
                  AND status = 'RESERVED'
                  AND EXISTS (
                      SELECT 1 FROM reservations
                      WHERE copy_id = ?
                        AND username = ?
                        AND status = 'ACTIVE'
                  )
                """, copyId, copyId, username);

        if (updated == 0) {
            return Map.of(
                    "success", false,
                    "message", "No valid reservation"
            );
        }

        jdbc.update("""
                UPDATE reservations
                SET status = 'COMPLETED'
                WHERE copy_id = ?
                  AND username = ?
                  AND status = 'ACTIVE'
                """, copyId, username);

        jdbc.update("""
                INSERT INTO loans
                (copy_id, username, status)
                VALUES (?, ?, 'ACTIVE')
                """, copyId, username);

        return Map.of(
                "success", true,
                "message", "Book borrowed successfully"
        );
    }

    // RETURN BOOK
    @Transactional
    public Map<String, Object> returnBook(
            long copyId, String username) {

        List<Long> books = jdbc.queryForList("""
                SELECT book_id
                FROM book_copies
                WHERE id = ?
                  AND status = 'BORROWED'
                FOR UPDATE
                """, Long.class, copyId);

        if (books.isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "Book is not borrowed"
            );
        }

        int updated = jdbc.update("""
                UPDATE loans
                SET status = 'RETURNED',
                    returned_at = CURRENT_TIMESTAMP
                WHERE copy_id = ?
                  AND username = ?
                  AND status = 'ACTIVE'
                """, copyId, username);

        if (updated == 0) {
            return Map.of(
                    "success", false,
                    "message", "Active loan not found"
            );
        }

        jdbc.update("""
                UPDATE book_copies
                SET status = 'AVAILABLE'
                WHERE id = ?
                """, copyId);

        long bookId = books.getFirst();

        List<String> waitingUsers = jdbc.queryForList("""
                SELECT username
                FROM waiting_list
                WHERE book_id = ?
                  AND status = 'WAITING'
                ORDER BY created_at, id
                """, String.class, bookId);

        for (String waitingUser : waitingUsers) {
            jdbc.update("""
                    INSERT INTO notifications
                    (username, message)
                    VALUES (?, ?)
                    """, waitingUser,
                    "A book you are waiting for is available.");
        }

        return Map.of(
                "success", true,
                "message", "Book returned successfully"
        );
    }

    // JOIN WAITING LIST
    @Transactional
    public Map<String, Object> joinWaitingList(
            long bookId, String username) {

        jdbc.update("""
                INSERT INTO waiting_list
                (book_id, username, status)
                VALUES (?, ?, 'WAITING')
                """, bookId, username);

        return Map.of(
                "success", true,
                "message", "Added to waiting list"
        );
    }

    // GET NOTIFICATIONS
    public List<Map<String, Object>> getNotifications(
            String username) {

        return jdbc.queryForList("""
                SELECT id, message, created_at, is_read
                FROM notifications
                WHERE username = ?
                ORDER BY created_at DESC
                """, username);
    }

    // GET BOOK PRICES
    public List<Map<String, Object>> comparePrices(
            String title) {

        return jdbc.queryForList("""
                SELECT id, title, author, price
                FROM books
                WHERE LOWER(title) LIKE LOWER(?)
                ORDER BY price
                """, "%" + title + "%");
    }
    // CREATE TRANSFER REQUEST
    @Transactional
    public Map<String, Object> createTransfer(
            String requestId,
            long bookId,
            int sourceLibrary,
            int targetLibrary,
            String username) {

        jdbc.update("""
                INSERT INTO transfers
                (request_id, book_id, source_library,
                 target_library, username, status)
                VALUES (?, ?, ?, ?, ?, 'PENDING')
                ON CONFLICT (request_id) DO NOTHING
                """,
                requestId,
                bookId,
                sourceLibrary,
                targetLibrary,
                username
        );

        return Map.of(
                "success", true,
                "requestId", requestId,
                "status", "PENDING",
                "message", "Transfer request created"
        );
    }
    public List<Map<String, Object>> getBookIdentity(long bookId) {

        return jdbc.queryForList("""
            SELECT title, author
            FROM books
            WHERE id = ?
            """, bookId);
    }
    // PREPARE OUTGOING TRANSFER
    @Transactional
    public Map<String, Object> prepareOutgoingTransfer(
            String requestId,
            long requesterBookId,
            String title,
            String author,
            int requesterLibrary,
            String username) {

        jdbc.update("""
            INSERT INTO outgoing_transfers
            (request_id, requester_library,
             requester_book_id, username, status)
            VALUES (?, ?, ?, ?, 'PENDING')
            ON CONFLICT (request_id) DO NOTHING
            """,
                requestId,
                requesterLibrary,
                requesterBookId,
                username
        );

        Map<String, Object> existing = jdbc.queryForMap("""
            SELECT status, copy_id
            FROM outgoing_transfers
            WHERE request_id = ?
            FOR UPDATE
            """, requestId);

        String currentStatus = existing.get("status").toString();

        // Prevent repeated processing
        if ("APPROVED".equals(currentStatus)
                || "COMPLETED".equals(currentStatus)) {
            return Map.of(
                    "success", true,
                    "status", "APPROVED",
                    "copyId", existing.get("copy_id")
            );
        }

        if (!"PENDING".equals(currentStatus)) {
            return Map.of(
                    "success", false,
                    "status", currentStatus
            );
        }

        List<Long> copies = jdbc.queryForList("""
            SELECT c.id
            FROM book_copies c
            JOIN books b ON b.id = c.book_id
            WHERE LOWER(TRIM(b.title)) = LOWER(TRIM(?))
              AND LOWER(TRIM(b.author)) = LOWER(TRIM(?))
              AND c.status = 'AVAILABLE'
            ORDER BY c.id
            LIMIT 1
            FOR UPDATE OF c
            """, Long.class, title, author);

        if (copies.isEmpty()) {

            jdbc.update("""
                UPDATE outgoing_transfers
                SET status = 'REJECTED'
                WHERE request_id = ?
                """, requestId);

            return Map.of(
                    "success", false,
                    "status", "REJECTED"
            );
        }

        long copyId = copies.getFirst();

        jdbc.update("""
            UPDATE book_copies
            SET status = 'IN_TRANSFER'
            WHERE id = ?
            """, copyId);

        jdbc.update("""
            UPDATE outgoing_transfers
            SET copy_id = ?, status = 'APPROVED'
            WHERE request_id = ?
            """, copyId, requestId);

        return Map.of(
                "success", true,
                "status", "APPROVED",
                "copyId", copyId
        );
    }
    // CHECK BOOK AVAILABILITY
    public boolean isBookAvailable(long bookId) {

        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM book_copies
                WHERE book_id = ?
                  AND status = 'AVAILABLE'
                """, Integer.class, bookId);

        return count != null && count > 0;
    }
    // CONFIRM TRANSFER ARRIVAL - LIBRARIAN
    @Transactional
    public Map<String, Object> confirmTransfer(
            String requestId, String username) {

        Boolean librarian = jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM users
                WHERE username = ?
                  AND role = 'LIBRARIAN'
            )
            """, Boolean.class, username);

        if (!Boolean.TRUE.equals(librarian)) {
            return Map.of(
                    "success", false,
                    "message", "Access denied"
            );
        }

        List<Map<String, Object>> transfers =
                jdbc.queryForList("""
                    SELECT status, source_library, source_copy_id
                    FROM transfers
                    WHERE request_id = ?
                    FOR UPDATE
                    """, requestId);

        if (transfers.isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "Transfer not found"
            );
        }

        Map<String, Object> transfer = transfers.getFirst();

        String status = transfer.get("status").toString();

        if ("COMPLETED".equals(status)) {
            return Map.of(
                    "success", true,
                    "status", "COMPLETED",
                    "message", "Transfer already completed"
            );
        }

        if (!"APPROVED".equals(status)
                && !"COMPLETION_PENDING".equals(status)) {

            return Map.of(
                    "success", false,
                    "message", "Transfer is not approved"
            );
        }

        if (transfer.get("source_copy_id") == null) {
            return Map.of(
                    "success", false,
                    "message", "No source copy assigned"
            );
        }

        jdbc.update("""
            UPDATE transfers
            SET status = 'COMPLETION_PENDING'
            WHERE request_id = ?
            """, requestId);

        return Map.of(
                "success", true,
                "requestId", requestId,
                "status", "COMPLETION_PENDING",
                "sourceLibrary", transfer.get("source_library"),
                "sourceCopyId", transfer.get("source_copy_id"),
                "message", "Transfer completion requested"
        );
    }
    // COMPLETE OUTGOING TRANSFER
    @Transactional
    public Map<String, Object> completeOutgoingTransfer(
            String requestId,
            int requesterLibrary,
            long expectedCopyId) {

        List<Map<String, Object>> transfers =
                jdbc.queryForList("""
                    SELECT requester_library, copy_id, status
                    FROM outgoing_transfers
                    WHERE request_id = ?
                    FOR UPDATE
                    """, requestId);

        if (transfers.isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "Outgoing transfer not found"
            );
        }

        Map<String, Object> transfer = transfers.getFirst();

        int storedLibrary =
                ((Number) transfer.get("requester_library")).intValue();

        Object storedCopyId = transfer.get("copy_id");

        if (storedLibrary != requesterLibrary
                || storedCopyId == null
                || ((Number) storedCopyId).longValue()
                != expectedCopyId) {

            return Map.of(
                    "success", false,
                    "message", "Transfer details do not match"
            );
        }

        long copyId = ((Number) storedCopyId).longValue();
        String status = transfer.get("status").toString();

        if ("COMPLETED".equals(status)) {
            return Map.of(
                    "success", true,
                    "status", "COMPLETED",
                    "copyId", copyId
            );
        }

        if (!"APPROVED".equals(status)) {
            return Map.of(
                    "success", false,
                    "message", "Outgoing transfer is not approved"
            );
        }

        int updated = jdbc.update("""
            UPDATE book_copies
            SET status = 'TRANSFERRED'
            WHERE id = ?
              AND status = 'IN_TRANSFER'
            """, copyId);

        if (updated == 0) {
            return Map.of(
                    "success", false,
                    "message", "Copy is not in transfer"
            );
        }

        jdbc.update("""
            UPDATE outgoing_transfers
            SET status = 'COMPLETED'
            WHERE request_id = ?
            """, requestId);

        return Map.of(
                "success", true,
                "status", "COMPLETED",
                "copyId", copyId
        );
    }
    // COMPLETE INCOMING TRANSFER
    @Transactional
    public Map<String, Object> completeIncomingTransfer(
            String requestId,
            int sourceLibrary,
            long sourceCopyId) {

        List<Map<String, Object>> transfers =
                jdbc.queryForList("""
                    SELECT book_id, username, status,
                           source_library, source_copy_id,
                           received_copy_id
                    FROM transfers
                    WHERE request_id = ?
                    FOR UPDATE
                    """, requestId);

        if (transfers.isEmpty()) {
            return Map.of(
                    "success", false,
                    "message", "Transfer not found"
            );
        }

        Map<String, Object> transfer = transfers.getFirst();

        int storedSourceLibrary =
                ((Number) transfer.get("source_library")).intValue();

        Object storedSourceCopyId = transfer.get("source_copy_id");

        if (storedSourceLibrary != sourceLibrary
                || storedSourceCopyId == null
                || ((Number) storedSourceCopyId).longValue()
                != sourceCopyId) {

            return Map.of(
                    "success", false,
                    "message", "Transfer details do not match"
            );
        }

        String status = transfer.get("status").toString();

        // Prevent duplicate copies
        if ("COMPLETED".equals(status)) {
            return Map.of(
                    "success", true,
                    "status", "COMPLETED",
                    "copyId", transfer.get("received_copy_id")
            );
        }

        if (!"COMPLETION_PENDING".equals(status)) {
            return Map.of(
                    "success", false,
                    "message", "Transfer is not ready for completion"
            );
        }

        long bookId =
                ((Number) transfer.get("book_id")).longValue();

        String username = transfer.get("username").toString();

        // Create the received copy
        Long newCopyId = jdbc.queryForObject("""
            INSERT INTO book_copies (book_id, status)
            VALUES (?, 'RESERVED')
            RETURNING id
            """, Long.class, bookId);

        // Create a reservation for the user
        jdbc.update("""
            INSERT INTO reservations
            (copy_id, username, status)
            VALUES (?, ?, 'ACTIVE')
            """, newCopyId, username);

        // Complete the transfer
        jdbc.update("""
            UPDATE transfers
            SET status = 'COMPLETED',
                received_copy_id = ?
            WHERE request_id = ?
            """, newCopyId, requestId);

        // Notify the user
        jdbc.update("""
            INSERT INTO notifications
            (username, message)
            VALUES (?, ?)
            """,
                username,
                "Your transferred book has arrived. "
                        + "You can pick it up. Copy ID: "
                        + newCopyId
        );

        return Map.of(
                "success", true,
                "status", "COMPLETED",
                "copyId", newCopyId,
                "message", "Transfer completed successfully"
        );
    }
    // RECORD INCOMING TRANSFER DECISION
    @Transactional
    public void recordTransferDecision(
            String requestId,
            String status,
            Long sourceCopyId) {

        jdbc.update("""
            UPDATE transfers
            SET status = ?, source_copy_id = ?
            WHERE request_id = ?
              AND status = 'PENDING'
            """, status, sourceCopyId, requestId);
    }
    // UPDATE TRANSFER STATUS
    @Transactional
    public void updateTransferStatus(
            String requestId, String status) {

        jdbc.update("""
                UPDATE transfers
                SET status = ?
                WHERE request_id = ?
                """, status, requestId);
    }
    // ADD BOOK - LIBRARIAN
    @Transactional
    public Map<String, Object> addBook(
            String username,
            String title,
            String author,
            String category,
            double price,
            int copies) {

        Integer librarian = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM users
                WHERE username = ?
                  AND role = 'LIBRARIAN'
                """, Integer.class, username);

        if (librarian == null || librarian == 0) {
            return Map.of(
                    "success", false,
                    "message", "Access denied"
            );
        }

        if (title.isBlank() || author.isBlank()
                || category.isBlank()
                || !Double.isFinite(price)
                || price < 0 || copies < 1
                || copies > 1000) {

            return Map.of(
                    "success", false,
                    "message", "Invalid book data"
            );
        }

        Long bookId = jdbc.queryForObject("""
                INSERT INTO books
                (title, author, category, price)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, Long.class,
                title, author, category, price);

        for (int i = 0; i < copies; i++) {

            jdbc.update("""
                    INSERT INTO book_copies
                    (book_id, status)
                    VALUES (?, 'AVAILABLE')
                    """, bookId);
        }

        return Map.of(
                "success", true,
                "bookId", bookId,
                "copies", copies,
                "message", "Book added successfully"
        );
    }
}