package ethiowork.identityservice.exception;

import java.util.List;

public class ManagerChangeBlockedException extends RuntimeException {

    private final List<String> blockingProjects;

    public ManagerChangeBlockedException(String message, List<String> blockingProjects) {
        super(message);
        this.blockingProjects = List.copyOf(blockingProjects);
    }

    public List<String> getBlockingProjects() {
        return blockingProjects;
    }
}
