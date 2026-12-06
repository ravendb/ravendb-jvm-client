package net.ravendb.client.exceptions.database;

import net.ravendb.client.exceptions.RavenException;

/**
 * Thrown when a backup is started while another backup of the same task is already running.
 */
public class BackupAlreadyRunningException extends RavenException {

    private long operationId;
    private String nodeTag;

    public BackupAlreadyRunningException() {
    }

    public BackupAlreadyRunningException(String message) {
        super(message);
    }

    public BackupAlreadyRunningException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @return Id of the operation of the backup that is already running
     */
    public long getOperationId() {
        return operationId;
    }

    /**
     * @param operationId Id of the operation of the backup that is already running
     */
    public void setOperationId(long operationId) {
        this.operationId = operationId;
    }

    /**
     * @return Tag of the node that runs the backup
     */
    public String getNodeTag() {
        return nodeTag;
    }

    /**
     * @param nodeTag Tag of the node that runs the backup
     */
    public void setNodeTag(String nodeTag) {
        this.nodeTag = nodeTag;
    }
}
