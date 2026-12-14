package net.ravendb.client.exceptions;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @Test
    public void unsuccessfulAiRequestExceptionReadsAStatusCodeSentByName() {
        ObjectNode json = errorJson("Raven.Client.Exceptions.UnsuccessfulAiRequestException", "Provider failed");
        json.put("StatusCode", "ServiceUnavailable");

        RavenException exception = ExceptionDispatcher.get(json, 500);

        assertThat(exception).isExactlyInstanceOf(UnsuccessfulAiRequestException.class);
        assertThat(((UnsuccessfulAiRequestException) exception).getStatusCode()).isEqualTo(503);
    }

    // Every name of the .NET HttpStatusCode enum (.NET 10), which the server writes for StatusCode. A failure here means
    // an Apache HttpStatus constant was renamed or removed: add the name to DOTNET_STATUS_NAMES_WITHOUT_APACHE_CONSTANT.
    @ParameterizedTest
    @CsvSource({
            "Continue, 100",
            "SwitchingProtocols, 101",
            "Processing, 102",
            "EarlyHints, 103",
            "OK, 200",
            "Created, 201",
            "Accepted, 202",
            "NonAuthoritativeInformation, 203",
            "NoContent, 204",
            "ResetContent, 205",
            "PartialContent, 206",
            "MultiStatus, 207",
            "AlreadyReported, 208",
            "IMUsed, 226",
            "MultipleChoices, 300",
            "Ambiguous, 300",
            "MovedPermanently, 301",
            "Moved, 301",
            "Found, 302",
            "Redirect, 302",
            "SeeOther, 303",
            "RedirectMethod, 303",
            "NotModified, 304",
            "UseProxy, 305",
            "Unused, 306",
            "TemporaryRedirect, 307",
            "RedirectKeepVerb, 307",
            "PermanentRedirect, 308",
            "BadRequest, 400",
            "Unauthorized, 401",
            "PaymentRequired, 402",
            "Forbidden, 403",
            "NotFound, 404",
            "MethodNotAllowed, 405",
            "NotAcceptable, 406",
            "ProxyAuthenticationRequired, 407",
            "RequestTimeout, 408",
            "Conflict, 409",
            "Gone, 410",
            "LengthRequired, 411",
            "PreconditionFailed, 412",
            "RequestEntityTooLarge, 413",
            "RequestUriTooLong, 414",
            "UnsupportedMediaType, 415",
            "RequestedRangeNotSatisfiable, 416",
            "ExpectationFailed, 417",
            "MisdirectedRequest, 421",
            "UnprocessableEntity, 422",
            "UnprocessableContent, 422",
            "Locked, 423",
            "FailedDependency, 424",
            "UpgradeRequired, 426",
            "PreconditionRequired, 428",
            "TooManyRequests, 429",
            "RequestHeaderFieldsTooLarge, 431",
            "UnavailableForLegalReasons, 451",
            "InternalServerError, 500",
            "NotImplemented, 501",
            "BadGateway, 502",
            "ServiceUnavailable, 503",
            "GatewayTimeout, 504",
            "HttpVersionNotSupported, 505",
            "VariantAlsoNegotiates, 506",
            "InsufficientStorage, 507",
            "LoopDetected, 508",
            "NotExtended, 510",
            "NetworkAuthenticationRequired, 511"
    })
    public void parsesEveryDotNetHttpStatusCodeName(String name, int expected) {
        assertThat(ExceptionDispatcher.parseHttpStatusCode(name)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = { "529", "418", "0" })
    public void parsesAStatusCodeWithoutADotNetName(String value) {
        assertThat(ExceptionDispatcher.parseHttpStatusCode(value)).isEqualTo(Integer.parseInt(value));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "99999999999", "-1", "NoSuchStatus", "badrequest", "Bad Request", "SC_BAD_REQUEST", "BAD_REQUEST" })
    public void doesNotParseAnythingElse(String value) {
        assertThat(ExceptionDispatcher.parseHttpStatusCode(value)).isNull();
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
