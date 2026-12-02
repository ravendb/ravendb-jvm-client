package net.ravendb.client.test.issues;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.exceptions.ConcurrencyException;
import net.ravendb.client.exceptions.ExceptionDispatcher;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.exceptions.database.BackupAlreadyRunningException;
import net.ravendb.client.extensions.JsonExtensions;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Client side of RavenDB-22819 (BackupAlreadyRunningException) and RavenDB-22345 (server error as
// ConcurrencyException cause): the dispatcher is fed the same error payload the server returns.
// The C# tests reproduce the server state (concurrent backups, Rachis term changes) through server internals.
public class RavenDB_22819Test {

    @Test
    public void dispatcherShouldThrowBackupAlreadyRunningExceptionWithOperationIdAndNodeTag() {
        ObjectNode json = JsonExtensions.getDefaultMapper().createObjectNode();
        json.put("Url", "http://127.0.0.1:8080/databases/db1/admin/backup/database");
        json.put("Type", "Raven.Client.Exceptions.Database.BackupAlreadyRunningException");
        json.put("Message", "Backup is already running");
        json.put("Error", "Raven.Client.Exceptions.Database.BackupAlreadyRunningException: Backup is already running");
        json.put("OperationId", 123L);
        json.put("NodeTag", "A");

        assertThatThrownBy(() -> ExceptionDispatcher.throwException(response(HttpStatus.SC_INTERNAL_SERVER_ERROR, json)))
                .isExactlyInstanceOf(BackupAlreadyRunningException.class)
                .satisfies(e -> {
                    BackupAlreadyRunningException exception = (BackupAlreadyRunningException) e;
                    assertThat(exception.getOperationId()).isEqualTo(123L);
                    assertThat(exception.getNodeTag()).isEqualTo("A");
                });
    }

    @Test
    public void concurrencyExceptionShouldContainServerErrorAsCause() {
        String serverError = "Raven.Client.Exceptions.ConcurrencyException: Document users/1 has change vector A:2, but Put was called with A:1\n   at Raven.Server.Documents.DocumentsStorage.Put";

        ObjectNode json = JsonExtensions.getDefaultMapper().createObjectNode();
        json.put("Url", "http://127.0.0.1:8080/databases/db1/bulk_docs");
        json.put("Type", "Raven.Client.Exceptions.ConcurrencyException");
        json.put("Message", "Document users/1 has change vector A:2, but Put was called with A:1");
        json.put("Error", serverError);
        json.put("Id", "users/1");

        assertThatThrownBy(() -> ExceptionDispatcher.throwException(response(HttpStatus.SC_CONFLICT, json)))
                .isExactlyInstanceOf(ConcurrencyException.class)
                .hasMessage("Document users/1 has change vector A:2, but Put was called with A:1")
                .satisfies(e -> {
                    assertThat(((ConcurrencyException) e).getId()).isEqualTo("users/1");
                    assertThat(e.getCause())
                            .isExactlyInstanceOf(RavenException.class)
                            .hasMessage(serverError);
                });
    }

    private static BasicClassicHttpResponse response(int code, ObjectNode json) {
        BasicClassicHttpResponse response = new BasicClassicHttpResponse(code);
        response.setEntity(new StringEntity(json.toString(), ContentType.APPLICATION_JSON));
        return response;
    }
}
