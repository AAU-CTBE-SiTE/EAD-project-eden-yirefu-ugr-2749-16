package ethiowork.workmanagementservice.exception;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import ethiowork.workmanagementservice.security.TraceIdFilter;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public static final String EMAIL_UNIQUE_CONSTRAINT = "uk_employees_email";
    public static final String CLIENT_NAME_UNIQUE_CONSTRAINT = "uk_clients_name";
    public static final String PROJECT_MEMBER_UNIQUE_CONSTRAINT = "uk_project_members_project_employee";

    private static final Pattern UNIQUE_EMAIL_CONSTRAINT_MESSAGE = Pattern.compile(
            "(?i)(?:unique constraint|constraint|index|violation:)\\s+[\"']?(?:[a-z0-9_]+\\.)?uk_employees_email(?:_index_[a-z0-9_]+)?[\"']?(?![a-z0-9_])"
    );
    private static final Pattern UNIQUE_CLIENT_NAME_CONSTRAINT_MESSAGE = Pattern.compile(
            "(?i)(?:unique constraint|constraint|index|violation:)\\s+[\"']?(?:[a-z0-9_]+\\.)?uk_clients_name(?:_index_[a-z0-9_]+)?[\"']?(?![a-z0-9_])"
    );
    private static final Pattern UNIQUE_PROJECT_MEMBER_CONSTRAINT_MESSAGE = Pattern.compile(
            "(?i)(?:unique constraint|constraint|index|violation:)\\s+[\"']?(?:[a-z0-9_]+\\.)?uk_project_members_project_employee(?:_index_[a-z0-9_]+)?[\"']?(?![a-z0-9_])"
    );

    @ExceptionHandler({EmployeeNotFoundException.class, ResourceNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource not found");
        return withTraceId(problem);
    }

    @ExceptionHandler(DuplicateEmployeeEmailException.class)
    public ProblemDetail handleDuplicateEmail(DuplicateEmployeeEmailException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Email already exists");
        return withTraceId(problem);
    }

    @ExceptionHandler({EmployeeOperationConflictException.class, ResourceConflictException.class})
    public ProblemDetail handleOperationConflict(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Operation not permitted");
        return withTraceId(problem);
    }

    @ExceptionHandler(BusinessAccessDeniedException.class)
    public ProblemDetail handleAccessDenied(BusinessAccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Forbidden");
        return withTraceId(problem);
    }

    @ExceptionHandler(IdentitySyncException.class)
    public ProblemDetail handleIdentitySync(IdentitySyncException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setTitle("Identity synchronization pending");
        if (ex.getEmployeeId() != null) {
            problem.setProperty("employeeId", ex.getEmployeeId().toString());
        }
        if (ex.getProvisioningStatus() != null) {
            problem.setProperty("provisioningStatus", ex.getProvisioningStatus().name());
        }
        return withTraceId(problem);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        if (isDuplicateEmailConstraintViolation(ex)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT,
                    "An employee with this email already exists."
            );
            problem.setTitle("Email already exists");
            return withTraceId(problem);
        }
        if (matchesUniqueConstraint(ex, CLIENT_NAME_UNIQUE_CONSTRAINT, UNIQUE_CLIENT_NAME_CONSTRAINT_MESSAGE)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT,
                    "A client with this name already exists."
            );
            problem.setTitle("Client name already exists");
            return withTraceId(problem);
        }
        if (matchesUniqueConstraint(ex, PROJECT_MEMBER_UNIQUE_CONSTRAINT, UNIQUE_PROJECT_MEMBER_CONSTRAINT_MESSAGE)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT,
                    "Employee is already a member of this project."
            );
            problem.setTitle("Duplicate project membership");
            return withTraceId(problem);
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred."
        );
        problem.setTitle("Internal server error");
        return withTraceId(problem);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid request");
        return withTraceId(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed.");
        problem.setTitle("Invalid request");
        problem.setProperty("errors", fieldErrors);
        return withTraceId(problem);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ProblemDetail handleBadPayload(Exception ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Malformed request parameter or body."
        );
        problem.setTitle("Invalid request");
        return withTraceId(problem);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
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
        return matchesUniqueConstraint(exception, EMAIL_UNIQUE_CONSTRAINT, UNIQUE_EMAIL_CONSTRAINT_MESSAGE);
    }

    private static boolean matchesUniqueConstraint(
            Throwable exception,
            String exactConstraintName,
            Pattern messagePattern
    ) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve) {
                String constraintName = normalizeConstraintName(cve.getConstraintName());
                if (exactConstraintName.equalsIgnoreCase(constraintName)) {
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
