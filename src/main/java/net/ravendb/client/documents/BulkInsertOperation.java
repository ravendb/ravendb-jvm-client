package net.ravendb.client.documents;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.Constants;
import net.ravendb.client.documents.bulkInsert.BulkInsertOperationBase;
import net.ravendb.client.documents.bulkInsert.BulkInsertOptions;
import net.ravendb.client.documents.bulkInsert.BulkInsertWriter;
import net.ravendb.client.documents.commands.GetNextOperationIdCommand;
import net.ravendb.client.documents.commands.KillOperationCommand;
import net.ravendb.client.documents.commands.batches.CommandType;
import net.ravendb.client.documents.commands.batches.PutAttachmentCommandHelper;
import net.ravendb.client.documents.conventions.DocumentConventions;
import net.ravendb.client.documents.identity.GenerateEntityIdOnTheClient;
import net.ravendb.client.documents.operations.BulkInsertObserver;
import net.ravendb.client.documents.operations.BulkInsertProgress;
import net.ravendb.client.documents.operations.GetOperationStateOperation;
import net.ravendb.client.documents.operations.attachments.RemoteAttachmentParameters;
import net.ravendb.client.documents.operations.attachments.StoreAttachmentParameters;
import net.ravendb.client.documents.session.*;
import net.ravendb.client.documents.session.timeSeries.TimeSeriesValuesHelper;
import net.ravendb.client.documents.session.timeSeries.TypedTimeSeriesEntry;
import net.ravendb.client.documents.timeSeries.TimeSeriesOperations;
import net.ravendb.client.extensions.JsonExtensions;
import net.ravendb.client.exceptions.BulkInsertClientException;
import net.ravendb.client.exceptions.BulkInsertInvalidOperationException;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertAbortedException;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertProtocolViolationException;
import net.ravendb.client.http.HttpCompressionAlgorithm;
import net.ravendb.client.http.RavenCommand;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.http.ServerNode;
import net.ravendb.client.json.MetadataAsDictionary;
import net.ravendb.client.primitives.*;
import net.ravendb.client.primitives.Timer;
import net.ravendb.client.util.StreamExposerContent;
import net.ravendb.client.documents.operations.backups.CompressionLevel;
import net.ravendb.client.util.GzipLevelCompressingEntity;
import net.ravendb.client.util.ZstdCompressingEntity;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.NotImplementedException;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpEntity;

import java.io.*;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;
import java.util.zip.Deflater;

public class BulkInsertOperation extends BulkInsertOperationBase<Object> implements CleanCloseable {

    private final BulkInsertOptions _options;
    private final String _database;
    private final GenerateEntityIdOnTheClient _generateEntityIdOnTheClient;

    public AttachmentsBulkInsertOperation getAttachmentsOperation() {
        return attachmentsOperation;
    }

    private final AttachmentsBulkInsertOperation attachmentsOperation;

    public static class BulkInsertStreamExposerContent extends StreamExposerContent {
       public void done() {
           if (complete()) {
               throw new BulkInsertProtocolViolationException("Unable to close the stream");
           }
       }
    }

    private static class BulkInsertCommand extends RavenCommand<ClassicHttpResponse> {

        @Override
        public boolean isReadRequest() {
            return false;
        }

        private final HttpCompressionAlgorithm _compressionAlgorithm;
        private final CompressionLevel _compressionLevel;

        private final BulkInsertStreamExposerContent _stream;

        private final boolean _skipOverwriteIfUnchanged;
        private final long _id;

        private String _requestNodeTag;

        public BulkInsertCommand(long id, HttpCompressionAlgorithm compressionAlgorithm, CompressionLevel compressionLevel, BulkInsertStreamExposerContent stream, String nodeTag, boolean skipOverwriteIfUnchanged) {
            super(ClassicHttpResponse.class);
            _compressionAlgorithm = compressionAlgorithm;
            _compressionLevel = compressionLevel;
            _stream = stream;
            _id = id;
            this.selectedNodeTag = nodeTag;
            this._skipOverwriteIfUnchanged = skipOverwriteIfUnchanged;
            timeout = Duration.ofHours(12);
        }

        public String getRequestNodeTag() {
            return _requestNodeTag;
        }

        @Override
        public HttpUriRequestBase createRequest(ServerNode node) {
            _requestNodeTag = node.getClusterTag();

            String url = node.getUrl()
                    + "/databases/"
                    + node.getDatabase()
                    + "/bulk_insert?id=" + _id
                    + "&skipOverwriteIfUnchanged=" + (_skipOverwriteIfUnchanged ? "true" : "false");

            HttpPost message = new HttpPost(url);
            message.setEntity(wrapEntity(_stream));
            return message;
        }

        private HttpEntity wrapEntity(HttpEntity entity) {
            if (_compressionLevel == null || _compressionLevel == CompressionLevel.NO_COMPRESSION) {
                return entity;
            }

            switch (_compressionAlgorithm) {
                case Gzip:
                    return new GzipLevelCompressingEntity(entity, toGzipLevel(_compressionLevel));
                case Zstd:
                    return new ZstdCompressingEntity(entity, toZstdLevel(_compressionLevel));
                default:
                    throw new IllegalArgumentException("Invalid compression entity: " + _compressionAlgorithm);
            }
        }

        private static int toGzipLevel(CompressionLevel compressionLevel) {
            switch (compressionLevel) {
                case OPTIMAL:
                    return Deflater.DEFAULT_COMPRESSION;
                case FASTEST:
                    return Deflater.BEST_SPEED;
                default:
                    throw new IllegalArgumentException("Invalid compression level: " + compressionLevel);
            }
        }

        private static int toZstdLevel(CompressionLevel compressionLevel) {
            switch (compressionLevel) {
                case OPTIMAL:
                    return 0;
                case FASTEST:
                    return 1;
                default:
                    throw new IllegalArgumentException("Invalid compression level: " + compressionLevel);
            }
        }

        @Override
        public void setResponse(String response, boolean fromCache) {
            throw new NotImplementedException("Not implemented");
        }

        @Override
        public ClassicHttpResponse send(CloseableHttpClient client, HttpUriRequestBase request) throws IOException {
            try {
                return super.send(client, request);
            } catch (Exception e) {
                _stream.errorOnRequestStart(e);
                throw e;
            }
        }
    }

    private final ExecutorService _executorService;
    private final RequestExecutor _requestExecutor;
    private final ObjectMapper objectMapper;


    private CommandType _inProgressCommand;
    private final CountersBulkInsertOperation _countersOperation;
    private final AttachmentsBulkInsertOperation _attachmentsOperation;
    private String _nodeTag;


    private final int _timeSeriesBatchSize;

    private final AtomicInteger _concurrentCheck = new AtomicInteger();

    private boolean _first = true;
    private CompressionLevel compressionLevel;

    private CleanCloseable _unsubscribeChanges;
    private final List<EventHandler<BulkInsertOnProgressEventArgs>> _onProgress = new ArrayList<>();
    private boolean _onProgressInitialized = false;

    private final Timer _timer;
    private final Semaphore _streamLock;
    private final Duration _heartbeatCheckInterval = Duration.ofSeconds(120 / 4);

    public BulkInsertOperation(String database, DocumentStore store) {
        this(database, store, null);
    }

    public BulkInsertOperation(String database, DocumentStore store, BulkInsertOptions options) {
        _executorService = store.getExecutorService();
        _conventions = store.getConventions();
        _store = store;
        if (StringUtils.isBlank(database)) {
            throwNoDatabase();
        }

        this.compressionLevel = options != null
                ? ObjectUtils.firstNonNull(options.getCompressionLevel(), BulkInsertOptions.DEFAULT_COMPRESSION_LEVEL)
                : BulkInsertOptions.DEFAULT_COMPRESSION_LEVEL;

        this.attachmentsOperation = new AttachmentsBulkInsertOperation(this);
        _options = ObjectUtils.firstNonNull(options, new BulkInsertOptions());
        _database = database;
        _requestExecutor = store.getRequestExecutor(database);
        objectMapper = store.getConventions().getEntityMapper();

        _writer = new BulkInsertWriter(_executorService);
        _writer.initialize();

        _countersOperation = new CountersBulkInsertOperation(this);
        _attachmentsOperation = new AttachmentsBulkInsertOperation(this);

        _timeSeriesBatchSize = _conventions.bulkInsert().getTimeSeriesBatchSize();

        _generateEntityIdOnTheClient = new GenerateEntityIdOnTheClient(_requestExecutor.getConventions(),
                entity -> _requestExecutor.getConventions().generateDocumentId(database, entity));

        _streamLock = new Semaphore(1);

        TimerState timerState = new TimerState();
        timerState.parent = new WeakReference<>(this);

        _timer = new Timer(() -> this.handleHeartbeat(timerState), _heartbeatCheckInterval, _heartbeatCheckInterval, _executorService);
        timerState.timer = _timer;
    }

    private static class TimerState {
        public WeakReference<BulkInsertOperation> parent;
        public Timer timer;
    }

    private static void handleHeartbeat(TimerState timerState) {
        BulkInsertOperation bulkInsert = timerState.parent.get();
        if (bulkInsert == null) {
            timerState.timer.close();
            return;
        }

        bulkInsert.sendHeartBeat();
    }

    private void sendHeartBeat() {
        if (!isHeartbeatIntervalExceeded()) {
            return;
        }

        if (!_streamLock.tryAcquire()) {
            return; // if locked we are already writing
        }

        try {
            if (_writer.streamExposer.isDone()) {
                return; // writer already closed
            }

            executeBeforeStore();
            endPreviousCommandIfNeeded();
            if (!checkServerVersion(_requestExecutor.getLastServerVersion())) {
                return;
            }

            if (!_first) {
                writeComma();
            }

            _first = false;
            _inProgressCommand = CommandType.NONE;
            _writer.write("{\"Type\":\"HeartBeat\"}");

            flushIfNeeded(true);
        } catch (Exception e) {
            // ignore
        } finally {
            _streamLock.release();
        }
    }

    private static boolean checkServerVersion(String serverVersion) {
        try {
            if (serverVersion != null) {
                String[] versionParsed = serverVersion.split("\\.");
                int major = Integer.parseInt(versionParsed[0]);
                int minor = versionParsed.length > 1 ? Integer.parseInt(versionParsed[1]) : 0;
                int build = versionParsed.length > 2 ? Integer.parseInt(versionParsed[2]) : 0;

                // Version 6 only from 6.0.2
                if (major == 6 && minor > 0) {
                    return true;
                }

                if (major == 6 && minor == 0 && build < 2) {
                    return false;
                }

                // 5.4.108 or higher
                return major > 5 || (major == 5 && minor >= 4 && build >= 110);
            }
        } catch (NumberFormatException e) {
            return false;
        }

        return false;
    }


    public void addOnProgress(EventHandler<BulkInsertOnProgressEventArgs> handler) {
        this._onProgress.add(handler);
        _onProgressInitialized = true;
    }

    public void removeOnProgress(EventHandler<BulkInsertOnProgressEventArgs> handler) {
        this._onProgress.remove(handler);
    }

    public CompressionLevel getCompressionLevel() {
        return compressionLevel;
    }

    public void setCompressionLevel(CompressionLevel compressionLevel) {
        this.compressionLevel = compressionLevel;
    }

    /**
     * @return true if compression is enabled
     * @deprecated Bulk insert compression is now configured by compression level (enabled by default, as in the C# client). Use {@link #getCompressionLevel()} instead.
     */
    @Deprecated
    public boolean isUseCompression() {
        return compressionLevel != null && compressionLevel != CompressionLevel.NO_COMPRESSION;
    }

    /**
     * @param useCompression true sets compression level to FASTEST, false to NO_COMPRESSION
     * @deprecated Bulk insert compression is now configured by compression level (enabled by default, as in the C# client). Use {@link #setCompressionLevel(CompressionLevel)} instead.
     */
    @Deprecated
    public void setUseCompression(boolean useCompression) {
        this.compressionLevel = useCompression ? CompressionLevel.FASTEST : CompressionLevel.NO_COMPRESSION;
    }


    private static void throwNoDatabase() {
        throw new BulkInsertInvalidOperationException("Cannot start bulk insert operation without specifying a name of a database to operate on."
            + "Database name can be passed as an argument when bulk insert is being created or default database can be defined using 'DocumentStore.setDatabase' method.");
    }

    protected void waitForId() {
        if (_operationId != -1) {
            return;
        }

        GetNextOperationIdCommand bulkInsertGetIdRequest = new GetNextOperationIdCommand();
        _requestExecutor.execute(bulkInsertGetIdRequest);
        _operationId = bulkInsertGetIdRequest.getResult();
        _nodeTag = bulkInsertGetIdRequest.getNodeTag();

        if (_onProgressInitialized && _unsubscribeChanges == null) {
            _unsubscribeChanges = _store.changes(_database, _nodeTag)
                    .forOperationId(_operationId)
                    .subscribe(new BulkInsertObserver(this, _conventions));
        }
    }

    public void invokeOnProgress(BulkInsertProgress progress) {
        EventHelper.invoke(_onProgress, this, new BulkInsertOnProgressEventArgs(progress));
    }

    @SuppressWarnings("UnusedReturnValue")
    public String store(Object entity) {
        return store(entity, (IMetadataDictionary) null);
    }


    public String store(Object entity, IMetadataDictionary metadata) {
        String id;
        if (metadata == null || !metadata.containsKey(Constants.Documents.Metadata.ID)) {
            id = getId(entity);
        } else {
            id = (String) metadata.get(Constants.Documents.Metadata.ID);
        }

        store(entity, id, metadata);

        return id;
    }

    public void store(Object entity, String id)  {
        store(entity, id, null);
    }

    public void store(Object entity, String id, IMetadataDictionary metadata) {
        try (CleanCloseable check = concurrencyCheck()) {
            verifyValidId(id);

            executeBeforeStore();

            if (metadata == null) {
                metadata = new MetadataAsDictionary();
            }

            if (!metadata.containsKey(Constants.Documents.Metadata.COLLECTION)) {
                String collection = _requestExecutor.getConventions().getCollectionName(entity);
                if (collection != null) {
                    metadata.put(Constants.Documents.Metadata.COLLECTION, collection);
                }
            }

            if (!metadata.containsKey(Constants.Documents.Metadata.RAVEN_JAVA_TYPE)) {
                String javaType = _requestExecutor.getConventions().getJavaClassName(entity.getClass());
                if (javaType != null) {
                    metadata.put(Constants.Documents.Metadata.RAVEN_JAVA_TYPE, javaType);
                }
            }

            endPreviousCommandIfNeeded();

            writeToStream(entity, id, metadata, CommandType.PUT);
        } finally {
            _concurrentCheck.set(0);
        }
    }

    private void writeToStream(Object entity, String id, IMetadataDictionary metadata, CommandType type) {
        try {
            if (!_first) {
                writeComma();
            }

            _first = false;
            _inProgressCommand = CommandType.NONE;

            _writer.write("{\"Id\":\"");
            writeString(id);
            _writer.write("\",\"Type\":\"");
            writeString("PUT");
            _writer.write("\",\"Document\":");

            _writer.flush();

            DocumentInfo documentInfo = new DocumentInfo();
            documentInfo.setMetadataInstance(metadata);
            ObjectNode json = EntityToJson.convertEntityToJson(entity, _conventions, documentInfo, true);

            try (JsonGenerator generator =
                         objectMapper.getFactory().createGenerator(_writer.getWriter())) {
                generator.configure(JsonGenerator.Feature.AUTO_CLOSE_TARGET, false);

                generator.writeTree(json);
            }

            _writer.write("}");
            flushIfNeeded(false);
        } catch (Exception e) {
            handleErrors(id, e);
        }
    }

    private void handleErrors(String documentId, Exception e) {
        if (e instanceof BulkInsertClientException) {
            throw (BulkInsertClientException) e;
        }
        BulkInsertAbortedException error = null;
        try {
            error = getExceptionFromOperation();
        } catch (Exception ignored) {
            // server is probably down, will propagate the original exception
        }

        if (error != null) {
            throw error;
        }

        throwOnUnavailableStream(documentId, e);
    }

    private CleanCloseable concurrencyCheck() {
        if (!_concurrentCheck.compareAndSet(0, 1)) {
            throw new BulkInsertInvalidOperationException("Bulk Insert store methods cannot be executed concurrently.");
        }

        try {
            _streamLock.acquire();
        } catch (InterruptedException e) {
            throw new IllegalStateException("Unable to acquire lock");
        }
        return new ReleaseStream(this);
    }

    private void endPreviousCommandIfNeeded() {
        if (_inProgressCommand == CommandType.COUNTERS) {
            _countersOperation.endPreviousCommandIfNeeded();
        } else if (_inProgressCommand == CommandType.TIME_SERIES) {
            TimeSeriesBulkInsert.throwAlreadyRunningTimeSeries();
        }
    }

    private void writeString(String input) throws IOException {
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if ('"' == c) {
                if (i == 0 || input.charAt(i - 1) != '\\') {
                    _writer.write("\\");
                }
            }
            _writer.write(c);
        }
    }

    private void writeComma() throws IOException {
        _writer.write(",");
    }

    private static void verifyValidId(String id) {
        if (StringUtils.isEmpty(id)) {
            throw new BulkInsertInvalidOperationException("Document id must have a non empty value");
        }

        if (id.endsWith("|")) {
            throw new UnsupportedOperationException("Document ids cannot end with '|', but was called with " + id);
        }
    }

    protected BulkInsertAbortedException getExceptionFromOperation() {
        GetOperationStateOperation.GetOperationStateCommand stateRequest =
                new GetOperationStateOperation.GetOperationStateCommand(_operationId, _nodeTag);
        _requestExecutor.execute(stateRequest);

        if (!"Faulted".equals(stateRequest.getResult().get("Status").asText())) {
            return null;
        }

        JsonNode result = stateRequest.getResult().get("Result");

        if (result.get("$type").asText().startsWith("Raven.Client.Documents.Operations.OperationExceptionResult")) {
            return new BulkInsertAbortedException(result.get("Error").asText());
        }

        return null;
    }

    private BulkInsertWriter _writer;

    protected void ensureStream() {
        try {
            BulkInsertCommand bulkCommand = new BulkInsertCommand(_operationId, _requestExecutor.getConventions().getHttpCompressionAlgorithm(), compressionLevel, _writer.streamExposer, _nodeTag, _options.isSkipOverwriteIfUnchanged());

            _bulkInsertExecuteTask = CompletableFuture.supplyAsync(() -> {
                _requestExecutor.execute(bulkCommand);
                return null;
            }, _executorService);

            // we handle compression
            _writer.ensureStream();
        } catch (Exception e) {
            throw new RavenException("Unable to open bulk insert stream ", e);
        }
    }

    private void throwOnUnavailableStream(String id, Exception innerEx) {
        _writer.streamExposer.errorOnProcessingRequest(new BulkInsertAbortedException("Write to stream failed at document with id " + id, innerEx));

        try {
            _bulkInsertExecuteTask.get();
        } catch (Exception e) {
            throw ExceptionsUtils.unwrapException(e);
        }
    }

    public void abort() {
        if (_operationId == -1) {
            return; // nothing was done, nothing to kill
        }

        waitForId();

        try {
            _requestExecutor.execute(new KillOperationCommand(_operationId, _nodeTag));
        } catch (RavenException e) {
            throw new BulkInsertAbortedException("Unable to kill ths bulk insert operation, because it was not found on the server.");
        }
    }

    @Override
    public void close() {
        try {
            if (_writer.streamExposer.isDone()) {
                return;
            }

            endPreviousCommandIfNeeded();

            Exception flushEx = null;


            try {
                _streamLock.acquire();
                try {
                    _writer.close();
                } finally {
                    // stop heartbeats right after the writer is closed, while still holding the stream lock
                    _timer.close();
                    _streamLock.release();
                }
            } catch (Exception e) {
                flushEx = e;
            }

            if (_operationId == -1) {
                // closing without calling a single store.
                return;
            }

            if (_bulkInsertExecuteTask != null) {
                try {
                    _bulkInsertExecuteTask.get();
                } catch (Exception e) {
                    throwBulkInsertAborted(e, flushEx);
                }
            }

            if (_unsubscribeChanges != null) {
                _unsubscribeChanges.close();
            }
        } finally {
            if (_timer != null) {
                _timer.close();
            }
        }
    }

    private final DocumentConventions _conventions;

    private final IDocumentStore _store;

    private String getId(Object entity) {
        Reference<String> idRef = new Reference<>();
        if (_generateEntityIdOnTheClient.tryGetIdFromInstance(entity, idRef)) {
            return idRef.value;
        }

        idRef.value = _generateEntityIdOnTheClient.generateDocumentKeyForStorage(entity);

        _generateEntityIdOnTheClient.trySetIdentity(entity, idRef.value); // set id property if it was null
        return idRef.value;
    }

    public AttachmentsBulkInsert attachmentsFor(String id) {
        if (StringUtils.isEmpty(id)) {
            throw new IllegalArgumentException("Document id cannot be null or empty");
        }

        return new AttachmentsBulkInsert(this, id);
    }

    public <TValues> TypedTimeSeriesBulkInsert<TValues> timeSeriesFor(Class<TValues> clazz, String id) {
        return timeSeriesFor(clazz, id, null);
    }

    public <TValues> TypedTimeSeriesBulkInsert<TValues> timeSeriesFor(Class<TValues> clazz, String id, String name) {
        if (StringUtils.isEmpty(id)) {
            throw new IllegalArgumentException("Document id cannot be null or empty");
        }

        String tsName = name;
        if (tsName == null) {
            tsName = TimeSeriesOperations.getTimeSeriesName(clazz, _conventions);
        }

        validateTimeSeriesName(tsName);

        return new TypedTimeSeriesBulkInsert<>(this, clazz, id, tsName);
    }

    public CountersBulkInsert countersFor(String id) {
        if (StringUtils.isEmpty(id)) {
            throw new IllegalArgumentException("Document id cannot be null or empty");
        }

        return new CountersBulkInsert(this, id);
    }

    public TimeSeriesBulkInsert timeSeriesFor(String id, String name) {
        if (StringUtils.isEmpty(id)) {
            throw new IllegalArgumentException("Document id cannot be null or empty");
        }

        validateTimeSeriesName(name);

        return new TimeSeriesBulkInsert(this, id, name);
    }

    private static void validateTimeSeriesName(String name) {
        if (StringUtils.isEmpty(name)) {
            throw new IllegalArgumentException("Time series name cannot be null or empty");
        }
        if (StringUtils.startsWithIgnoreCase(name, Constants.Headers.INCREMENTAL_TIME_SERIES_PREFIX) && !name.contains("@")) {
            throw new IllegalArgumentException("Time Series name cannot start with " + Constants.Headers.INCREMENTAL_TIME_SERIES_PREFIX + " prefix");
        }
    }

    public static class CountersBulkInsert {
        private final BulkInsertOperation _operation;
        private final String _id;

        public CountersBulkInsert(BulkInsertOperation operation, String id) {
            _operation = operation;
            _id = id;
        }

        public void increment(String name) {
            increment(name, 1L);
        }

        public void increment(String name, long delta) {
            _operation._countersOperation.increment(_id, name, delta);
        }
    }


    private void flushIfNeeded(boolean force) throws IOException, ExecutionException, InterruptedException {
        force = force || isHeartbeatIntervalExceeded();
        _writer.flushIfNeeded(force);
    }

    private boolean isHeartbeatIntervalExceeded() {
        return System.currentTimeMillis() - _writer.getLastFlushToStream().getTime() >= _heartbeatCheckInterval.toMillis();
    }

    private static class CountersBulkInsertOperation {
        private final BulkInsertOperation _operation;
        private String _id;
        private boolean _first = true;
        private static final int MAX_COUNTERS_IN_BATCH = 1024;
        private int _countersInBatch = 0;

        public CountersBulkInsertOperation(BulkInsertOperation bulkInsertOperation) {
            _operation = bulkInsertOperation;
        }

        public void increment(String id, String name) {
            increment(id, name, 1L);
        }

        public void increment(String id, String name, long delta) {
            try (CleanCloseable check = _operation.concurrencyCheck()) {
                try {
                    _operation.executeBeforeStore();

                    if (_operation._inProgressCommand == CommandType.TIME_SERIES) {
                        TimeSeriesBulkInsert.throwAlreadyRunningTimeSeries();
                    }

                    boolean isFirst = _id == null;

                    if (isFirst || !_id.equalsIgnoreCase(id)) {
                        if (!isFirst) {
                            //we need to end the command for the previous document id
                            _operation._writer.write("]}},");
                        } else if (!_operation._first) {
                            _operation.writeComma();
                        }

                        _operation._first = false;

                        _id = id;
                        _operation._inProgressCommand = CommandType.COUNTERS;

                        writePrefixForNewCommand();
                    }

                    if (_countersInBatch >= MAX_COUNTERS_IN_BATCH) {
                        _operation._writer.write("]}},");

                        writePrefixForNewCommand();
                    }

                    _countersInBatch++;

                    if (!_first) {
                        _operation.writeComma();
                    }

                    _first = false;

                    _operation._writer.write("{\"Type\":\"Increment\",\"CounterName\":\"");
                    _operation.writeString(name);
                    _operation._writer.write("\",\"Delta\":");
                    _operation._writer.write(String.valueOf(delta));
                    _operation._writer.write("}");

                    _operation.flushIfNeeded(false);
                } catch (Exception e) {
                    _operation.handleErrors(_id, e);
                }
            }
        }

        public void endPreviousCommandIfNeeded() {
            if (_id == null) {
                return;
            }

            try {
                _operation._writer.write("]}}");
                _id = null;
            } catch (IOException e) {
                throw new RavenException("Unable to write to stream", e);
            }
        }

        private void writePrefixForNewCommand() throws IOException {
            _first = true;
            _countersInBatch = 0;

            _operation._writer.write("{\"Id\":\"");
            _operation.writeString(_id);
            _operation._writer.write("\",\"Type\":\"Counters\",\"Counters\":{\"DocumentId\":\"");
            _operation.writeString(_id);
            _operation._writer.write("\",\"Operations\":[");
        }
    }

    public static abstract class TimeSeriesBulkInsertBase implements Closeable {
        private final BulkInsertOperation _operation;
        private final String _id;
        private final String _name;
        private boolean _first = true;
        private int _timeSeriesInBatch = 0;

        protected TimeSeriesBulkInsertBase(BulkInsertOperation operation, String id, String name) {
            operation.endPreviousCommandIfNeeded();

            _operation = operation;
            _id = id;
            _name = name;

            _operation._inProgressCommand = CommandType.TIME_SERIES;
        }

        protected void appendInternal(Date timestamp, Collection<Double> values, String tag) {
            try (CleanCloseable check = _operation.concurrencyCheck()) {
                try {
                    _operation.executeBeforeStore();

                    if (_first) {
                        if (!_operation._first) {
                            _operation.writeComma();
                        }

                        writePrefixForNewCommand();
                    } else if (_timeSeriesInBatch >= _operation._timeSeriesBatchSize) {
                        _operation._writer.write("]}},");
                        writePrefixForNewCommand();
                    }

                    _timeSeriesInBatch++;

                    if (!_first) {
                        _operation.writeComma();
                    }

                    _first = false;

                    _operation._writer.write("[");

                    _operation._writer.write(String.valueOf(timestamp.getTime()));
                    _operation.writeComma();

                    _operation._writer.write(String.valueOf(values.size()));
                    _operation.writeComma();

                    boolean firstValue = true;

                    for (Double value : values) {
                        if (!firstValue) {
                            _operation.writeComma();
                        }

                        firstValue = false;
                        _operation._writer.write(String.valueOf(value));
                    }

                    if (tag != null) {
                        _operation._writer.write(",\"");
                        _operation.writeString(tag);
                        _operation._writer.write("\"");
                    }

                    _operation._writer.write("]");

                    _operation.flushIfNeeded(false);
                } catch (Exception e) {
                    _operation.handleErrors(_id, e);
                }
            }
        }

        private void writePrefixForNewCommand() throws IOException {
            _first = true;
            _timeSeriesInBatch = 0;

            _operation._writer.write("{\"Id\":\"");
            _operation.writeString(_id);
            _operation._writer.write("\",\"Type\":\"TimeSeriesBulkInsert\",\"TimeSeries\":{\"Name\":\"");
            _operation.writeString(_name);
            _operation._writer.write("\",\"TimeFormat\":\"UnixTimeInMs\",\"Appends\":[");
        }

        static void throwAlreadyRunningTimeSeries() {
            throw new BulkInsertInvalidOperationException("There is an already running time series operation, did you forget to close it?");
        }

        @Override
        public void close() throws IOException {
            _operation._inProgressCommand = CommandType.NONE;

            if (!_first) {
                _operation._writer.write("]}}");
            }
        }
    }

    public static class TimeSeriesBulkInsert extends TimeSeriesBulkInsertBase {
        public TimeSeriesBulkInsert(BulkInsertOperation operation, String id, String name) {
            super(operation, id, name);
        }

        public void append(Date timestamp, double value) {
            append(timestamp, value, null);
        }

        public void append(Date timestamp, double value, String tag) {
            appendInternal(timestamp, Collections.singletonList(value), tag);
        }

        public void append(Date timestamp, double[] values) {
            append(timestamp, values, null);
        }

        public void append(Date timestamp, double[] values, String tag) {
            appendInternal(timestamp, DoubleStream.of(values).boxed().collect(Collectors.toList()), tag);
        }

        public void append(Date timestamp, Collection<Double> values) {
            append(timestamp, values, null);
        }

        public void append(Date timestamp, Collection<Double> values, String tag) {
            appendInternal(timestamp, values, tag);
        }
    }

    public static class TypedTimeSeriesBulkInsert<T> extends TimeSeriesBulkInsertBase {

        private final Class<T> clazz;

        public TypedTimeSeriesBulkInsert(BulkInsertOperation operation, Class<T> clazz, String id, String name) {
            super(operation, id, name);

            this.clazz = clazz;
        }

        public void append(Date timestamp, T value) {
            append(timestamp, value, null);
        }

        public void append(Date timestamp, T value, String tag) {
            double[] values = TimeSeriesValuesHelper.getValues(clazz, value);
            appendInternal(timestamp, DoubleStream.of(values).boxed().collect(Collectors.toList()), tag);
        }

        public void append(TypedTimeSeriesEntry<T> entry) {
            append(entry.getTimestamp(), entry.getValue(), entry.getTag());
        }
    }

    /**
     * Provides a convenient API for bulk inserting attachments for a specific document.
     * This type is returned by {@link BulkInsertOperation#attachmentsFor(String)} and exposes
     * methods for efficiently storing attachments as part of a bulk insert operation.
     * Attachments are streamed directly to the server for optimal performance.
     */
    public static class AttachmentsBulkInsert {
        private final BulkInsertOperation _operation;
        private final String _id;

        /**
         * Initializes a new instance of the AttachmentsBulkInsert helper.
         *
         * @param operation the parent bulk insert operation
         * @param id the document ID to which attachments will be added
         */
        public AttachmentsBulkInsert(BulkInsertOperation operation, String id) {
            _operation = operation;
            _id = id;
        }

        /**
         * Stores an attachment synchronously for the associated document.
         *
         * @param name the name of the attachment
         * @param bytes the bytes array containing the attachment data;
         * <p>The stream must support seeking and length queries. Its position will be reset to the beginning
         * before uploading. The stream is not closed by this method.</p>
         */
        public void store(String name, byte[] bytes) {
            store(name, bytes, null);
        }

        /**
         * Stores an attachment synchronously for the associated document.
         *
         * @param name the name of the attachment
         * @param bytes the bytes array containing the attachment data
         * @param contentType optional MIME content type of the attachment (e.g., "image/jpeg", "application/pdf")
         *
         * <p>The stream must support seeking and length queries. Its position will be reset to the beginning
         * before uploading. The stream is not closed by this method.</p>
         */
        public void store(String name, byte[] bytes, String contentType) {
            this.store(name, bytes, contentType, null);
        }

        /**
         * Stores an attachment synchronously with advanced parameters for the associated document.
         * Use this overload when you need to specify remote attachment parameters for cloud
         * storage (Amazon S3 or Azure Blob Storage) via
         * {@link StoreAttachmentParameters#getRemoteParameters()}.
         * @param name the name of the attachment
         * @param bytes the bytes array containing the attachment data
         * @param contentType optional MIME content type of the attachment (e.g., "image/jpeg", "application/pdf")
         * @param remoteParameters the remote attachments parameters object
         * @throws IllegalArgumentException
         *         Thrown when the stream in {@code parameters} is not seekable or does not have
         *         a known length.
         *
         * @throws BulkInsertAbortedException
         *         Thrown when the bulk insert operation is aborted due to server errors.
         */
        public void store(String name, byte[] bytes, String contentType, RemoteAttachmentParameters remoteParameters) {
           _operation.getAttachmentsOperation().store(_id, name, bytes, contentType, remoteParameters);
        }

        /**
         * Stores an attachment synchronously with advanced parameters for the associated document.
         * Use this overload when you need to specify remote attachment parameters for cloud
         * storage (Amazon S3 or Azure Blob Storage) via
         * {@link StoreAttachmentParameters#getRemoteParameters()}.
         * <p>The stream is read to its end and is not closed by this method.</p>
         * @param parameters the attachment parameters (name, stream, content type and optional remote parameters)
         * @throws BulkInsertAbortedException
         *         Thrown when the bulk insert operation is aborted due to server errors.
         */
        public void store(StoreAttachmentParameters parameters) {
            _operation.getAttachmentsOperation().store(_id, parameters);
        }
    }

    private static class AttachmentsBulkInsertOperation {
        private final BulkInsertOperation _operation;

        public AttachmentsBulkInsertOperation(BulkInsertOperation operation) {
            _operation = operation;
        }

        public void store(String id, String name, byte[] bytes, String contentType){
            this.store(id, name, bytes, contentType, null);
        }

        public void store(String id, String name, byte[] bytes, String contentType, RemoteAttachmentParameters remoteParameters) {
            store(id, name, contentType, remoteParameters, () -> bytes);
        }

        public void store(String id, StoreAttachmentParameters parameters) {
            InputStream stream = parameters.getStream();
            PutAttachmentCommandHelper.tryValidateStream(stream, null);

            store(id, parameters.getName(), parameters.getContentType(), parameters.getRemoteParameters(), () -> {
                PutAttachmentCommandHelper.prepareStream(stream);
                // InputStream has no Length - the content is buffered to write ContentLength before the data
                return IOUtils.toByteArray(stream);
            });
        }

        private void store(String id, String name, String contentType, RemoteAttachmentParameters remoteParameters, ThrowingSupplier<byte[]> bytesSupplier) {
            try (CleanCloseable check = _operation.concurrencyCheck()) {
                try {
                    _operation.endPreviousCommandIfNeeded();

                    _operation.executeBeforeStore();

                    byte[] bytes = bytesSupplier.get();

                    if (!_operation._first) {
                        _operation.writeComma();
                    }

                    _operation._writer.write("{\"Id\":\"");
                    _operation.writeString(id);
                    _operation._writer.write("\",\"Type\":\"AttachmentPUT\",\"Name\":\"");
                    _operation.writeString(name);

                    if (contentType != null) {
                        _operation._writer.write("\",\"ContentType\":\"");
                        _operation.writeString(contentType);
                    }

                    _operation._writer.write("\",\"ContentLength\":");
                    _operation._writer.write(String.valueOf(bytes.length));

                    if (remoteParameters != null) {
                        _operation._writer.write(",\"RemoteParameters\":");
                        _operation._writer.flush();

                        String json = JsonExtensions.getDefaultMapper().writeValueAsString(remoteParameters);
                        _operation._writer.write(json);
                    }

                    _operation._writer.write("}");
                    _operation.flushIfNeeded(false);

                    _operation._writer.write(bytes);
                    _operation.flushIfNeeded(false);
                } catch (Exception e) {
                    _operation.handleErrors(id, e);
                }
            }
        }
    }

    private static class ReleaseStream implements CleanCloseable {
        private final BulkInsertOperation _bulkInsertOperation;

        public ReleaseStream(BulkInsertOperation bulkInsertOperation) {
            _bulkInsertOperation = bulkInsertOperation;
        }

        @Override
        public void close() {
            _bulkInsertOperation._streamLock.release();
            _bulkInsertOperation._concurrentCheck.compareAndSet(1, 0);
        }
    }
}
