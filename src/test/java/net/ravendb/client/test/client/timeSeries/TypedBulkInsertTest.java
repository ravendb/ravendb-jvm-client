package net.ravendb.client.test.client.timeSeries;

import net.ravendb.client.RavenTestHelper;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.attachments.AttachmentIteratorResult;
import net.ravendb.client.documents.operations.attachments.AttachmentRequest;
import net.ravendb.client.documents.operations.attachments.CloseableAttachmentsResult;
import net.ravendb.client.documents.operations.counters.CountersDetail;
import net.ravendb.client.documents.operations.counters.GetCountersOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.timeSeries.TimeSeriesEntry;
import net.ravendb.client.documents.session.timeSeries.TypedTimeSeriesEntry;
import net.ravendb.client.exceptions.BulkInsertInvalidOperationException;
import net.ravendb.client.infrastructure.entities.User;
import net.ravendb.client.test.client.attachments.AttachmentsStreamTest;
import org.apache.commons.lang3.time.DateUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TypedBulkInsertTest extends RemoteTestBase {

    @Test
    public void canCreateSimpleTimeSeries() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();

            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(baseline);
                    TimeSeriesTypedSessionTest.HeartRateMeasure measure2 = new TimeSeriesTypedSessionTest.HeartRateMeasure();
                    measure2.setHeartRate(59);
                    measure.setValue(measure2);
                    measure.setTag("watches/fitbit");

                    timeSeriesBulkInsert.append(measure);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get();
                assertThat(vals)
                        .hasSize(1);
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> val = vals[0];

                assertThat(val.getValue().getHeartRate())
                        .isEqualTo(59);
                assertThat(val.getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(val.getTimestamp())
                        .isEqualTo(baseline);
            }
        }
    }

    @Test
    public void canCreateSimpleTimeSeries2() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();

            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");

                bulkInsert.store(user, documentId);

                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                measure.setTimestamp(DateUtils.addMinutes(baseline, 1));
                measure.setValue(new TimeSeriesTypedSessionTest.HeartRateMeasure());
                measure.getValue().setHeartRate(59);
                measure.setTag("watches/fitbit");

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 2), TimeSeriesTypedSessionTest.HeartRateMeasure.create(60), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 2), TimeSeriesTypedSessionTest.HeartRateMeasure.create(61), "watches/fitbit");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] val = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get();

                assertThat(val)
                        .hasSize(2);
            }
        }
    }

    @Test
    public void canCreateTimeSeriesWithoutPassingName() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.StockPrice> timeSeriesBulkInsert = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.StockPrice.class, documentId)) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.StockPrice> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(baseline);
                    TimeSeriesTypedSessionTest.StockPrice stockPrice = new TimeSeriesTypedSessionTest.StockPrice();
                    stockPrice.setClose(1);
                    stockPrice.setOpen(2);
                    stockPrice.setHigh(3);
                    stockPrice.setLow(4);
                    stockPrice.setVolume(55);
                    measure.setValue(stockPrice);
                    measure.setTag("tag");

                    timeSeriesBulkInsert.append(measure);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.StockPrice>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.StockPrice.class, documentId)
                        .get();
                assertThat(vals)
                        .hasSize(1);
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.StockPrice> val = vals[0];

                assertThat(val.getValue().getClose())
                        .isEqualTo(1);
                assertThat(val.getValue().getOpen())
                        .isEqualTo(2);
                assertThat(val.getValue().getHigh())
                        .isEqualTo(3);
                assertThat(val.getValue().getLow())
                        .isEqualTo(4);
                assertThat(val.getValue().getVolume())
                        .isEqualTo(55);

                assertThat(val.getTag())
                        .isEqualTo("tag");
                assertThat(val.getTimestamp())
                        .isEqualTo(baseline);
            }

            try (IDocumentSession session = store.openSession()) {
                User doc = session.load(User.class, documentId);
                List<String> names = session.advanced().getTimeSeriesFor(doc);

                assertThat(names)
                        .hasSize(1);
                assertThat(names.get(0))
                        .isEqualTo("StockPrices");
            }
        }
    }

    @Test
    public void canDeleteTimestamp() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");

                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 2), TimeSeriesTypedSessionTest.HeartRateMeasure.create(69), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 3), TimeSeriesTypedSessionTest.HeartRateMeasure.create(79), "watches/fitbit");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Oren");
                session.store(user, documentId);
                session.timeSeriesFor(documentId, "Heartrate")
                        .delete(DateUtils.addMinutes(baseline, 2));

                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                TimeSeriesEntry[] vals = session.timeSeriesFor(documentId, "Heartrate")
                        .get();

                assertThat(vals)
                        .hasSize(2);
                assertThat(vals[0].getValues())
                        .isEqualTo(new double[] { 59 });
                assertThat(vals[0].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[0].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 1));

                assertThat(vals[1].getValues())
                        .isEqualTo(new double[] { 79 });
                assertThat(vals[1].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[1].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 3));
            }
        }
    }

    @Test
    public void usingDifferentTags() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();

            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 2), TimeSeriesTypedSessionTest.HeartRateMeasure.create(70), "watches/apple");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TimeSeriesEntry[] vals = session.timeSeriesFor(documentId, "Heartrate")
                        .get();

                assertThat(vals)
                        .hasSize(2);
                assertThat(vals[0].getValues())
                        .isEqualTo(new double[] { 59 });
                assertThat(vals[0].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[0].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 1));

                assertThat(vals[1].getValues())
                        .isEqualTo(new double[] { 70 });
                assertThat(vals[1].getTag())
                        .isEqualTo("watches/apple");
                assertThat(vals[1].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 2));

            }
        }
    }

    @Test
    public void canStoreAndReadMultipleTimestamps() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> ts = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId)) {
                    ts.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId)) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 2), TimeSeriesTypedSessionTest.HeartRateMeasure.create(61), "watches/fitbit");
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 3), TimeSeriesTypedSessionTest.HeartRateMeasure.create(62), "watches/apple-watch");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId)
                        .get();

                assertThat(vals)
                        .hasSize(3);

                assertThat(vals[0].getValue().getHeartRate())
                        .isEqualTo(59);
                assertThat(vals[0].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[0].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 1));

                assertThat(vals[1].getValue().getHeartRate())
                        .isEqualTo(61);
                assertThat(vals[1].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[1].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 2));

                assertThat(vals[2].getValue().getHeartRate())
                        .isEqualTo(62);
                assertThat(vals[2].getTag())
                        .isEqualTo("watches/apple-watch");
                assertThat(vals[2].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 3));
            }
        }
    }

    @Test
    public void canStoreLargeNumberOfValues() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Oren");
                session.store(user, documentId);
                session.saveChanges();
            }

            int offset = 0;

            for (int i = 0; i < 10; i++) {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                        for (int j = 0; j < 1000; j++) {
                            timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset++), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                        }
                    }
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get(null, null);

                assertThat(vals)
                        .hasSize(10_000);

                for (int i = 0; i < 10_000; i++) {
                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, i));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(1 + i);
                }
            }
        }
    }

    @Test
    public void canStoreValuesOutOfOrder() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Oren");
                session.store(user, documentId);
                session.saveChanges();
            }

            final int retries = 1000;

            int offset = 0;

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    for (int j = 0; j < retries; j++) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                        offset += 5;
                    }
                }
            }

            offset = 1;

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    for (int j = 0; j < retries; j++) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                        offset += 5;
                    }
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get(null, null);

                assertThat(vals)
                        .hasSize(2 * retries);

                offset = 0;
                for (int i = 0; i < retries; i++) {
                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, offset));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(offset);

                    offset++;
                    i++;

                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, offset));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(offset);

                    offset += 4;
                }
            }
        }
    }

    @Test
    public void canGetTimeSeriesNames() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String documentId1 = "users/karmel";
            String documentId2 = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(new User(), documentId1);
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.StockPrice> ts =
                             bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.StockPrice.class, documentId1, "Nasdaq2")) {
                    TimeSeriesTypedSessionTest.StockPrice stockPrice = new TimeSeriesTypedSessionTest.StockPrice();
                    stockPrice.setOpen(7547.31);
                    stockPrice.setClose(7123.5);
                    ts.append(new Date(), stockPrice, "web");
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> ts =
                             bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId1, "Heartrate2")) {
                    TimeSeriesTypedSessionTest.HeartRateMeasure heartRateMeasure = new TimeSeriesTypedSessionTest.HeartRateMeasure();
                    heartRateMeasure.setHeartRate(76);
                    ts.append(new Date(), heartRateMeasure, "watches/apple");
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(new User(), documentId2);
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.StockPrice> ts =
                             bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.StockPrice.class, documentId2, "Nasdaq")) {
                    TimeSeriesTypedSessionTest.StockPrice stockPrice = new TimeSeriesTypedSessionTest.StockPrice();
                    stockPrice.setOpen(7547.31);
                    stockPrice.setClose(7123.5);
                    ts.append(new Date(), stockPrice, "web");
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> ts =
                             bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "Heartrate")) {
                    ts.append(new Date(), TimeSeriesTypedSessionTest.HeartRateMeasure.create(58), "fitbit");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, documentId2);
                List<String> tsNames = session.advanced().getTimeSeriesFor(user);
                assertThat(tsNames)
                        .hasSize(2);

                // should be sorted
                assertThat(tsNames.get(0))
                        .isEqualTo("Heartrate");
                assertThat(tsNames.get(1))
                        .isEqualTo("Nasdaq");
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, documentId1);
                List<String> tsNames = session.advanced().getTimeSeriesFor(user);
                assertThat(tsNames)
                        .hasSize(2);

                // should be sorted
                assertThat(tsNames.get(0))
                        .isEqualTo("Heartrate2");
                assertThat(tsNames.get(1))
                        .isEqualTo("Nasdaq2");
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> ts =
                             bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "heartrate")) {
                    ts.append(DateUtils.addMinutes(RavenTestHelper.utcToday(), 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(58), "fitbit");
                }
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, "users/ayende");
                List<String> tsNames = session.advanced().getTimeSeriesFor(user);
                assertThat(tsNames)
                        .hasSize(2);

                // should preserve original casing
                assertThat(tsNames.get(0))
                        .isEqualTo("Heartrate");
                assertThat(tsNames.get(1))
                        .isEqualTo("Nasdaq");
            }
        }
    }

    @Test
    public void canGetTimeSeriesNames2() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Oren");
                session.store(user, documentId);
                session.saveChanges();
            }

            int offset = 0;

            for (int i = 0; i < 100; i++) {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                        for (int j = 0; j < 1000; j++) {
                            timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset++), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                        }
                    }
                }
            }

            offset = 0;

            for (int i = 0; i < 100; i++) {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Pulse")) {
                        for (int j = 0; j < 1000; j++) {
                            timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset++), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                        }
                    }
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get(null, null);
                assertThat(vals)
                        .hasSize(100_000);

                for (int i = 0; i < 100_000; i++) {
                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, i));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(1 + i);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Pulse")
                        .get(null, null);
                assertThat(vals)
                        .hasSize(100_000);

                for (int i = 0; i < 100_000; i++) {
                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, i));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(1 + i);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, "users/ayende");
                List<String> tsNames = session.advanced().getTimeSeriesFor(user);
                assertThat(tsNames)
                        .hasSize(2);

                // should be sorted
                assertThat(tsNames.get(0))
                        .isEqualTo("Heartrate");
                assertThat(tsNames.get(1))
                        .isEqualTo("Pulse");
            }
        }
    }

    @Test
    public void documentsChangeVectorShouldBeUpdatedAfterAddingNewTimeSeries() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 1; i <= 5; i++) {
                    String id = "users/" + i;
                    User user = new User();
                    user.setName("Oren");
                    bulkInsert.store(user, id);

                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, id, "Heartrate")) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                    }
                }
            }

            List<String> cvs = new ArrayList<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 1; i <= 5; i++) {
                    String id = "users/" + i;
                    User user = new User();
                    user.setName("Oren");
                    bulkInsert.store(user, id);

                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, id, "Heartrate")) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                    }
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert();
                 IDocumentSession session = store.openSession()) {
                for (int i = 2; i < 5; i++) {
                    String id = "users/" + i;
                    User u = session.load(User.class, id);
                    String cv = session.advanced().getChangeVectorFor(u);
                    cvs.add(cv);

                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.StockPrice> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.StockPrice.class, id, "Nasdaq")) {
                        TimeSeriesTypedSessionTest.StockPrice stockPrice = new TimeSeriesTypedSessionTest.StockPrice();
                        stockPrice.setHigh(4012.5d);
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), stockPrice, "web");
                    }
                }
            }

            try (IDocumentSession session = store.openSession()) {
                for (int i = 2; i < 5; i++) {
                    User u = session.load(User.class, "users/" + i);
                    String cv = session.advanced().getChangeVectorFor(u);
                    String oldCv = cvs.get(i - 2);

                    assertThat(RavenTestHelper.isChangeVectorUpdate(cv, oldCv))
                            .isTrue();
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = { 128, 1024, 10 * 1024, 100 * 1024 })
    public void canAppendALotOfTimeSeries(int numberOfMeasures) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            int offset = 0;

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")) {
                    for (int j = 0; j < numberOfMeasures; j++) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, offset++), TimeSeriesTypedSessionTest.HeartRateMeasure.create(offset), "watches/fitbit");
                    }
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId, "Heartrate")
                        .get(null, null);
                assertThat(vals)
                        .hasSize(numberOfMeasures);

                for (int i = 0; i < numberOfMeasures; i++) {
                    assertThat(vals[i].getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, i));
                    assertThat(vals[i].getValue().getHeartRate())
                            .isEqualTo(1 + i);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                User user = session.load(User.class, "users/ayende");
                List<String> tsNames = session.advanced().getTimeSeriesFor(user);
                assertThat(tsNames)
                        .hasSize(1);

                assertThat(tsNames.get(0))
                        .isEqualTo("Heartrate");
            }
        }
    }

    @Test
    public void errorHandling() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            String documentId = "users/ayende";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId);

                try (BulkInsertOperation.TimeSeriesBulkInsert timeSeriesBulkInsert = bulkInsert.timeSeriesFor(documentId, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), 59d, "watches/fitbit");

                    String errorMessage = "There is an already running time series operation, did you forget to close it?";

                    assertThatThrownBy(() -> {
                        User user1 = new User();
                        user1.setName("Oren");
                        bulkInsert.store(user1, documentId);
                    })
                            .isExactlyInstanceOf(BulkInsertInvalidOperationException.class)
                            .hasMessage(errorMessage);

                    assertThatThrownBy(() -> bulkInsert.countersFor("test").increment("1", 1))
                            .isExactlyInstanceOf(BulkInsertInvalidOperationException.class)
                            .hasMessage(errorMessage);

                    assertThatThrownBy(() -> bulkInsert.timeSeriesFor(documentId, "Pulse"))
                            .isExactlyInstanceOf(BulkInsertInvalidOperationException.class)
                            .hasMessage(errorMessage);

                    assertThatThrownBy(() -> bulkInsert.timeSeriesFor(documentId, "Heartrate"))
                            .isExactlyInstanceOf(BulkInsertInvalidOperationException.class)
                            .hasMessage(errorMessage);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TimeSeriesEntry[] vals = session.timeSeriesFor(documentId, "Heartrate")
                        .get(null, null);

                assertThat(vals)
                        .hasSize(1);
                assertThat(vals[0].getValues())
                        .isEqualTo(new double[] { 59 });
                assertThat(vals[0].getTag())
                        .isEqualTo("watches/fitbit");
                assertThat(vals[0].getTimestamp())
                        .isEqualTo(DateUtils.addMinutes(baseline, 1));
            }
        }
    }

    @Test
    public void canHaveBulkInsertWithDocumentsAndAttachmentAndCountersAndTypedTimeSeries() throws Exception {
        int count = 100;
        int size = 64 * 1024;

        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();
            Map<String, Map<String, byte[]>> streams = new HashMap<>();
            Map<String, String> counters = new HashMap<>();
            Map<String, BulkInsertOperation.AttachmentsBulkInsert> bulks = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 0; i < count; i++) {
                    String id = "name/" + i;
                    streams.put(id, new HashMap<>());

                    // insert Documents
                    User user = new User();
                    user.setName("Name_" + i);
                    bulkInsert.store(user, id);

                    bulks.put(id, bulkInsert.attachmentsFor(id));
                }

                for (Map.Entry<String, BulkInsertOperation.AttachmentsBulkInsert> bulk : bulks.entrySet()) {
                    Random rnd = new Random();
                    byte[] bArr = new byte[size];
                    rnd.nextBytes(bArr);
                    String name = bulk.getKey() + "_" + rnd.nextInt(100);

                    // insert Attachments
                    bulk.getValue().store(name, bArr);

                    streams.get(bulk.getKey()).put(name, bArr);

                    // insert Counters
                    bulkInsert.countersFor(bulk.getKey()).increment(name);
                    counters.put(bulk.getKey(), name);

                    // insert Time Series
                    try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                                 = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, bulk.getKey(), "HeartRate")) {
                        timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitBit");
                    }
                }
            }

            for (String id : streams.keySet()) {
                try (IDocumentSession session = store.openSession()) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] timeSeriesVals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, id, "HeartRate")
                            .get(null, null);

                    assertThat(timeSeriesVals)
                            .isNotEmpty();
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesVal = timeSeriesVals[0];
                    assertThat(timeSeriesVal.getValue().getHeartRate())
                            .isEqualTo(59);
                    assertThat(timeSeriesVal.getTag())
                            .isEqualTo("watches/fitBit");
                    assertThat(timeSeriesVal.getTimestamp())
                            .isEqualTo(DateUtils.addMinutes(baseline, 1));

                    List<AttachmentRequest> attachmentNames = streams.get(id)
                            .keySet()
                            .stream()
                            .map(x -> new AttachmentRequest(id, x))
                            .collect(Collectors.toList());
                    try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentNames)) {
                        assertThat(attachmentsResult.hasNext())
                                .isTrue();
                        while (attachmentsResult.hasNext()) {
                            AttachmentIteratorResult item = attachmentsResult.next();
                            assertThat(item)
                                    .isNotNull();
                            assertThat(AttachmentsStreamTest.compareStreams(item.getStream(),
                                    new ByteArrayInputStream(streams.get(id).get(item.getDetails().getName()))))
                                    .isTrue();
                        }
                    }
                }

                CountersDetail counterDetails = store.operations()
                        .send(new GetCountersOperation(id, new String[] { counters.get(id) }));
                assertThat(counterDetails.getCounters().get(0).getTotalValue())
                        .isEqualTo(1);
            }
        }
    }

    @Test
    public void canStoreAndReadMultipleTimeseriesForDifferentDocuments() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Date baseline = RavenTestHelper.utcToday();

            String documentId1 = "users/ayende";
            String documentId2 = "users/grisha";

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("Oren");
                bulkInsert.store(user, documentId1);
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId1, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                }

                User user2 = new User();
                user2.setName("Grisha");
                bulkInsert.store(user2, documentId2);

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "Heartrate")) {
                    timeSeriesBulkInsert.append(DateUtils.addMinutes(baseline, 1), TimeSeriesTypedSessionTest.HeartRateMeasure.create(59), "watches/fitbit");
                }
            }

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId1, "Heartrate")) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(DateUtils.addMinutes(baseline, 2));
                    measure.setTag("watches/fitbit");
                    measure.setValue(TimeSeriesTypedSessionTest.HeartRateMeasure.create(61));

                    timeSeriesBulkInsert.append(measure);
                }

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "Heartrate")) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(DateUtils.addMinutes(baseline, 2));
                    measure.setTag("watches/fitbit");
                    measure.setValue(TimeSeriesTypedSessionTest.HeartRateMeasure.create(61));

                    timeSeriesBulkInsert.append(measure);
                }

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId1, "Heartrate")) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(DateUtils.addMinutes(baseline, 3));
                    measure.setTag("watches/apple-watch");
                    measure.setValue(TimeSeriesTypedSessionTest.HeartRateMeasure.create(62));

                    timeSeriesBulkInsert.append(measure);
                }

                try (BulkInsertOperation.TypedTimeSeriesBulkInsert<TimeSeriesTypedSessionTest.HeartRateMeasure> timeSeriesBulkInsert
                             = bulkInsert.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "Heartrate")) {
                    TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure> measure = new TypedTimeSeriesEntry<>();
                    measure.setTimestamp(DateUtils.addMinutes(baseline, 3));
                    measure.setTag("watches/apple-watch");
                    measure.setValue(TimeSeriesTypedSessionTest.HeartRateMeasure.create(62));

                    timeSeriesBulkInsert.append(measure);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId1, "Heartrate")
                        .get();

                validateValues(baseline, vals);

                vals = session.timeSeriesFor(TimeSeriesTypedSessionTest.HeartRateMeasure.class, documentId2, "Heartrate")
                        .get();

                validateValues(baseline, vals);
            }
        }
    }

    private static void validateValues(Date baseline, TypedTimeSeriesEntry<TimeSeriesTypedSessionTest.HeartRateMeasure>[] vals) {
        assertThat(vals)
                .hasSize(3);

        assertThat(vals[0].getValue().getHeartRate())
                .isEqualTo(59);
        assertThat(vals[0].getTag())
                .isEqualTo("watches/fitbit");
        assertThat(vals[0].getTimestamp())
                .isEqualTo(DateUtils.addMinutes(baseline, 1));

        assertThat(vals[1].getValue().getHeartRate())
                .isEqualTo(61);
        assertThat(vals[1].getTag())
                .isEqualTo("watches/fitbit");
        assertThat(vals[1].getTimestamp())
                .isEqualTo(DateUtils.addMinutes(baseline, 2));

        assertThat(vals[2].getValue().getHeartRate())
                .isEqualTo(62);
        assertThat(vals[2].getTag())
                .isEqualTo("watches/apple-watch");
        assertThat(vals[2].getTimestamp())
                .isEqualTo(DateUtils.addMinutes(baseline, 3));
    }
}
