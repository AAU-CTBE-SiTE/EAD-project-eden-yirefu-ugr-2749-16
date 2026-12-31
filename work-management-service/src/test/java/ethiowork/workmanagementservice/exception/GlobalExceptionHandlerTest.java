package ethiowork.workmanagementservice.exception;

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
    void duplicateEmailConstraintReturns409() {
        SQLException sqlException = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uk_employees_email\"",
                "23505"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "could not execute statement",
                sqlException,
                "uk_employees_email"
        );
        ProblemDetail response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("constraint violation", cve)
        );
        assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(response.getTitle()).isEqualTo("Email already exists");
    }

    @Test
    void h2DuplicateEmailIndexMessageReturns409() {
        SQLException sqlException = new SQLException(
                "Unique index or primary key violation: \"PUBLIC.UK_EMPLOYEES_EMAIL_INDEX_4 ON PUBLIC.EMPLOYEES(EMAIL)\"",
                "23505"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "could not execute statement",
                sqlException,
                null
        );
        ProblemDetail response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("constraint violation", cve)
        );
        assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
    }

    @Test
    void unrelatedIntegrityViolationReturns500() {
        SQLException sqlException = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uk_employees_user_id\"",
                "23505"
        );
        ConstraintViolationException cve = new ConstraintViolationException(
                "could not execute statement",
                sqlException,
                "uk_employees_user_id"
        );
        ProblemDetail response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("constraint violation", cve)
        );
        assertThat(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(response.getTitle()).isEqualTo("Internal server error");
    }
}
