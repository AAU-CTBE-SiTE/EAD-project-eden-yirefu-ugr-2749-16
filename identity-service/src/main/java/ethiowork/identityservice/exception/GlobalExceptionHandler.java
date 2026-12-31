package ethiowork.identityservice.exception;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import ethiowork.identityservice.security.TraceIdFilter;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    public static final String EMAIL_UNIQUE_CONSTRAINT = "uk_users_email";
    public static final String PROVISIONING_REQUEST_UNIQUE_CONSTRAINT = "uk_users_provisioning_request_id";

    private static final Pattern UNIQUE_EMAIL_CONSTRAINT_MESSAGE = Pattern.compile(
            "(?i)(?:unique constraint|constraint|index|violation:)\\s+[\"']?(?:[a-z0-9_]+\\.)?uk_users_email(?:_index_[a-z0-9_]+)?[\"']?(?![a-z0-9_])"
    );
    private static final Pattern UNIQUE_PROVISIONING_REQUEST_CONSTRAINT_MESSAGE = Pattern.compile(
            "(?i)(?:unique constraint|constraint|index|violation:)\\s+[\"']?(?:[a-z0-9_]+\\.)?uk_users_provisioning_request_id(?:_index_[a-z0-9_]+)?[\"']?(?![a-z0-9_])"
    );

    @ExceptionHandler(InvalidCredentialsException.class)
    public ProblemDetail handleInvalidCredentials(
            InvalidCredentialsException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED,
                ex.getMessage()
        );

        problem.setTitle("Authentication failed");

        return withTraceId(problem);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ProblemDetail handleDuplicateEmail(
            DuplicateEmailException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );

        problem.setTitle("Email already exists");

        return withTraceId(problem);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex
    ) {
        if (isDuplicateEmailConstraintViolation(ex)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT,
                    "An account with this email already exists."
            );
            problem.setTitle("Email already exists");
            return withTraceId(problem);
        }

        // Do not disguise unrelated integrity or database errors as duplicate-email conflicts.
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred."
        );
        problem.setTitle("Internal server error");
        return withTraceId(problem);
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ProblemDetail handleNotFound(
            AccountNotFoundException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                ex.getMessage()
        );

        problem.setTitle("Account not found");

        return withTraceId(problem);
    }

    @ExceptionHandler(LastActiveAdminException.class)
    public ProblemDetail handleLastActiveAdmin(
            LastActiveAdminException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );

        problem.setTitle("Last active administrator");

        return withTraceId(problem);
    }

    @ExceptionHandler(InvalidRoleTransitionException.class)
    public ProblemDetail handleInvalidRoleTransition(
            InvalidRoleTransitionException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );

        problem.setTitle("Role change not permitted");

        return withTraceId(problem);
    }

    @ExceptionHandler(ManagerChangeBlockedException.class)
    public ProblemDetail handleManagerChangeBlocked(ManagerChangeBlockedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );
        problem.setTitle("Manager has active projects");
        problem.setProperty("blockingProjects", ex.getBlockingProjects());
        return withTraceId(problem);
    }

    @ExceptionHandler(WorkManagementUnavailableException.class)
    public ProblemDetail handleWorkManagementUnavailable(WorkManagementUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                ex.getMessage()
        );
        problem.setTitle("Manager change workflow cancelled");
        return withTraceId(problem);
    }

    @ExceptionHandler(InvalidAccountOperationException.class)
    public ProblemDetail handleInvalidAccountOperation(
            InvalidAccountOperationException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );

        problem.setTitle("Operation not permitted");

        return withTraceId(problem);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleConflict(
            IllegalStateException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );

        problem.setTitle("Operation conflict");

        return withTraceId(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException ex
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Validation failed."
        );

        problem.setTitle("Invalid request");
        problem.setProperty("errors", fieldErrors);

        return withTraceId(problem);
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public ProblemDetail handleBadRequest(Exception ex) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Malformed request parameter or JSON body."
        );

        problem.setTitle("Invalid request");

        return withTraceId(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(
            AccessDeniedException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                "Access denied."
        );

        problem.setTitle("Forbidden");

        return withTraceId(problem);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred."
        );

        problem.setTitle("Internal server error");

        return withTraceId(problem);
    }

    private ProblemDetail withTraceId(ProblemDetail problem) {
        problem.setProperty("traceId", TraceIdFilter.currentTraceId());
        return problem;
    }
    public static boolean isDuplicateEmailConstraintViolation(Throwable exception) {
        return isConstraintViolation(exception, EMAIL_UNIQUE_CONSTRAINT, UNIQUE_EMAIL_CONSTRAINT_MESSAGE);
    }

    public static boolean isDuplicateProvisioningRequestConstraintViolation(Throwable exception) {
        return isConstraintViolation(
                exception,
                PROVISIONING_REQUEST_UNIQUE_CONSTRAINT,
                UNIQUE_PROVISIONING_REQUEST_CONSTRAINT_MESSAGE
        );
    }

    private static boolean isConstraintViolation(
            Throwable exception,
            String expectedConstraint,
            Pattern messagePattern
    ) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve) {
                String constraintName = normalizeConstraintName(cve.getConstraintName());
                if (expectedConstraint.equalsIgnoreCase(constraintName)) {
                    return true;
                }
                if (isUniqueSqlException(cve.getSQLException(), messagePattern)) {
                    return true;
                }
            } else if (current instanceof SQLException sqlException) {
                if (isUniqueSqlException(sqlException, messagePattern)) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isUniqueSqlException(SQLException sqlException, Pattern messagePattern) {
        if (sqlException == null) {
            return false;
        }
        String sqlState = sqlException.getSQLState();
        String message = sqlException.getMessage();
        return "23505".equals(sqlState)
                && message != null
                && messagePattern.matcher(message).find();
    }

    private static String normalizeConstraintName(String rawName) {
        if (rawName == null) {
            return null;
        }
        String trimmed = rawName.trim().replace("\"", "").replace("'", "");
        int lastDot = trimmed.lastIndexOf('.');
        String unqualified = lastDot >= 0 ? trimmed.substring(lastDot + 1) : trimmed;
        return unqualified.toLowerCase(Locale.ROOT);
    }
}
