package net.ravendb.client.documents.conventions;

import net.ravendb.client.documents.session.IMetadataDictionary;

import java.io.IOException;
import java.io.Writer;

@FunctionalInterface
public interface BulkInsertEntitySerializer {

    /**
     * Writes the whole document, including its {@code @metadata}, as a JSON object.
     * @param entity entity to serialize
     * @param metadata metadata of the document
     * @param writer writer of the bulk insert stream, closing it does not close the stream
     * @return true if the document was written, false if nothing was written and the default serialization should be used
     * @throws IOException when writing fails
     */
    boolean trySerialize(Object entity, IMetadataDictionary metadata, Writer writer) throws IOException;
}
