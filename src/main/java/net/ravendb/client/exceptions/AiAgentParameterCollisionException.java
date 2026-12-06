package net.ravendb.client.exceptions;

/**
 * Thrown when an agent parameter collides with a tool argument of the same name.
 */
public final class AiAgentParameterCollisionException extends AiException {

    public AiAgentParameterCollisionException(String message) {
        super(message);
    }
}
