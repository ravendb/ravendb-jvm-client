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

/**
 * Rebuilds an index using the ResetIndexOperation. This operation removes all existing indexed data and re-indexes all items matched by the index definition.
 * <p>
 * <strong>Indexes scope:</strong> Both static and auto indexes can be reset.
 * <p>
 * <strong>Nodes scope:</strong>
 * <ul>
 *     <li>When resetting an index from the client, the index is reset only on the preferred node, not across all database-group nodes.</li>
 *     <li>When resetting an index from the Studio indexes list view, the index is reset on the local node where the browser is opened, even if it is not the preferred node.</li>
 * </ul>
 * If the index is disabled or paused, resetting will return it to the normal running state on the local node where the action was performed.
 */
public class ResetIndexOperation implements IVoidMaintenanceOperation {

    private final String _indexName;
    private final IndexResetMode _indexResetMode;

    /**
     * @param indexName The name of the index to be reset.
     */
    public ResetIndexOperation(String indexName) {
        this(indexName, null);
    }

    /**
     * @param indexName The name of the index to be reset.
     * @param indexResetMode The mode to use when resetting the index. Valid values are IN_PLACE and SIDE_BY_SIDE.
     */
    public ResetIndexOperation(String indexName, IndexResetMode indexResetMode) {
        if (indexName == null) {
            throw new IllegalArgumentException("Index name cannot be null");
        }

        _indexName = indexName;
        _indexResetMode = indexResetMode;
    }

    public VoidRavenCommand getCommand(DocumentConventions conventions) {
        return new ResetIndexOperation.ResetIndexCommand(_indexName, _indexResetMode);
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
