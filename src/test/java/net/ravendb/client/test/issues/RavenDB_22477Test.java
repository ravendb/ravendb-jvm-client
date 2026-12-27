package net.ravendb.client.test.issues;

import net.ravendb.client.Constants;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTaskBase;
import net.ravendb.client.documents.indexes.AbstractMultiMapIndexCreationTask;
import net.ravendb.client.documents.indexes.IndexDefinition;
import net.ravendb.client.documents.indexes.SearchEngineType;
import net.ravendb.client.documents.indexes.counters.AbstractCountersIndexCreationTask;
import net.ravendb.client.documents.indexes.counters.AbstractJavaScriptCountersIndexCreationTask;
import net.ravendb.client.documents.indexes.counters.AbstractMultiMapCountersIndexCreationTask;
import net.ravendb.client.documents.indexes.timeSeries.AbstractJavaScriptTimeSeriesIndexCreationTask;
import net.ravendb.client.documents.indexes.timeSeries.AbstractMultiMapTimeSeriesIndexCreationTask;
import net.ravendb.client.documents.indexes.timeSeries.AbstractTimeSeriesIndexCreationTask;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_22477Test {

    @Test
    public void indexes_SearchEngineType_Is_Respected_Counters() {
        assertCorax(new MyCounterIndex().createIndexDefinition());
        assertCorax(new AverageHeartRate().createIndexDefinition());
        assertCorax(new CounterMapReduceIndexForMultipleCounterGroups().createIndexDefinition());
    }

    @Test
    public void indexes_SearchEngineType_Is_Respected_TimeSeries() {
        assertCorax(new MyTsIndex().createIndexDefinition());
        assertCorax(new MyTsIndex_Strong().createIndexDefinition());
        assertCorax(new TimeSeriesIndex().createIndexDefinition());
    }

    @Test
    public void compoundFields_Are_Passed_To_Index_Definition() {
        assertCompoundField(new MyCounterIndex());
        assertCompoundField(new CounterMapReduceIndexForMultipleCounterGroups());
        assertCompoundField(new MyTsIndex());
        assertCompoundField(new TimeSeriesIndex());
    }

    // RavenDB-21021
    @Test
    public void compoundFields_Are_Passed_To_Index_Definition_MultiMap() {
        assertCompoundField(new UsersAndCompanies_ByName());
    }

    private static void assertCompoundField(AbstractIndexCreationTaskBase<? extends IndexDefinition> index) {
        index.compoundField("First", "Second");

        assertThat(index.createIndexDefinition().getCompoundFields())
                .containsExactly(new String[] { "First", "Second" });
    }

    private static void assertCorax(IndexDefinition indexDefinition) {
        assertThat(indexDefinition.getConfiguration().get(Constants.Configuration.Indexes.INDEXING_STATIC_SEARCH_ENGINE_TYPE))
                .isEqualTo("Corax");
    }

    public static class UsersAndCompanies_ByName extends AbstractMultiMapIndexCreationTask {
        public UsersAndCompanies_ByName() {
            addMap("from u in docs.Users select new { Name = u.name }");
            addMap("from c in docs.Companies select new { Name = c.name }");
        }
    }

    public static class MyCounterIndex extends AbstractJavaScriptCountersIndexCreationTask {
        public MyCounterIndex() {
            setMaps(Collections.singleton("counters.map('Companies', 'HeartRate', function (counter) {\n" +
                    "return {\n" +
                    "    HeartBeat: counter.Value,\n" +
                    "    Name: counter.Name,\n" +
                    "    User: counter.DocumentId\n" +
                    "};\n" +
                    "})"));

            searchEngineType = SearchEngineType.CORAX;
        }
    }

    public static class AverageHeartRate extends AbstractCountersIndexCreationTask {
        public AverageHeartRate() {
            map = "from counter in counters.Users.HeartRate " +
                    "select new { " +
                    "    HeartBeat = counter.Value, " +
                    "    Count = 1, " +
                    "    Name = counter.Name " +
                    "}";

            reduce = "from r in results " +
                    "group r by r.Name into g " +
                    "let sumHeartBeat = g.Sum(x => x.HeartBeat) " +
                    "let sumCount = g.Sum(x => x.Count) " +
                    "select new { " +
                    "    HeartBeat = sumHeartBeat / sumCount, " +
                    "    Name = g.Key, " +
                    "    Count = sumCount " +
                    "}";

            searchEngineType = SearchEngineType.CORAX;
        }
    }

    public static class CounterMapReduceIndexForMultipleCounterGroups extends AbstractMultiMapCountersIndexCreationTask {
        private static final int N = 100;

        public CounterMapReduceIndexForMultipleCounterGroups() {
            for (int i = 0; i < N; i++) {
                addMap("from counter in counters.Users.Counter" + i + " " +
                        "select new { Value = counter.Value, Count = 1 }");
            }

            reduce = "from result in results " +
                    "group result by new { result.Value } into g " +
                    "select new { " +
                    "    Value = g.Key.Value, " +
                    "    Count = g.Sum(r => r.Count) " +
                    "}";

            searchEngineType = SearchEngineType.CORAX;
        }
    }

    public static class MyTsIndex extends AbstractJavaScriptTimeSeriesIndexCreationTask {
        public MyTsIndex() {
            setMaps(Collections.singleton("timeSeries.map('Companies', 'HeartRate', function (ts) {\n" +
                    "return ts.Entries.map(entry => ({\n" +
                    "        HeartBeat: entry.Values[0],\n" +
                    "        Date: new Date(entry.Timestamp.getFullYear(), entry.Timestamp.getMonth(), entry.Timestamp.getDate()),\n" +
                    "        User: ts.DocumentId\n" +
                    "    }));\n" +
                    "})"));

            searchEngineType = SearchEngineType.CORAX;
        }
    }

    public static class MyTsIndex_Strong extends AbstractTimeSeriesIndexCreationTask {
        public MyTsIndex_Strong() {
            map = "from ts in timeSeries.Companies.HeartRate " +
                    "from entry in ts.Entries " +
                    "select new { " +
                    "    HeartBeat = entry.Values[0], " +
                    "    entry.Timestamp.Date, " +
                    "    User = ts.DocumentId " +
                    "}";

            searchEngineType = SearchEngineType.CORAX;
        }
    }

    public static class TimeSeriesIndex extends AbstractMultiMapTimeSeriesIndexCreationTask {
        public TimeSeriesIndex() {
            String[] names = new String[] {
                    "Heartrate", "Heartrate@By6Hours", "Heartrate@By1Day", "Heartrate@By30Minutes", "Heartrate@By1Hour"
            };

            for (String name : names) {
                addMap("from ts in timeSeries.Users[\"" + name + "\"] " +
                        "from entry in ts.Entries " +
                        "select new { " +
                        "    Name = ts.Name, " +
                        "    Value = entry.Value, " +
                        "    Start = ts.Start, " +
                        "    End = ts.End " +
                        "}");
            }

            searchEngineType = SearchEngineType.CORAX;
        }
    }
}
