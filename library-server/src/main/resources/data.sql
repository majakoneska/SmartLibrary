INSERT INTO users (id, username, full_name, role)
VALUES
    (1, 'student', 'Test Student', 'USER'),
    (2, 'librarian', 'Test Librarian', 'LIBRARIAN')
    ON CONFLICT DO NOTHING;

INSERT INTO books (id, title, author, category, price)
VALUES
    (1, 'Harry Potter', 'J. K. Rowling', 'Fantasy', 150.00),
    (2, 'The Hobbit', 'J. R. R. Tolkien', 'Fantasy', 120.00),
    (3, '1984', 'George Orwell', 'Fiction', 100.00)
    ON CONFLICT DO NOTHING;

INSERT INTO book_copies (id, book_id, status)
VALUES
    (1, 1, 'AVAILABLE'),
    (2, 1, 'AVAILABLE'),
    (3, 2, 'AVAILABLE'),
    (4, 3, 'AVAILABLE')
    ON CONFLICT DO NOTHING;

SELECT setval('users_id_seq', (SELECT MAX(id) FROM users));
SELECT setval('books_id_seq', (SELECT MAX(id) FROM books));
SELECT setval('book_copies_id_seq', (SELECT MAX(id) FROM book_copies));