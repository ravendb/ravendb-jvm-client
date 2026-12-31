package net.ravendb.client;

import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.IndexErrors;
import net.ravendb.client.documents.indexes.IndexingError;
import net.ravendb.client.documents.operations.indexes.GetIndexErrorsOperation;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

public class RavenTestHelper {

    public static Date utcToday() {
        Instant today = Instant.now()
                .truncatedTo(ChronoUnit.DAYS);

        return Date.from(today);
    }

    public static boolean isChangeVectorUpdate(String newChangeVector, String oldChangeVector) {
        Map<String, Long> newEtags = parseChangeVector(newChangeVector);
        Map<String, Long> oldEtags = parseChangeVector(oldChangeVector);

        boolean newer = false;
        for (Map.Entry<String, Long> entry : oldEtags.entrySet()) {
            Long etag = newEtags.get(entry.getKey());
            if (etag == null || etag < entry.getValue()) {
                return false;
            }
            if (etag > entry.getValue()) {
                newer = true;
            }
        }

        return newer || newEtags.size() > oldEtags.size();
    }

    private static Map<String, Long> parseChangeVector(String changeVector) {
        Map<String, Long> etags = new HashMap<>();
        for (String entry : changeVector.split(",")) {
            String trimmed = entry.trim();
            int colon = trimmed.indexOf(':');
            int dash = trimmed.indexOf('-', colon);
            etags.put(trimmed.substring(dash + 1), Long.parseLong(trimmed.substring(colon + 1, dash)));
        }
        return etags;
    }

    public static void assertNoIndexErrors(IDocumentStore store) {
        assertNoIndexErrors(store, null);
    }

    public static void assertNoIndexErrors(IDocumentStore store, String databaseName) {
        IndexErrors[] errors = store.maintenance().forDatabase(databaseName).send(new GetIndexErrorsOperation());

        StringBuilder sb = null;
        for (IndexErrors indexErrors : errors) {
            if (indexErrors == null || indexErrors.getErrors() == null || indexErrors.getErrors().length == 0) {
                continue;
            }

            if (sb == null) {
                sb = new StringBuilder();
            }

            sb.append("Index Errors for '")
                    .append(indexErrors.getName())
                    .append("' (")
                    .append(indexErrors.getErrors().length)
                    .append(")");
            sb.append(System.lineSeparator());

            for (IndexingError indexError : indexErrors.getErrors()) {
                sb.append("- " + indexError);
                sb.append(System.lineSeparator());
            }

            sb.append(System.lineSeparator());
        }

        if (sb == null) {
            return;
        }

        throw new IllegalStateException(sb.toString());
    }
}
