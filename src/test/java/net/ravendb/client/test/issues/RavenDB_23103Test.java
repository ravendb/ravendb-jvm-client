package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTask;
import net.ravendb.client.documents.indexes.AbstractMultiMapIndexCreationTask;
import net.ravendb.client.documents.operations.DeleteByQueryOperation;
import net.ravendb.client.documents.operations.Operation;
import net.ravendb.client.documents.operations.PatchByQueryOperation;
import net.ravendb.client.documents.queries.IndexPatchOptions;
import net.ravendb.client.documents.queries.IndexQuery;
import net.ravendb.client.documents.queries.QueryOperationOptions;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.QueryStatistics;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnableOnServer(thresholdVersion = "6.2")
public class RavenDB_23103Test extends RemoteTestBase {

    private static final int NUMBER_OF_COMPANIES = 1024;

    // C# ModifyDocumentStore equivalent: applied in customizeStore before the store is initialized
    private Duration waitForIndexesAfterSaveChangesTimeout;

    @Override
    protected void customizeStore(DocumentStore store) {
        super.customizeStore(store);
        if (waitForIndexesAfterSaveChangesTimeout != null) {
            store.getConventions().setWaitForIndexesAfterSaveChangesTimeout(waitForIndexesAfterSaveChangesTimeout);
        }
    }

    private IDocumentStore getStoreWithCompanies(boolean createIndex) throws Exception {
        return getStoreWithCompanies(createIndex, NUMBER_OF_COMPANIES, false);
    }

    private IDocumentStore getStoreWithCompanies(boolean createIndex, int numberOfCompanies, boolean addRavenDoc) throws Exception {
        IDocumentStore store = getDocumentStore("test_db", false, null,
                record -> record.getSettings().put("Indexing.MapBatchSize", "128"));

        if (createIndex) {
            new Companies_ByName().execute(store);
        }

        bulkInsertCompanies(store, numberOfCompanies, addRavenDoc);

        waitForIndexing(store);
        return store;
    }

    private static void bulkInsertCompanies(IDocumentStore store, int numberOfCompanies, boolean addRavenDoc) {
        try (BulkInsertOperation bulk = store.bulkInsert()) {
            for (int i = 0; i < numberOfCompanies; i++) {
                Company company = new Company();
                company.setName("Name1");
                bulk.store(company, "Companies/" + i);
            }

            if (addRavenDoc) {
                Company company = new Company();
                company.setName("Name3");
                bulk.store(company, "Raven/1");
            }
        }
    }

    private static void storeCompaniesInSession(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            for (int i = 0; i < NUMBER_OF_COMPANIES; i++) {
                Company company = new Company();
                company.setName("Name1");
                session.store(company, "Companies/" + i);
            }
            session.saveChanges();
        }
    }

    private static IndexPatchOptions indexPatchOptions(Duration timeout, boolean throwOnTimeout) {
        IndexPatchOptions options = new IndexPatchOptions();
        if (timeout != null) {
            options.setWaitForIndexesTimeout(timeout);
        }
        options.setThrowOnTimeoutInWaitForIndexes(throwOnTimeout);
        return options;
    }

    private static int countCompaniesByIndex(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            return session.query(Company.class, Companies_ByName.class).count();
        }
    }

    private static int countCompaniesByName(IDocumentStore store, String name) {
        try (IDocumentSession session = store.openSession()) {
            return session.query(Company.class, Companies_ByName.class)
                    .whereEquals("name", name)
                    .count();
        }
    }

    private static QueryOperationOptions withIndexPatchOptions(IndexPatchOptions indexPatchOptions) {
        QueryOperationOptions options = new QueryOperationOptions();
        options.setIndexPatchOptions(indexPatchOptions);
        return options;
    }

    @Test
    public void waitForIndexesAfterPatch_Simple_Static() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name2' }");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions(Duration.ofSeconds(30));
            indexPatchOptions.setThrowOnTimeoutInWaitForIndexes(true);

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));
            operation.waitForCompletion();

            // no waitForIndexing here - the patch operation waited for the index
            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_StaticIndex_WithTimeout_NoSpecificIndexes() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name2' }");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForIndexesTimeout(Duration.ofMillis(1));
            indexPatchOptions.setThrowOnTimeoutInWaitForIndexes(true);

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_StaticIndex_WithTimeout_WithSpecificIndexes() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name3' }");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForIndexesTimeout(Duration.ofMillis(1));
            indexPatchOptions.setWaitForSpecificIndexes(new String[]{"Companies/ByName"});
            indexPatchOptions.setThrowOnTimeoutInWaitForIndexes(true);

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_StaticIndex_WithoutTimeout_WithSpecificIndexes() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name2' }");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForSpecificIndexes(new String[]{"Companies/ByName"});
            indexPatchOptions.setThrowOnTimeoutInWaitForIndexes(true);

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_Simple_CollectionQuery() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c update { c.name = 'Name2' }");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForIndexesTimeout(Duration.ofSeconds(30));

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Static() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName'");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForIndexesTimeout(Duration.ofSeconds(30));

            QueryOperationOptions options = withIndexPatchOptions(indexPatchOptions);
            options.setAllowStale(false);

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq, options));
            operation.waitForCompletion();

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.query(Company.class, Companies_ByName.class).count()).isZero();
            }
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Static_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName'");

            IndexPatchOptions indexPatchOptions = new IndexPatchOptions();
            indexPatchOptions.setWaitForIndexesTimeout(Duration.ofMillis(1));
            indexPatchOptions.setThrowOnTimeoutInWaitForIndexes(true);

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq, withIndexPatchOptions(indexPatchOptions)));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    // C# uses TimeSpan.FromMicroseconds(1) for most "tiny timeout" cases. The Java client sends the timeout as a
    // millisecond-precision TimeSpan, so 1 microsecond would go over the wire as zero; 1 ms is the closest equivalent
    // (and matches the already-ported tests above).
    private static final Duration TINY_TIMEOUT = Duration.ofMillis(1);

    /****************STATIC************************/

    @Test
    public void waitForIndexesAfterPatch_StaticIndex_WithoutTimeout_NoSpecificIndexes() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    @Disabled("Timing-dependent in Java: Operation.waitForCompletion polls every 500ms (C# is notified via Changes API), so indexing catches up before the stale query - see RDBC-938 review")
    public void waitForIndexesAfterPatch_StaticIndex_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName' as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    /****************COLLECTIONS************************/

    @Test
    public void waitForIndexesAfterPatch_CollectionQuery_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, true))));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_CollectionQuery_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    @Disabled("Timing-dependent in Java: Operation.waitForCompletion polls every 500ms (C# is notified via Changes API), so indexing catches up before the stale query - see RDBC-938 review")
    public void waitForIndexesAfterPatch_CollectionQuery_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    /****************AllDocs************************/

    @Test
    public void waitForIndexesAfterPatch_Simple_AllDocsQuery() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            new Companies_ByName().execute(store);

            storeCompaniesInSession(store);

            waitForIndexing(store);

            IndexQuery iq = new IndexQuery("from @all_docs as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(Duration.ofSeconds(30), true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_AllDocsQuery_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from @all_docs as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, true))));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_AllDocsQuery_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from @all_docs as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    @Disabled("Timing-dependent in Java: Operation.waitForCompletion polls every 500ms (C# is notified via Changes API), so indexing catches up before the stale query - see RDBC-938 review")
    public void waitForIndexesAfterPatch_AllDocsQuery_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from @all_docs as c update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    /****************DYNAMIC************************/

    @Test
    public void waitForIndexesAfterPatch_Simple_Dynamic() throws Exception {
        try (IDocumentStore store = getDocumentStore("test_db", false, null,
                record -> record.getSettings().put("Indexing.MapBatchSize", "128"))) {
            bulkInsertCompanies(store, NUMBER_OF_COMPANIES, false);

            try (IDocumentSession session = store.openSession()) {
                List<Company> results = session.query(Company.class)
                        .waitForNonStaleResults()
                        .whereEquals("name", "Name1")
                        .toList();
                assertThat(results).hasSize(NUMBER_OF_COMPANIES);
            }

            IndexQuery iq = new IndexQuery("from companies as c where c.name != null update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(Duration.ofSeconds(30), true))));
            operation.waitForCompletion();

            try (IDocumentSession session = store.openSession()) {
                int count = session.query(Company.class)
                        .whereEquals("name", "Name2")
                        .count();
                assertThat(count).isEqualTo(NUMBER_OF_COMPANIES);
            }
        }
    }

    @Test
    public void waitForIndexesAfterPatch_DynamicQuery_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c where c.name != null update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, true))));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void waitForIndexesAfterPatch_DynamicQuery_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from companies as c where c != null update { c.name = 'Name2' }");

            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    @Disabled("Timing-dependent in Java: Operation.waitForCompletion polls every 500ms (C# is notified via Changes API), so indexing catches up before the stale query - see RDBC-938 review")
    public void waitForIndexesAfterPatch_DynamicQuery_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getDocumentStore("test_db", false, null, record -> {
            record.getSettings().put("Indexing.Throttling.TimeIntervalInMs", "1000");
            record.getSettings().put("Indexing.MapBatchSize", "128");
        })) {
            try (IDocumentSession session = store.openSession()) {
                Reference<QueryStatistics> stats = new Reference<>();
                session.query(Company.class)
                        .statistics(stats)
                        .whereEquals("name", "___")
                        .toList();
            }

            bulkInsertCompanies(store, NUMBER_OF_COMPANIES, false);

            waitForIndexing(store);

            IndexQuery iq = new IndexQuery("from companies as c where c != null update { c.name = 'Name2' }");

            // C# uses TimeSpan.FromMilliseconds(1) here
            Operation operation = store.operations().sendAsync(new PatchByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(Duration.ofMillis(1), false))));
            operation.waitForCompletion();

            try (IDocumentSession session = store.openSession()) {
                Reference<QueryStatistics> stats = new Reference<>();
                int count = session.query(Company.class)
                        .statistics(stats)
                        .whereEquals("name", "Name2")
                        .count();

                assertThat(stats.value.getIndexName()).startsWith("Auto/");
                assertThat(stats.value.isStale()).isTrue();
                assertThat(count).isNotEqualTo(NUMBER_OF_COMPANIES);
            }
        }
    }

    /****************DELETE************************/

    @Test
    public void deleteByQuery_With_WaitForIndexes_AllDocs() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from @all_docs");

            QueryOperationOptions options = withIndexPatchOptions(indexPatchOptions(Duration.ofSeconds(30), false));
            options.setAllowStale(false);

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq, options));
            operation.waitForCompletion();

            assertThat(countCompaniesByIndex(store)).isZero();
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Static_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName'");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Static_WithTimeout_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true)) {
            IndexQuery iq = new IndexQuery("from index 'Companies/ByName'");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Collection() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES, true)) {
            IndexQuery iq = new IndexQuery("from Companies where startsWith(id(), 'Companies/')");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(Duration.ofSeconds(30), false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByIndex(store)).isEqualTo(1);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Collection_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES, true)) {
            IndexQuery iq = new IndexQuery("from Companies where startsWith(id(), 'Companies/')");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, true))));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Collection_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES, true)) {
            IndexQuery iq = new IndexQuery("from Companies where startsWith(id(), 'Companies/')");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Collection_WithTimeout_WithTimeoutShouldntThrow() throws Exception {
        waitForIndexesAfterSaveChangesTimeout = TINY_TIMEOUT;

        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES, true)) {
            IndexQuery iq = new IndexQuery("from Companies where startsWith(id(), 'Companies/')");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Dynamic() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES * 10, true)) {
            IndexQuery iq = new IndexQuery("from companies as c Where c.name == 'Name1'");

            QueryOperationOptions options = withIndexPatchOptions(indexPatchOptions(Duration.ofSeconds(30), false));
            options.setAllowStale(false);

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq, options));
            operation.waitForCompletion();

            assertThat(countCompaniesByIndex(store)).isEqualTo(1);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Dynamic_WithTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES * 10, true)) {
            IndexQuery iq = new IndexQuery("from companies as c Where c.name == 'Name1'");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, true))));

            assertThatThrownBy(operation::waitForCompletion).isInstanceOf(Exception.class);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Dynamic_WithoutTimeout() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES * 10, true)) {
            IndexQuery iq = new IndexQuery("from companies as c Where c.name == 'Name1'");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(null, true))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    @Test
    public void deleteByQuery_With_WaitForIndexes_Dynamic_WithTimeout_WithTimeoutShouldntThrow() throws Exception {
        try (IDocumentStore store = getStoreWithCompanies(true, NUMBER_OF_COMPANIES * 10, true)) {
            IndexQuery iq = new IndexQuery("from companies as c Where c.name == 'Name1'");

            Operation operation = store.operations().sendAsync(new DeleteByQueryOperation(iq,
                    withIndexPatchOptions(indexPatchOptions(TINY_TIMEOUT, false))));
            operation.waitForCompletion();

            assertThat(countCompaniesByName(store, "Name2")).isNotEqualTo(NUMBER_OF_COMPANIES);
        }
    }

    /****************MULTI-MAP************************/

    private static void storeCompaniesAndEmployeesInSession(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            for (int i = 0; i < NUMBER_OF_COMPANIES; i++) {
                Company company = new Company();
                company.setName("Name1");
                session.store(company, "Companies/" + i);

                Employee employee = new Employee();
                employee.setName("Name1");
                session.store(employee, "Employee/" + i);
            }

            session.saveChanges();
        }
    }

    private static QueryOperationOptions multiMapPatchOptions(IndexPatchOptions indexPatchOptions) {
        QueryOperationOptions options = withIndexPatchOptions(indexPatchOptions);
        options.setAllowStale(true);
        options.setRetrieveDetails(true);
        return options;
    }

    private static int countMultiMapByName(IDocumentStore store, String name) {
        try (IDocumentSession session = store.openSession()) {
            return session.query(CompaniesAndCustomers_ByName.Result.class, CompaniesAndCustomers_ByName.class)
                    .whereEquals("name", name)
                    .count();
        }
    }

    @Test
    public void patchTwice_ShouldWaitOnFirstButNotOnSecond_OnMultiMapIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            CompaniesAndCustomers_ByName index = new CompaniesAndCustomers_ByName();
            index.execute(store);

            storeCompaniesAndEmployeesInSession(store);

            waitForIndexing(store);

            IndexPatchOptions waitForIndexingAfterPatchOptions = indexPatchOptions(Duration.ofSeconds(30), true);

            // FIRST PATCH: Change Name1 -> Name2
            IndexQuery iq1 = new IndexQuery("from index '" + index.getIndexName() + "' as x update { x.name = 'Name2' ; x.firstName = 'Name2'}");

            Operation operation1 = store.operations().sendAsync(new PatchByQueryOperation(iq1,
                    multiMapPatchOptions(waitForIndexingAfterPatchOptions)));
            operation1.waitForCompletion();

            assertThat(countMultiMapByName(store, "Name2")).isEqualTo(2 * NUMBER_OF_COMPANIES);

            // SECOND PATCH: No actual change (Name2 -> Name2)
            IndexQuery iq2 = new IndexQuery("from index '" + index.getIndexName() + "' as x update { x.name = 'Name2'; x.firstName = 'Name2' }");

            waitForIndexingAfterPatchOptions.setWaitForIndexesTimeout(Duration.ZERO);

            Operation operation2 = store.operations().sendAsync(new PatchByQueryOperation(iq2,
                    multiMapPatchOptions(waitForIndexingAfterPatchOptions)));
            operation2.waitForCompletion();
            // everything is ok if no exception was thrown
        }
    }

    @Test
    public void patchTwiceShouldWaitOnFirstButNotOnSecondAndUpdateOnlyOneCollectionOnMultiMapIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            CompaniesAndCustomers_ByName index = new CompaniesAndCustomers_ByName();
            index.execute(store);

            storeCompaniesAndEmployeesInSession(store);

            waitForIndexing(store);

            IndexPatchOptions waitForIndexingAfterPatchOptions = indexPatchOptions(Duration.ofMinutes(3), true);

            // FIRST PATCH: Change Name1 -> Name2
            IndexQuery iq1 = new IndexQuery("from index '" + index.getIndexName() + "' as x where x.collection == 'Companies' update { x.name = 'Name2' }");

            Operation operation1 = store.operations().sendAsync(new PatchByQueryOperation(iq1,
                    multiMapPatchOptions(waitForIndexingAfterPatchOptions)));
            operation1.waitForCompletion();

            assertThat(countMultiMapByName(store, "Name2")).isEqualTo(NUMBER_OF_COMPANIES);

            // SECOND PATCH: No actual change (Name2 -> Name2)
            IndexQuery iq2 = new IndexQuery("from index '" + index.getIndexName() + "' as x where x.collection == 'Companies' update { x.name = 'Name2' }");

            waitForIndexingAfterPatchOptions.setWaitForIndexesTimeout(Duration.ZERO);

            Operation operation2 = store.operations().sendAsync(new PatchByQueryOperation(iq2,
                    multiMapPatchOptions(waitForIndexingAfterPatchOptions)));
            operation2.waitForCompletion();
            // everything is ok if no exception was thrown
        }
    }

    @Test
    public void indexPatchOptionsDefaults() {
        IndexPatchOptions options = new IndexPatchOptions();
        assertThat(options.getWaitForIndexesTimeout()).isEqualTo(Duration.ofSeconds(15));
        assertThat(options.isThrowOnTimeoutInWaitForIndexes()).isFalse();
        assertThat(options.getWaitForSpecificIndexes()).isNull();
    }

    public static class Companies_ByName extends AbstractIndexCreationTask {
        public Companies_ByName() {
            map = "from c in docs.Companies select new { c.name }";
        }
    }

    public static class CompaniesAndCustomers_ByName extends AbstractMultiMapIndexCreationTask {
        public static class Result {
            private String name;
            private String collection;

            public String getName() {
                return name;
            }

            public void setName(String name) {
                this.name = name;
            }

            public String getCollection() {
                return collection;
            }

            public void setCollection(String collection) {
                this.collection = collection;
            }
        }

        public CompaniesAndCustomers_ByName() {
            addMap("from c in docs.Companies select new { name = c.name, collection = \"Companies\" }");
            addMap("from c in docs.Employees select new { name = c.name, collection = \"Employees\" }");
        }
    }

    public static class Employee {
        private String id;
        private String name;
        private String lastName;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getLastName() {
            return lastName;
        }

        public void setLastName(String lastName) {
            this.lastName = lastName;
        }
    }

    public static class Company {
        private String id;
        private String name;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
