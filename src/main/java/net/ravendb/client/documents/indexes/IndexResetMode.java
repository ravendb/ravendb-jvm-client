package net.ravendb.client.documents.indexes;

import net.ravendb.client.primitives.UseSharpEnum;

/**
 * The mode used when resetting an index.
 * <ul>
 *     <li>IN_PLACE - Resets the index in place, replacing the existing index with the newly rebuilt one.</li>
 *     <li>SIDE_BY_SIDE - Resets the index in a side-by-side manner, allowing the new index to be built alongside the existing one.</li>
 * </ul>
 */
@UseSharpEnum
public enum IndexResetMode {
    /**
     * Resets the index in place, replacing the existing index with the newly rebuilt one.
     */
    IN_PLACE,

    /**
     * Resets the index in a side-by-side manner, allowing the new index to be built alongside the existing one.
     */
    SIDE_BY_SIDE
}
