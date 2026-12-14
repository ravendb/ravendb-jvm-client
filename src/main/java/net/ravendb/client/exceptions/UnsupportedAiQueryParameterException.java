package net.ravendb.client.exceptions;

/**
 * Thrown when a value the model supplied for a query-bound parameter is refused (e.g. an object value).
 */
public final class UnsupportedAiQueryParameterException extends AiException {

    public UnsupportedAiQueryParameterException(String message) {
        super(message);
    }
}
