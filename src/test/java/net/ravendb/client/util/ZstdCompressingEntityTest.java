package net.ravendb.client.util;

import com.github.luben.zstd.ZstdInputStream;
import net.ravendb.client.documents.operations.backups.CompressionLevel;
import org.apache.commons.io.IOUtils;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public class ZstdCompressingEntityTest {

    @Test
    public void compressionLevelShouldBeApplied() throws Exception {
        byte[] data = GzipSyncFlushCompressingEntityTest.sampleData();

        byte[] fastest = compress(data, CompressionLevel.FASTEST);
        byte[] optimal = compress(data, CompressionLevel.OPTIMAL);
        byte[] smallest = compress(data, CompressionLevel.SMALLEST_SIZE);

        assertThat(optimal)
                .isEqualTo(compress(new ZstdCompressingEntity(new ByteArrayEntity(data, ContentType.APPLICATION_JSON))));
        assertThat(fastest.length)
                .isGreaterThan(optimal.length);
        assertThat(optimal.length)
                .isGreaterThan(smallest.length);

        for (byte[] compressed : new byte[][] { fastest, optimal, smallest }) {
            try (ZstdInputStream zstd = new ZstdInputStream(new ByteArrayInputStream(compressed))) {
                assertThat(IOUtils.toByteArray(zstd))
                        .isEqualTo(data);
            }
        }
    }

    private static byte[] compress(byte[] data, CompressionLevel level) throws IOException {
        return compress(new ZstdCompressingEntity(new ByteArrayEntity(data, ContentType.APPLICATION_JSON), level));
    }

    private static byte[] compress(ZstdCompressingEntity entity) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        entity.writeTo(out);
        return out.toByteArray();
    }
}
