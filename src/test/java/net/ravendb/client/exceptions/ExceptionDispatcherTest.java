package net.ravendb.client.exceptions;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

public class ExceptionDispatcherTest {

    @Test
    public void queryToolFailedExceptionIsDispatchedAsAiException() {
        ExceptionDispatcher.ExceptionSchema schema = new ExceptionDispatcher.ExceptionSchema();
        schema.setUrl("http://127.0.0.1:8080/databases/db1/ai/agent");
        schema.setType("Raven.Client.Exceptions.QueryToolFailedException");
        schema.setMessage("The field 'Name1' is not indexed in 'Customers/ByName'");
        schema.setError("Raven.Client.Exceptions.QueryToolFailedException: The field 'Name1' is not indexed in 'Customers/ByName'");

        RavenException exception = ExceptionDispatcher.get(schema, 500);

        assertThat(exception)
                .isExactlyInstanceOf(QueryToolFailedException.class)
                .isInstanceOf(AiException.class);
        assertThat(exception.getMessage()).contains("The field 'Name1' is not indexed in 'Customers/ByName'");
    }

    @Test
    public void rateLimitExceptionIsDispatchedWithAZeroRetryAfter() {
        ExceptionDispatcher.ExceptionSchema schema = new ExceptionDispatcher.ExceptionSchema();
        schema.setUrl("http://127.0.0.1:8080/databases/db1/ai/agent");
        schema.setType("Raven.Client.Exceptions.RateLimitException");
        schema.setMessage("Rate limit reached");
        schema.setError("Raven.Client.Exceptions.RateLimitException: Rate limit reached");

        RavenException exception = ExceptionDispatcher.get(schema, 429);

        assertThat(exception)
                .isExactlyInstanceOf(RateLimitException.class)
                .isInstanceOf(TooManyRequestsException.class);
        // without RetryAfter in the error, the value is the C# TimeSpan default
        assertThat(((RateLimitException) exception).getRetryAfter()).isEqualTo(java.time.Duration.ZERO);
    }

    @Test
    public void rateLimitExceptionReadsRetryAfter_AndKeeps429() {
        ObjectNode json = errorJson("Raven.Client.Exceptions.RateLimitException", "Rate limit reached");
        json.put("RetryAfter", "00:00:30");
        json.put("StatusCode", "TooManyRequests");

        RavenException exception = ExceptionDispatcher.get(json, 429);

        assertThat(exception).isExactlyInstanceOf(RateLimitException.class);
        RateLimitException rateLimitException = (RateLimitException) exception;
        assertThat(rateLimitException.getRetryAfter()).isEqualTo(Duration.ofSeconds(30));
        assertThat(rateLimitException.getStatusCode()).isEqualTo(429);
    }

    @Test
    public void rateLimitExceptionKeepsTheDefaultForAnUnparsableRetryAfter() {
        ObjectNode json = errorJson("Raven.Client.Exceptions.RateLimitException", "Rate limit reached");
        json.put("RetryAfter", "soon");

        RateLimitException exception = (RateLimitException) ExceptionDispatcher.get(json, 429);

        assertThat(exception.getRetryAfter()).isEqualTo(Duration.ZERO);
    }

    @Test
    public void tooManyRequestsExceptionKeeps429WhenTheStatusCodeIsSentByName() {
        ObjectNode json = errorJson("Raven.Client.Exceptions.TooManyRequestsException", "Too many requests");
        json.put("StatusCode", "TooManyRequests");

        RavenException exception = ExceptionDispatcher.get(json, 429);

        assertThat(exception).isExactlyInstanceOf(TooManyRequestsException.class);
        assertThat(((TooManyRequestsException) exception).getStatusCode()).isEqualTo(429);
    }

    @Test
    public void unsuccessfulAiRequestExceptionReadsANumericStatusCode() {
        ObjectNode json = errorJson("Raven.Client.Exceptions.UnsuccessfulAiRequestException", "Provider failed");
        json.put("StatusCode", "418");

        RavenException exception = ExceptionDispatcher.get(json, 500);

        assertThat(exception).isExactlyInstanceOf(UnsuccessfulAiRequestException.class);
        assertThat(((UnsuccessfulAiRequestException) exception).getStatusCode()).isEqualTo(418);
    }

    private static ObjectNode errorJson(String type, String message) {
        ObjectNode json = JsonExtensions.getDefaultMapper().createObjectNode();
        json.put("Url", "http://127.0.0.1:8080/databases/db1/ai/agent");
        json.put("Type", type);
        json.put("Message", message);
        json.put("Error", type + ": " + message);
        return json;
    }
}
