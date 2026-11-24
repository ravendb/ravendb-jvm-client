package net.ravendb.client.documents.commands.batches;

import com.fasterxml.jackson.databind.JsonNode;
import net.ravendb.client.documents.conventions.DocumentConventions;
import net.ravendb.client.extensions.JsonExtensions;
import net.ravendb.client.http.ServerNode;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.HttpEntity;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

public class SingleNodeBatchCommandTest {

    @Test
    public void sendsAttachmentsAsAMultipartBodyWithByteExactAttachmentParts() throws Exception {
        byte[] binaryPayload = new byte[256];
        for (int i = 0; i < binaryPayload.length; i++) {
            binaryPayload[i] = (byte) i;
        }
        byte[] streamPayload = "streamed attachment".getBytes(StandardCharsets.UTF_8);

        List<ICommandData> commands = Arrays.asList(
                new PutAttachmentCommandData("users/1", "binary", new ByteArrayInputStream(binaryPayload), "application/octet-stream", null),
                new PutAttachmentCommandData("users/1", "stream", new ByteArrayInputStream(streamPayload), "text/plain", null));

        SingleNodeBatchCommand command = new SingleNodeBatchCommand(new DocumentConventions(), commands);

        ServerNode node = new ServerNode();
        node.setUrl("http://localhost:8080");
        node.setDatabase("db");

        HttpUriRequestBase request = command.createRequest(node);
        HttpEntity entity = request.getEntity();

        Matcher boundaryMatcher = Pattern.compile("^multipart/form-data;(?:.*;)? boundary=([^;]+)$").matcher(entity.getContentType());
        assertThat(boundaryMatcher.matches()).as("boundary is declared in Content-Type: " + entity.getContentType()).isTrue();
        String boundary = boundaryMatcher.group(1);

        ByteArrayOutputStream bodyStream = new ByteArrayOutputStream();
        entity.writeTo(bodyStream);
        byte[] body = bodyStream.toByteArray();

        List<Part> parts = parseMultipart(body, boundary);

        // Java (like C#) names attachment parts attachment1..N; Node uses attachment_0..N-1. The server reads them in order.
        assertThat(parts).extracting(p -> p.name).containsExactly("main", "attachment1", "attachment2");

        JsonNode main = JsonExtensions.getDefaultMapper().readTree(parts.get(0).body);
        List<String> names = new ArrayList<>();
        main.get("Commands").forEach(c -> names.add(c.get("Name").asText()));
        assertThat(names).containsExactly("binary", "stream");

        byte[][] payloads = {binaryPayload, streamPayload};
        for (int i = 0; i < payloads.length; i++) {
            Part part = parts.get(i + 1);
            assertThat(part.headers).as("attachment part " + i)
                    .contains("Command-Type: AttachmentStream")
                    .contains("Content-Type: application/octet-stream");
            assertThat(part.body).as("attachment part " + i + " is byte-exact").isEqualTo(payloads[i]);
        }
    }

    private static class Part {
        String headers;
        String name;
        byte[] body;
    }

    private static final Pattern NAME = Pattern.compile("Content-Disposition: form-data; name=\"([^\"]+)\"");

    private static List<Part> parseMultipart(byte[] body, String boundary) {
        byte[] delimiter = ("--" + boundary).getBytes(StandardCharsets.US_ASCII);
        byte[] partDelimiter = ("\r\n--" + boundary).getBytes(StandardCharsets.US_ASCII);
        byte[] headerEnd = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);

        List<Part> parts = new ArrayList<>();
        int position = indexOf(body, delimiter, 0);
        assertThat(position).isEqualTo(0);
        position += delimiter.length;

        while (!(body[position] == '-' && body[position + 1] == '-')) {
            int headersStart = position + 2; // skip CRLF after the boundary line
            int headersEnd = indexOf(body, headerEnd, headersStart);
            int bodyStart = headersEnd + headerEnd.length;
            int bodyEnd = indexOf(body, partDelimiter, bodyStart);

            Part part = new Part();
            part.headers = new String(body, headersStart, headersEnd - headersStart, StandardCharsets.US_ASCII);
            Matcher matcher = NAME.matcher(part.headers);
            assertThat(matcher.find()).as(part.headers).isTrue();
            part.name = matcher.group(1);
            part.body = Arrays.copyOfRange(body, bodyStart, bodyEnd);
            parts.add(part);

            position = bodyEnd + partDelimiter.length;
        }

        return parts;
    }

    private static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = from; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        throw new AssertionError("pattern not found");
    }
}
