package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.AI.AiConnectionString;
import net.ravendb.client.documents.operations.AI.AiModelType;
import net.ravendb.client.documents.operations.AI.OpenAiSettings;
import net.ravendb.client.documents.operations.connectionStrings.GetConnectionStringsOperation;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.exceptions.BadRequestException;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.serverwide.ConnectionStringType;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.operations.CreateDatabaseOperation;
import net.ravendb.client.serverwide.operations.DeleteDatabasesOperation;
import net.ravendb.client.serverwide.operations.connectionStrings.GetServerWideConnectionStringsOperation;
import net.ravendb.client.serverwide.operations.connectionStrings.PutServerWideConnectionStringOperation;
import net.ravendb.client.serverwide.operations.connectionStrings.RemoveServerWideConnectionStringOperation;
import net.ravendb.client.serverwide.operations.connectionStrings.ServerWideConnectionString;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnableOnServer(thresholdVersion = "7.2")
@DisabledOnPullRequest
public class RavenDB_24310Test extends RemoteTestBase {

    // The Java client has no AiTaskIdentifierHelper.generateIdentifier (Node/C#), so the identifiers the
    // server generates from a connection string name are spelled out below.
    private static final String MY_SERVER_WIDE_AI_CS_IDENTIFIER = "my-server-wide-ai-cs";
    private static final String DB_LEVEL_AI_CS_IDENTIFIER = "dblevelaics";

    private final List<String> serverWideNames = new ArrayList<>();
    private final List<String> databasesToDelete = new ArrayList<>();

    // server-wide connection strings propagate to databases under this prefix
    private static String prefixed(String name) {
        return "Server Wide Connection String, " + name;
    }

    private static AiConnectionString newAiConnectionString(String name, String identifier) {
        return newAiConnectionString(name, identifier, "fake-key");
    }

    private static AiConnectionString newAiConnectionString(String name, String identifier, String apiKey) {
        AiConnectionString connectionString = new AiConnectionString();
        connectionString.setName(name);
        connectionString.setIdentifier(identifier);
        connectionString.setModelType(AiModelType.Chat);
        connectionString.setOpenAiSettings(new OpenAiSettings(apiKey, "https://api.openai.example", "test"));
        return connectionString;
    }

    private void putServerWide(IDocumentStore store, String name, String identifier) {
        putServerWide(store, name, identifier, "fake-key");
    }

    private void putServerWide(IDocumentStore store, String name, String identifier, String apiKey) {
        ServerWideConnectionString serverWide = new ServerWideConnectionString();
        serverWide.setConnectionString(newAiConnectionString(name, identifier, apiKey));
        store.maintenance().server().send(new PutServerWideConnectionStringOperation(serverWide));

        if (!serverWideNames.contains(name)) {
            serverWideNames.add(name);
        }
    }

    private static List<ServerWideConnectionString> getServerWide(IDocumentStore store, String name) {
        List<ServerWideConnectionString> results = store.maintenance().server()
                .send(new GetServerWideConnectionStringsOperation(name, ConnectionStringType.AI))
                .getResults();
        return results != null ? results : Collections.emptyList();
    }

    private static Map<String, AiConnectionString> getAiConnectionStrings(IDocumentStore store, String database) {
        Map<String, AiConnectionString> result = store.maintenance().forDatabase(database)
                .send(new GetConnectionStringsOperation())
                .getAiConnectionStrings();
        return result != null ? result : Collections.emptyMap();
    }

    private void createDatabase(IDocumentStore store, DatabaseRecord record) {
        store.maintenance().server().send(new CreateDatabaseOperation(record));
        databasesToDelete.add(record.getDatabaseName());
    }

    private void cleanup(IDocumentStore store) {
        for (String name : serverWideNames) {
            store.maintenance().server().send(
                    new RemoveServerWideConnectionStringOperation<>(newAiConnectionString(name, null)));
        }
        serverWideNames.clear();

        for (String db : databasesToDelete) {
            store.maintenance().server().send(new DeleteDatabasesOperation(db, true));
        }
        databasesToDelete.clear();
    }

    @Test
    public void serverWideAiConnectionString_GeneratesIdentifierWhenMissing() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String csName = "My Server Wide AI CS";
                putServerWide(store, csName, null);

                List<ServerWideConnectionString> results = getServerWide(store, csName);
                assertThat(results)
                        .hasSize(1);
                assertThat(((AiConnectionString) results.get(0).getConnectionString()).getIdentifier())
                        .isEqualTo(MY_SERVER_WIDE_AI_CS_IDENTIFIER);

                assertThat(getAiConnectionStrings(store, store.getDatabase()).get(prefixed(csName)).getIdentifier())
                        .isEqualTo(MY_SERVER_WIDE_AI_CS_IDENTIFIER);

                String newDbName = store.getDatabase() + "_new";
                createDatabase(store, new DatabaseRecord(newDbName));
                assertThat(getAiConnectionStrings(store, newDbName).get(prefixed(csName)).getIdentifier())
                        .isEqualTo(MY_SERVER_WIDE_AI_CS_IDENTIFIER);
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void aiConnectionString_RejectsMissingIdentifierWhenNameHasNoAsciiLettersOrDigits() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String csName = "日本語";
                String expectedError = "Can't generate an identifier from name '" + csName + "' because it contains no ASCII letters or digits";

                assertThatThrownBy(() -> putServerWide(store, csName, null))
                        .hasMessageContaining(expectedError);

                assertThat(getServerWide(store, csName))
                        .hasSize(0);

                assertThatThrownBy(() -> store.maintenance().send(new PutConnectionStringOperation<>(newAiConnectionString(csName, null))))
                        .hasMessageContaining(expectedError);

                putServerWide(store, csName, "nihongo");
                store.maintenance().send(new PutConnectionStringOperation<>(newAiConnectionString("Database " + csName, null)));
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_RejectsInvalidIdentifier() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                assertThatThrownBy(() -> putServerWide(store, "MyAiCS", "Invalid_Identifier"))
                        .isInstanceOf(BadRequestException.class)
                        .hasMessageContaining("Invalid connection string identifier")
                        .hasMessageContaining("uppercase");

                assertThat(getServerWide(store, "MyAiCS"))
                        .hasSize(0);
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_RejectsIdentifierUsedByDatabaseConnectionString() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String identifier = "shared-identifier";
                store.maintenance().send(new PutConnectionStringOperation<>(newAiConnectionString("DbLevelAiCS", identifier)));

                assertThatThrownBy(() -> putServerWide(store, "MyAiCS", identifier))
                        .hasMessageContaining("The identifier '" + identifier + "' is already used by connection string 'DbLevelAiCS' in database '" + store.getDatabase() + "'");

                assertThat(getAiConnectionStrings(store, store.getDatabase()).get(prefixed("MyAiCS")))
                        .isNull();

                assertThat(getServerWide(store, "MyAiCS"))
                        .hasSize(0);

                ServerWideConnectionString serverWide = new ServerWideConnectionString();
                serverWide.setConnectionString(newAiConnectionString("MyAiCS", identifier));
                serverWide.setExcludedDatabases(new String[]{ store.getDatabase() });
                store.maintenance().server().send(new PutServerWideConnectionStringOperation(serverWide));
                serverWideNames.add("MyAiCS");

                serverWide.setExcludedDatabases(null);
                assertThatThrownBy(() -> store.maintenance().server().send(new PutServerWideConnectionStringOperation(serverWide)))
                        .hasMessageContaining("The identifier '" + identifier + "' is already used");
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_CanBeUpdatedWithSameIdentifier() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String identifier = "my-identifier";
                putServerWide(store, "MyAiCS", identifier);
                putServerWide(store, "MyAiCS", identifier, "rotated-key");

                AiConnectionString cs = getAiConnectionStrings(store, store.getDatabase()).get(prefixed("MyAiCS"));
                assertThat(cs.getIdentifier())
                        .isEqualTo(identifier);
                assertThat(cs.getOpenAiSettings().getApiKey())
                        .isEqualTo("rotated-key");
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_RejectsNewDatabaseWithConflictingIdentifier() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String identifier = "shared-identifier";
                putServerWide(store, "MyAiCS", identifier);

                String newDbName = store.getDatabase() + "_new";
                DatabaseRecord newRecord = new DatabaseRecord(newDbName);
                Map<String, AiConnectionString> aiConnectionStrings = new HashMap<>();
                aiConnectionStrings.put("DbLevelAiCS", newAiConnectionString("DbLevelAiCS", identifier));
                newRecord.setAiConnectionStrings(aiConnectionStrings);

                assertThatThrownBy(() -> createDatabase(store, newRecord))
                        .hasMessageContaining("Can't create database '" + newDbName + "'. Its AI connection string 'DbLevelAiCS' uses identifier '" + identifier + "', which is also used by server-wide connection string 'MyAiCS'")
                        .hasMessageContaining("Exclude the database from 'MyAiCS' or change one of the identifiers");
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_RejectsNewDatabaseWhoseConnectionStringWithoutIdentifierWouldGetConflictingIdentifier() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String dbLevelName = "DbLevelAiCS";
                String identifier = DB_LEVEL_AI_CS_IDENTIFIER;
                putServerWide(store, "MyAiCS", identifier);

                String newDbName = store.getDatabase() + "_new";
                DatabaseRecord newRecord = new DatabaseRecord(newDbName);
                Map<String, AiConnectionString> aiConnectionStrings = new HashMap<>();
                aiConnectionStrings.put(dbLevelName, newAiConnectionString(dbLevelName, null));
                newRecord.setAiConnectionStrings(aiConnectionStrings);

                assertThatThrownBy(() -> createDatabase(store, newRecord))
                        .hasMessageContaining("Can't create database '" + newDbName + "'. Its AI connection string '" + dbLevelName + "' uses identifier '" + identifier + "', which is also used by server-wide connection string 'MyAiCS'");
            } finally {
                cleanup(store);
            }
        }
    }

    @Test
    public void serverWideAiConnectionString_UpdateWithoutIdentifierKeepsStoredIdentifier() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String csName = "My Server Wide AI CS";
                String generatedIdentifier = MY_SERVER_WIDE_AI_CS_IDENTIFIER;

                putServerWide(store, csName, null);

                assertThat(getAiConnectionStrings(store, store.getDatabase()).get(prefixed(csName)).getIdentifier())
                        .isEqualTo(generatedIdentifier);

                putServerWide(store, csName, null, "rotated-key");

                AiConnectionString cs = getAiConnectionStrings(store, store.getDatabase()).get(prefixed(csName));
                assertThat(cs.getIdentifier())
                        .isEqualTo(generatedIdentifier);
                assertThat(cs.getOpenAiSettings().getApiKey())
                        .isEqualTo("rotated-key");

                List<ServerWideConnectionString> results = getServerWide(store, csName);
                assertThat(((AiConnectionString) results.get(0).getConnectionString()).getIdentifier())
                        .isEqualTo(generatedIdentifier);

                putServerWide(store, csName, "explicit-identifier");

                assertThat(getAiConnectionStrings(store, store.getDatabase()).get(prefixed(csName)).getIdentifier())
                        .isEqualTo("explicit-identifier");
            } finally {
                cleanup(store);
            }
        }
    }

    // RavenDB-27783 - server reports the conflict against a database copy instead of the other
    // server-wide connection string when any database exists (skipped upstream in Node as well)
    @Test
    @Disabled("Node port: skipped upstream, server bug RavenDB-27783")
    public void serverWideAiConnectionString_RejectsIdentifierUsedByAnotherServerWideConnectionString() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                String identifier = "shared-identifier";
                putServerWide(store, "FirstAiCS", identifier);

                assertThatThrownBy(() -> putServerWide(store, "SecondAiCS", identifier))
                        .hasMessageContaining("The identifier '" + identifier + "' is already used by server-wide connection string 'FirstAiCS'");

                assertThat(getServerWide(store, "SecondAiCS"))
                        .hasSize(0);

                putServerWide(store, "SecondAiCS", "other-identifier");

                String newDbName = store.getDatabase() + "_new";
                createDatabase(store, new DatabaseRecord(newDbName));
                Map<String, AiConnectionString> connectionStrings = getAiConnectionStrings(store, newDbName);
                assertThat(connectionStrings.get(prefixed("FirstAiCS")))
                        .isNotNull();
                assertThat(connectionStrings.get(prefixed("SecondAiCS")))
                        .isNotNull();
            } finally {
                cleanup(store);
            }
        }
    }
}
