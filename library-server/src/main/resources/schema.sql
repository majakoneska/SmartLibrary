CREATE TABLE IF NOT EXISTS books (
                                     id BIGSERIAL PRIMARY KEY,
                                     title VARCHAR(255) NOT NULL,
    author VARCHAR(255) NOT NULL,
    category VARCHAR(100) NOT NULL,
    price NUMERIC(10,2) NOT NULL DEFAULT 0
    );

CREATE TABLE IF NOT EXISTS book_copies (
                                           id BIGSERIAL PRIMARY KEY,
                                           book_id BIGINT NOT NULL REFERENCES books(id),
    status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE'
    );

CREATE TABLE IF NOT EXISTS users (
                                     id BIGSERIAL PRIMARY KEY,
                                     username VARCHAR(100) UNIQUE NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'USER'
    );

CREATE TABLE IF NOT EXISTS reservations (
                                            id BIGSERIAL PRIMARY KEY,
                                            copy_id BIGINT NOT NULL REFERENCES book_copies(id),
    username VARCHAR(100) NOT NULL REFERENCES users(username),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );

CREATE UNIQUE INDEX IF NOT EXISTS unique_active_reservation
    ON reservations(copy_id)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS loans (
                                     id BIGSERIAL PRIMARY KEY,
                                     copy_id BIGINT NOT NULL REFERENCES book_copies(id),
    username VARCHAR(100) NOT NULL REFERENCES users(username),
    borrowed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    returned_at TIMESTAMP,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'
    );

CREATE UNIQUE INDEX IF NOT EXISTS unique_active_loan
    ON loans(copy_id)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS waiting_list (
                                            id BIGSERIAL PRIMARY KEY,
                                            book_id BIGINT NOT NULL REFERENCES books(id),
    username VARCHAR(100) NOT NULL REFERENCES users(username),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(30) NOT NULL DEFAULT 'WAITING'
    );

CREATE TABLE IF NOT EXISTS notifications (
                                             id BIGSERIAL PRIMARY KEY,
                                             username VARCHAR(100) NOT NULL REFERENCES users(username),
    message TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    is_read BOOLEAN DEFAULT FALSE
    );

CREATE TABLE IF NOT EXISTS transfers (
                                         id BIGSERIAL PRIMARY KEY,
                                         request_id VARCHAR(100) UNIQUE NOT NULL,
    book_id BIGINT NOT NULL REFERENCES books(id),
    source_library INTEGER NOT NULL,
    target_library INTEGER NOT NULL,
    username VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );

CREATE TABLE IF NOT EXISTS processed_messages (
                                                  message_id VARCHAR(100) PRIMARY KEY,
    processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );