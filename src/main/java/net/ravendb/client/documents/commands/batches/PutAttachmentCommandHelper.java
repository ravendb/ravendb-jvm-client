package net.ravendb.client.documents.commands.batches;

import net.ravendb.client.documents.attachments.RemoteAttachmentFlags;
import net.ravendb.client.documents.operations.attachments.RemoteAttachmentParameters;

import java.io.IOException;
import java.io.InputStream;

public class PutAttachmentCommandHelper {
    public static void throwStreamWasAlreadyUsed() {
        throw new IllegalStateException("It is forbidden to re-use the same InputStream for more than one attachment. Use a unique InputStream per put attachment command.");
    }

    private static void throwNotReadableStream() {
        throw new IllegalStateException(
                "Cannot put an attachment with a not readable stream. " +
                        "Make sure that the specified stream is readable and was not disposed.");
    }

    /**
     * Mirrors C# PutAttachmentCommandHelper.PrepareStream (stream.Position = 0).
     * InputStream has no position - a stream that supports mark/reset is reset to its mark
     * (the beginning, unless the caller marked it elsewhere). A stream with no mark set is read from its current position.
     * @param stream Attachment stream
     */
    public static void prepareStream(InputStream stream) {
        if (!stream.markSupported()) {
            return;
        }

        try {
            stream.reset();
        } catch (IOException ignored) {
            // no mark was set - nothing to rewind to
        }
    }

    /**
     * Mirrors C# PutAttachmentCommandHelper.TryValidateStream.
     * InputStream cannot report CanSeek/Position, so only the readability (non-null stream) check applies.
     * @param stream Attachment stream
     * @param parameters Remote attachment parameters
     * @return false for a remote storage attachment (no stream is sent), true otherwise
     */
    public static boolean tryValidateStream(InputStream stream, RemoteAttachmentParameters parameters) {
        if (parameters != null && parameters.getFlags() == RemoteAttachmentFlags.REMOTE) {
            return false;
        }

        if (stream == null) {
            throwNotReadableStream();
        }

        return true;
    }
}
