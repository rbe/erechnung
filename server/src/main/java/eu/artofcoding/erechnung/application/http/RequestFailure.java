package eu.artofcoding.erechnung.application.http;

/**
 * A request that the server refuses with a status below 500. The message is a text for a person and
 * goes into the error body unchanged, so it never names a path of the machine.
 */
final class RequestFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    RequestFailure(int status, String message) {
        super(message);
        this.status = status;
    }

    int status() {
        return status;
    }
}
