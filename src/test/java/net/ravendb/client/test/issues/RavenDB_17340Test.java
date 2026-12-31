package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class RavenDB_17340Test extends RemoteTestBase {

    // C# also runs 600 MB, only on x64 as a stress test
    @ParameterizedTest
    @ValueSource(ints = { 6, 100 })
    public void sendingDocumentWithLargeFieldInBulkInsert(int sizeInMb) throws Exception {
        BigFieldObject bigObj = new BigFieldObject();
        bigObj.setTextField(StringUtils.repeat('*', sizeInMb * 1024 * 1024));

        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(new BigFieldObject());
                bulkInsert.store(new BigFieldObject());
                bulkInsert.store(new BigFieldObject());
                bulkInsert.store(bigObj);
            }
        }
    }

    public static class BigFieldObject {
        private String textField;

        public String getTextField() {
            return textField;
        }

        public void setTextField(String textField) {
            this.textField = textField;
        }
    }
}
