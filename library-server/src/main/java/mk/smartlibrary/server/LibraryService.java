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

        List<Long> copies = jdbc.queryForList("""
                SELECT id
                FROM book_copies
                WHERE book_id = ?
                  AND status = 'AVAILABLE'
                ORDER BY id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, Long.class, bookId);

        if (copies.isEmpty()) {
            return Map.of(
                    "success", false,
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
    }    // BORROW BOOK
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