package net.ravendb.client.documents.operations.indexes;

import net.ravendb.client.documents.conventions.DocumentConventions;
import net.ravendb.client.documents.indexes.IndexResetMode;
import net.ravendb.client.documents.operations.IVoidMaintenanceOperation;
import net.ravendb.client.http.ServerNode;
import net.ravendb.client.http.VoidRavenCommand;
import net.ravendb.client.primitives.HttpReset;
import net.ravendb.client.primitives.SharpEnum;
import net.ravendb.client.util.UrlUtils;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;

public class ResetIndexOperation implements IVoidMaintenanceOperation {

    private final String _indexName;
    private final IndexResetMode _indexResetMode;

    /**
     * @param indexName The name of the index to be reset.
     */
    public ResetIndexOperation(String indexName) {
        if (indexName == null) {
            throw new IllegalArgumentException("Index name cannot be null");
        }

        _indexName = indexName;
        _indexResetMode = null;
    }

    /**
     * @param indexName The name of the index to be reset.
     * @param indexResetMode The mode to use when resetting the index. Valid values are IN_PLACE and SIDE_BY_SIDE.
     */
    public ResetIndexOperation(String indexName, IndexResetMode indexResetMode) {
        if (indexName == null) {
            throw new IllegalArgumentException("Index name cannot be null");
        }

        // C# parameter is a non-nullable IndexResetMode
        if (indexResetMode == null) {
            throw new IllegalArgumentException("IndexResetMode cannot be null");
        }

        _indexName = indexName;
        _indexResetMode = indexResetMode;
    }

    public VoidRavenCommand getCommand(DocumentConventions conventions) {
        return new ResetIndexCommand(_indexName, _indexResetMode);
    }

    private static class ResetIndexCommand extends VoidRavenCommand {
        private final String _indexName;
        private final IndexResetMode _indexResetMode;

        public ResetIndexCommand(String indexName, IndexResetMode indexResetMode) {
            if (indexName == null) {
                throw new IllegalArgumentException("Index name cannot be null");
            }

            _indexName = indexName;
            _indexResetMode = indexResetMode;
        }

        @Override
        public HttpUriRequestBase createRequest(ServerNode node) {
            String url = node.getUrl() + "/databases/" + node.getDatabase() + "/indexes?name=" + UrlUtils.escapeDataString(_indexName);

            if (_indexResetMode != null) {
                url += "&mode=" + SharpEnum.value(_indexResetMode);
            }

            return new HttpReset(url);
        }
    }

}
