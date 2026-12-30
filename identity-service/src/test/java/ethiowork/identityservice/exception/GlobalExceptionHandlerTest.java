package ethiowork.identityservice.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsExactUkUsersEmailConstraintViolationTo409() {
        SQLException sql = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uk_users_email\"",
                "23505"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "duplicate email", sql, "uk_users_email"
        );
        DataIntegrityViolationException ex = new DataIntegrityViolationException("insert failed", cve);

        ProblemDetail response = handler.handleDataIntegrityViolation(ex);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(response.getTitle()).isEqualTo("Email already exists");
    }

    @Test
    void mapsSchemaQualifiedUkUsersEmailConstraintViolationTo409() {
        SQLException sql = new SQLException("Unique index or primary key violation", "23505");
        ConstraintViolationException cve = new ConstraintViolationException(
                "duplicate email", sql, "PUBLIC.UK_USERS_EMAIL"
        );
        DataIntegrityViolationException ex = new DataIntegrityViolationException("insert failed", cve);

        ProblemDetail response = handler.handleDataIntegrityViolation(ex);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
    }

    @Test
    void doesNotMapUnrelatedIntegrityViolationTo409() {
        SQLException sql = new SQLException(
                "ERROR: new row violates check constraint \"chk_users_role\"",
                "23514"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "check failed", sql, "chk_users_role"
        );
        DataIntegrityViolationException ex = new DataIntegrityViolationException("insert failed", cve);

        ProblemDetail response = handler.handleDataIntegrityViolation(ex);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(response.getTitle()).isEqualTo("Internal server error");
    }

    @Test
    void doesNotMapOtherUniqueConstraintWithEmailInNameTo409() {
        SQLException sql = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uk_users_email_backup\"",
                "23505"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "other constraint", sql, "uk_users_email_backup"
        );
        DataIntegrityViolationException ex = new DataIntegrityViolationException("insert failed", cve);

        ProblemDetail response = handler.handleDataIntegrityViolation(ex);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    }
}
