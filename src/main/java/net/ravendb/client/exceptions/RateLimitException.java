package net.ravendb.client.exceptions;

import java.time.Duration;

/**
 * Thrown when the AI provider rate-limits the request.
 */
public final class RateLimitException extends TooManyRequestsException {

    private Duration retryAfter = Duration.ZERO;

    public RateLimitException(String message) {
        super(message);
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }

    public void setRetryAfter(Duration retryAfter) {
        this.retryAfter = retryAfter;
    }
}
