package net.ravendb.client.exceptions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.exceptions.database.BackupAlreadyRunningException;
import net.ravendb.client.exceptions.documents.DocumentConflictException;
import net.ravendb.client.exceptions.documents.compilation.IndexCompilationException;
import net.ravendb.client.extensions.JsonExtensions;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.util.TimeUtils;
import org.apache.commons.io.IOUtils;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ExceptionDispatcher {

    public static RavenException get(ExceptionSchema schema, int code) {
        return get(schema, code, null);
    }

    public static RavenException get(ExceptionSchema schema, int code, Exception inner) {
        String message = schema.getMessage();
        String typeAsString = schema.getType();

        if (code == HttpStatus.SC_CONFLICT) {
            if (typeAsString.contains("DocumentConflictException")) {
                return DocumentConflictException.fromMessage(message);
            }
            return new ConcurrencyException(message);
        }

        String error = schema.getError() + System.lineSeparator() + "The server at " + schema.getUrl() + " responded with status code: " + code;

        Class<?> type = getType(typeAsString);
        if (type == null) {
            return new RavenException(error, inner);
        }

        RavenException exception;
        try {
            exception = (RavenException) type.getConstructor(String.class).newInstance(error);
        } catch (Exception e) {
            return new RavenException(error, inner);
        }

        if (!RavenException.class.isAssignableFrom(type)) {
            return new RavenException(error, exception);
        }

        return exception;
    }

    public static RavenException get(ObjectNode json, int code) {
        ExceptionSchema schema = getExceptionSchema(code, json);

        RavenException exception = get(schema, code);

        fillException(exception, json);

        return exception;
    }

    private static ExceptionSchema getExceptionSchema(int code, ObjectNode json) {
        ExceptionSchema schema;
        try {
            schema = JsonExtensions.getDefaultMapper().convertValue(json, ExceptionSchema.class);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot deserialize the " + code + " response. JSON: " + json, e);
        }

        if (schema == null) {
            throw new BadResponseException("After deserialization the " + code + " response is null. JSON: " + json);
        }

        if (schema.getMessage() == null) {
            throw new BadResponseException("After deserialization the " + code + " response property 'Message' is null. JSON: " + json);
        }

        if (schema.getError() == null) {
            throw new BadResponseException("After deserialization the " + code + " response property 'Error' is null. JSON: " + json);
        }

        if (schema.getType() == null) {
            throw new BadResponseException("After deserialization the " + code + " response property 'Type' is null. JSON: " + json);
        }

        return schema;
    }

    public static void throwException(ClassicHttpResponse response) {
        if (response == null) {
            throw new IllegalArgumentException("Response cannot be null");
        }

        try {
            InputStream stream = RequestExecutor.readAsStream(response);
            String jsonText = IOUtils.toString(stream, StandardCharsets.UTF_8);
            ObjectNode json = (ObjectNode) JsonExtensions.getDefaultMapper().readTree(jsonText);
            ExceptionSchema schema = JsonExtensions.getDefaultMapper().convertValue(json, ExceptionSchema.class);

            if (response.getCode() == HttpStatus.SC_CONFLICT) {
                throwConflict(schema, json);
            }

            Class<?> type = getType(schema.getType());
            if (type == null) {
                throw RavenException.generic(schema.getError(), jsonText);
            }

            RavenException exception;

            try {
                exception = (RavenException) type.getConstructor(String.class).newInstance(schema.getError());
            } catch (Exception e) {
                throw RavenException.generic(schema.getError(), jsonText);
            }

            if (!RavenException.class.isAssignableFrom(type)) {
                throw new RavenException(schema.getError(), exception);
            }

            fillException(exception, json);

            throw exception;

        } catch (IOException e) {
            throw new RavenException(e.getMessage(), e);
        } finally {
            IOUtils.closeQuietly(response, null);
        }
    }

    private static final Map<String, Integer> DOTNET_STATUS_NAMES_WITHOUT_APACHE_CONSTANT;

    static {
        Map<String, Integer> names = new HashMap<>();
        names.put("Ambiguous", 300);
        names.put("Moved", 301);
        names.put("Found", 302);
        names.put("Redirect", 302);
        names.put("RedirectMethod", 303);
        names.put("Unused", 306);
        names.put("RedirectKeepVerb", 307);
        names.put("RequestEntityTooLarge", 413);
        DOTNET_STATUS_NAMES_WITHOUT_APACHE_CONSTANT = Collections.unmodifiableMap(names);
    }

    /**
     * Parses a C# HttpStatusCode as the server writes it, like Enum.TryParse: a number when the code has no .NET name
     * ("529"), otherwise the .NET name ("TooManyRequests"), resolved through the Apache HttpStatus constant of the same
     * name in upper snake case (SC_TOO_MANY_REQUESTS).
     *
     * @return the status code, or null when the value cannot be parsed
     */
    static Integer parseHttpStatusCode(String value) {
        if (value.matches("\\d+")) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        if (!value.matches("[A-Za-z]+")) {
            return null;
        }

        Integer statusCode = DOTNET_STATUS_NAMES_WITHOUT_APACHE_CONSTANT.get(value);
        if (statusCode != null) {
            return statusCode;
        }

        String constantName = "SC_" + value
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("([A-Z])([A-Z][a-z])", "$1_$2")
                .toUpperCase(Locale.ROOT);
        try {
            return HttpStatus.class.getField(constantName).getInt(null);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            return null;
        }
    }

    private static void fillException(Exception exception, ObjectNode json) {
        if (exception instanceof RateLimitException) {
            RateLimitException rateLimitException = (RateLimitException) exception;
            JsonNode retryAfterNode = json.get("RetryAfter");
            if (retryAfterNode != null && retryAfterNode.isTextual()) {
                try {
                    rateLimitException.setRetryAfter(TimeUtils.timeSpanToDuration(retryAfterNode.asText()));
                } catch (RuntimeException ignored) {
                }
            }
        } else if (exception instanceof UnsuccessfulAiRequestException){
            UnsuccessfulAiRequestException unsuccessfulAiRequestException = (UnsuccessfulAiRequestException) exception;
            JsonNode statusCodeNode = json.get("StatusCode");
            if (statusCodeNode != null && statusCodeNode.isTextual()) {
                Integer statusCode = parseHttpStatusCode(statusCodeNode.asText());
                if (statusCode != null) {
                    unsuccessfulAiRequestException.setStatusCode(statusCode);
                }
            }
        }

        if (exception instanceof RefusedToAnswerException){
            RefusedToAnswerException refusedToAnswerException = (RefusedToAnswerException) exception;
            JsonNode refusalNode = json.get("Refusal");
            if (refusalNode != null && !refusalNode.isNull()) {
                refusedToAnswerException.refusal = refusalNode.asText();
            }

            JsonNode finishReasonNode = json.get("FinishReason");
            if (finishReasonNode != null && !finishReasonNode.isNull()) {
                refusedToAnswerException.finishReason = finishReasonNode.asText();
            }
        }

        if (exception instanceof IndexCompilationException) {
            IndexCompilationException indexCompilationException = (IndexCompilationException) exception;
            JsonNode indexDefinitionProperty = json.get("IndexDefinitionProperty");
            if (indexDefinitionProperty != null && !indexDefinitionProperty.isNull()) {
                indexCompilationException.setIndexDefinitionProperty(indexDefinitionProperty.asText());
            }

            JsonNode problematicText = json.get("ProblematicText");
            if (problematicText != null && !problematicText.isNull()) {
                indexCompilationException.setProblematicText(problematicText.asText());
            }
        }

        if (exception instanceof RavenTimeoutException) {
            RavenTimeoutException timeoutException = (RavenTimeoutException) exception;
            JsonNode failImmediately = json.get("FailImmediately");
            if (failImmediately != null && !failImmediately.isNull()) {
                timeoutException.setFailImmediately(failImmediately.asBoolean());
            }
        }

        if (exception instanceof BackupAlreadyRunningException) {
            BackupAlreadyRunningException backupAlreadyRunningException = (BackupAlreadyRunningException) exception;
            JsonNode operationId = json.get("OperationId");
            if (operationId != null && !operationId.isNull()) {
                backupAlreadyRunningException.setOperationId(operationId.asLong());
            }

            JsonNode nodeTag = json.get("NodeTag");
            if (nodeTag != null && !nodeTag.isNull()) {
                backupAlreadyRunningException.setNodeTag(nodeTag.asText());
            }
        }
    }


    private static void throwConflict(ExceptionSchema schema, ObjectNode json) {
        if (schema.getType().contains("DocumentConflictException")) {
            throw DocumentConflictException.fromJson(json);
        }

        if (schema.getType().contains("ClusterTransactionConcurrencyException")) {
            ClusterTransactionConcurrencyException ctxConcurrencyException = new ClusterTransactionConcurrencyException(schema.getMessage());

            JsonNode idNode = json.get("Id");
            if (idNode != null && !idNode.isNull()) {
                ctxConcurrencyException.setId(idNode.asText());
            }

            JsonNode expectedChangeVectorNode = json.get("ExpectedChangeVector");
            if (expectedChangeVectorNode != null && !expectedChangeVectorNode.isNull()) {
                ctxConcurrencyException.setExpectedChangeVector(expectedChangeVectorNode.asText());
            }

            JsonNode actualChangeVectorNode = json.get("ActualChangeVector");
            if (actualChangeVectorNode != null && !actualChangeVectorNode.isNull()) {
                ctxConcurrencyException.setActualChangeVector(actualChangeVectorNode.asText());
            }

            JsonNode concurrencyViolationsNode = json.get("ConcurrencyViolations");
            if (concurrencyViolationsNode == null || !concurrencyViolationsNode.isArray()) {
                throw ctxConcurrencyException;
            }

            ArrayNode concurrencyViolationsJsonArray = (ArrayNode) concurrencyViolationsNode;

            ctxConcurrencyException.setConcurrencyViolations(new ClusterTransactionConcurrencyException.ConcurrencyViolation[concurrencyViolationsJsonArray.size()]);

            for (int i = 0; i < concurrencyViolationsJsonArray.size(); i++) {
                JsonNode violation = concurrencyViolationsJsonArray.get(i);
                if (violation == null || violation.isNull()) {
                    continue;
                }

                ClusterTransactionConcurrencyException.ConcurrencyViolation current = new ClusterTransactionConcurrencyException.ConcurrencyViolation();
                ctxConcurrencyException.getConcurrencyViolations()[i] = current;

                JsonNode jsonId = violation.get("Id");
                if (jsonId != null && !jsonId.isNull()) {
                    current.setId(jsonId.asText());
                }

                String typeText = violation.get("Type").asText();
                switch (typeText) {
                    case "Document" :
                        current.setType(ClusterTransactionConcurrencyException.ViolationOnType.DOCUMENT);
                        break;
                    case "CompareExchange":
                        current.setType(ClusterTransactionConcurrencyException.ViolationOnType.COMPARE_EXCHANGE);
                        break;
                    default:
                        throw new IllegalArgumentException("Invalid type: " + typeText);
                }

                JsonNode jsonExpected = violation.get("Expected");
                if (jsonExpected != null && !jsonExpected.isNull()) {
                    current.setExpected(jsonExpected.asLong());
                }

                JsonNode jsonActual = violation.get("Actual");
                if (jsonActual != null && !jsonActual.isNull()) {
                    current.setActual(jsonActual.asLong());
                }
            }

            throw ctxConcurrencyException;
        }

        ConcurrencyException concurrencyException = new ConcurrencyException(schema.getMessage(), new RavenException(schema.getError()));
        JsonNode idNode = json.get("Id");
        if (idNode != null) {
            concurrencyException.setId(idNode.asText());
        }

        JsonNode expectedChangeVectorNode = json.get("ExpectedChangeVector");
        if (expectedChangeVectorNode != null && !expectedChangeVectorNode.isNull()) {
            concurrencyException.setExpectedChangeVector(expectedChangeVectorNode.asText());
        }

        JsonNode actualChangeVectorNode = json.get("ActualChangeVector");
        if (actualChangeVectorNode != null && !actualChangeVectorNode.isNull()) {
            concurrencyException.setActualChangeVector(actualChangeVectorNode.asText());
        }

        throw concurrencyException;
    }


    private static Class<?> getType(String typeAsString) {
        if ("System.TimeoutException".equals(typeAsString)) {
            return TimeoutException.class;
        }
        String prefix = "Raven.Client.Exceptions.";
        if (typeAsString.startsWith(prefix)) {
            String exceptionName = typeAsString.substring(prefix.length());
            if (exceptionName.contains(".")) {
                String[] tokens = exceptionName.split("\\.");
                for (int i = 0; i < tokens.length - 1; i++) {
                    tokens[i] = tokens[i].toLowerCase();
                }
                exceptionName = String.join(".", tokens);
            }

            try {
                return Class.forName(RavenException.class.getPackage().getName() + "." + exceptionName);
            } catch (Exception e) {
                return null;
            }
        } else {
            return null;
        }
    }

    public static class ExceptionSchema {
        private String url;
        private String type;
        private String message;
        private String error;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public String getError() {
            return error;
        }

        public void setError(String error) {
            this.error = error;
        }
    }
}
