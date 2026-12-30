package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTask;
import net.ravendb.client.documents.indexes.SearchEngineType;
import net.ravendb.client.documents.queries.QueryResult;
import net.ravendb.client.documents.queries.timings.QueryInspectionNode;
import net.ravendb.client.documents.queries.timings.QueryTimings;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.entities.Company;
import net.ravendb.client.primitives.SharpEnum;
import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_9587Test extends RemoteTestBase {

    @ParameterizedTest
    @EnumSource(value = SearchEngineType.class, names = { "LUCENE", "CORAX" })
    public void timingsShouldWork(SearchEngineType searchEngineType) throws Exception {
        String engine = SharpEnum.value(searchEngineType);

        try (IDocumentStore store = getDocumentStore("test_db", false, null, record -> {
            record.getSettings().put("Indexing.Auto.SearchEngineType", engine);
            record.getSettings().put("Indexing.Static.SearchEngineType", engine);
        })) {
            try (IDocumentSession session = store.openSession()) {
                Company c1 = new Company();
                c1.setName("CF");

                Company c2 = new Company();
                c2.setName("HR");

                session.store(c1);
                session.store(c2);
                session.saveChanges();
            }

            assertTimings(store, searchEngineType);
            assertTimings(store, searchEngineType); // there was a bug when building IndexQueryServerSide and QueryMetadataCache is used
        }
    }

    private static void assertTimings(IDocumentStore store, SearchEngineType searchEngineType) {
        try (IDocumentSession session = store.openSession()) {
            Reference<QueryTimings> timingsReference = new Reference<>();

            List<Company> companies = session
                    .query(Company.class)
                    .timings(timingsReference)
                    .noCaching()
                    .whereNotEquals("name", "HR")
                    .toList();

            assertThat(timingsReference.value.getDurationInMs())
                    .isGreaterThanOrEqualTo(0);
            assertThat(timingsReference.value.getTimings())
                    .isNotNull();

            Set<String> keys = new HashSet<>();
            collectTimingKeys(timingsReference.value.getTimings(), keys);

            assertThat(keys)
                    .contains("Query")
                    .contains(searchEngineType == SearchEngineType.CORAX ? "Corax" : "Lucene")
                    .contains("Optimizer", "Retriever", "Storage", "Staleness");
        }
    }

    private static void collectTimingKeys(Map<String, QueryTimings> timings, Set<String> keys) {
        if (timings == null) {
            return;
        }

        for (Map.Entry<String, QueryTimings> entry : timings.entrySet()) {
            keys.add(entry.getKey());
            collectTimingKeys(entry.getValue().getTimings(), keys);
        }
    }

    @Test
    public void cloneOfQueryPlanShouldKeepParametersOrder() {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String name : new String[]{"IsBoosting", "Count", "FieldName", "Term", "Zeta", "Alpha"}) {
            parameters.put(name, "value");
        }

        QueryInspectionNode node = new QueryInspectionNode();
        node.setParameters(parameters);

        assertThat(node.clone().getParameters().keySet())
                .containsExactly("IsBoosting", "Count", "FieldName", "Term", "Zeta", "Alpha");
    }

    @Test
    public void queryPlan() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Company company = new Company();
                company.setName("test");
                session.store(company);
                session.saveChanges();
            }

            store.executeIndex(new CompanyIndex());

            waitForIndexing(store);

            try (IDocumentSession session = store.openSession()) {
                Reference<QueryTimings> timingsReference = new Reference<>();

                List<Company> companies = session
                        .query(Company.class, CompanyIndex.class)
                        .timings(timingsReference)
                        .whereNotEquals("name", "HR")
                        .toList();

                assertThat(timingsReference.value.getDurationInMs())
                        .isGreaterThanOrEqualTo(0);
                assertThat(timingsReference.value.getQueryPlan())
                        .isNotNull();

                QueryInspectionNode queryPlan = timingsReference.value.getQueryPlanNode();
                assertThat(queryPlan)
                        .isNotNull();
                assertThat(queryPlan.getOperation())
                        .isNotNull()
                        .isEqualTo(timingsReference.value.getQueryPlan().get("Operation").asText());

                // snapshot must not share the query plan with the original result
                QueryResult queryResult = new QueryResult();
                queryResult.setTimings(timingsReference.value);
                QueryTimings snapshotTimings = queryResult.createSnapshot().getTimings();

                String operation = queryPlan.getOperation();
                timingsReference.value.getQueryPlan().put("Operation", "changed");
                queryPlan.setOperation("changed");

                assertThat(snapshotTimings.getQueryPlan().get("Operation").asText())
                        .isEqualTo(operation);
                assertThat(snapshotTimings.getQueryPlanNode().getOperation())
                        .isEqualTo(operation);
            }
        }
    }

    public static class CompanyIndex extends AbstractIndexCreationTask {
        public CompanyIndex() {
            map = "from company in docs.Companies select new { company.name }";
            searchEngineType = SearchEngineType.CORAX;
        }
    }
}
