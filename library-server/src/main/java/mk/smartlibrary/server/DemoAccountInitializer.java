package mk.smartlibrary.server;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DemoAccountInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Value("${DEMO_STUDENT_PASSWORD:}")
    private String studentPassword;

    @Value("${DEMO_LIBRARIAN_PASSWORD:}")
    private String librarianPassword;

    public DemoAccountInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {

        initializePassword("student", studentPassword);
        initializePassword("librarian", librarianPassword);
    }

    private void initializePassword(
            String username, String password) {

        Boolean needsPassword = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM users
                    WHERE username = ?
                      AND password_hash IS NULL
                )
                """, Boolean.class, username);

        if (!Boolean.TRUE.equals(needsPassword)) {
            return;
        }

        if (password.length() < 15
                || password.length() > 128) {

            System.out.println(
                    "Demo password not configured for: "
                            + username
            );

            return;
        }

        jdbc.update("""
                UPDATE users
                SET password_hash = ?
                WHERE username = ?
                  AND password_hash IS NULL
                """,
                PasswordHasher.hash(password),
                username
        );

        System.out.println(
                "Password initialized for: " + username
        );
    }
}