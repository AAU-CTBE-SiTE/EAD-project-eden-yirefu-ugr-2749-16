package ethiowork.workmanagementservice.exception;

public class DuplicateEmployeeEmailException extends RuntimeException {
    public DuplicateEmployeeEmailException(String message) {
        super(message);
    }
}
