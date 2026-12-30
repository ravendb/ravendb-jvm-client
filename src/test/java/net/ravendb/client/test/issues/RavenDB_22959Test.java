package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.timeSeries.TimeSeriesEntry;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_22959Test extends RemoteTestBase {

    private static final String[] TAGS = new String[] { "watches/apple", "watches/galaxy", "watches/fitbit", "watches/garmin" };

    private static final Instant BASE_TIME = Instant.parse("2024-01-01T01:30:00Z");
    private static final Date FROM = Date.from(BASE_TIME.plus(Duration.ofHours(12)));
    private static final Date TO = Date.from(BASE_TIME.plus(Duration.ofHours(60)));

    @Test
    public void sessionLoadWithIncludeAllTimeSeriesByRange() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Shahar");
                session.store(user, "Users/1");
                session.saveChanges();

                appendTimeSeries(session, "Users/1");
            }

            try (IDocumentSession session = store.openSession()) {
                List<User> queryResults = session.query(User.class)
                        .whereEquals("id", "Users/1")
                        .include(includeBuilder -> includeBuilder.includeAllTimeSeries(FROM, TO))
                        .toList();

                assertThat(queryResults)
                        .hasSize(1);

                assertRangeEntries(session, queryResults.get(0));

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, "Users/1", includeBuilder -> includeBuilder.includeAllTimeSeries(FROM, TO));

                assertRangeEntries(session, user);

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);
            }

            try (IDocumentSession session = store.openSession()) {
                List<User> queryResults = session.query(User.class)
                        .whereEquals("id", "Users/1")
                        .include(includeBuilder -> includeBuilder.includeAllTimeSeries())
                        .toList();

                assertThat(queryResults)
                        .hasSize(1);

                assertAllEntries(session, queryResults.get(0));

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, "Users/1", includeBuilder -> includeBuilder.includeAllTimeSeries());

                assertAllEntries(session, user);

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);
            }
        }
    }

    @Test
    public void sessionLoadWithIncludeAllTimeSeriesByRangeWithMultipleDocs() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String[] ids = new String[] { "Users/1", "Users/2", "Users/3", "Users/4" };

            try (IDocumentSession session = store.openSession()) {
                for (int i = 0; i < ids.length; i++) {
                    User user = new User();
                    user.setName(i % 2 == 0 ? "Shahar" : "Omer");
                    session.store(user, ids[i]);
                    session.saveChanges();
                }

                appendTimeSeries(session, ids);
            }

            try (IDocumentSession session = store.openSession()) {
                List<User> queryResults = session.query(User.class)
                        .whereEquals("name", "Shahar")
                        .include(includeBuilder -> includeBuilder.includeAllTimeSeries(FROM, TO))
                        .toList();

                assertThat(queryResults)
                        .hasSize(2);

                for (User user : queryResults) {
                    assertRangeEntries(session, user);
                }

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);

                queryResults = session.query(User.class)
                        .whereEquals("name", "Omer")
                        .toList();

                for (User user : queryResults) {
                    assertRangeEntries(session, user);
                }

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(8);
            }

            try (IDocumentSession session = store.openSession()) {
                List<User> queryResults = session.query(User.class)
                        .whereEquals("name", "Shahar")
                        .include(includeBuilder -> includeBuilder.includeAllTimeSeries())
                        .toList();

                assertThat(queryResults)
                        .hasSize(2);

                for (User user : queryResults) {
                    assertRangeEntries(session, user);
                }

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(1);

                queryResults = session.query(User.class)
                        .whereEquals("name", "Omer")
                        .toList();

                for (User user : queryResults) {
                    assertRangeEntries(session, user);
                }

                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(8);
            }
        }
    }

    private static void appendTimeSeries(IDocumentSession session, String... ids) {
        Instant time = BASE_TIME;

        for (int i = 0; i < TAGS.length; i++) {
            for (int t = 1; t <= 3; t++) {
                for (String docId : ids) {
                    double val = t * 10 + i;
                    session.timeSeriesFor(docId, "TimeSeries" + t).append(Date.from(time), new double[] { val }, TAGS[i]);
                }
            }
            session.saveChanges();

            time = time.plus(Duration.ofDays(1));
        }
    }

    private static void assertRangeEntries(IDocumentSession session, User user) {
        for (int t = 1; t <= 3; t++) {
            TimeSeriesEntry[] entries = session.timeSeriesFor(user, "TimeSeries" + t).get(FROM, TO);
            assertThat(entries)
                    .hasSize(2);
            assertThat(entries[0].getTag())
                    .isEqualTo(TAGS[1]);
            assertThat(entries[1].getTag())
                    .isEqualTo(TAGS[2]);
        }
    }

    private static void assertAllEntries(IDocumentSession session, User user) {
        for (int t = 1; t <= 3; t++) {
            TimeSeriesEntry[] entries = session.timeSeriesFor(user, "TimeSeries" + t).get();
            assertThat(entries)
                    .hasSize(4);
        }
    }
}
