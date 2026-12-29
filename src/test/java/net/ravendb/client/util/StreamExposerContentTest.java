package net.ravendb.client.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

public class StreamExposerContentTest {

    @Test
    public void writeToShouldFlushTheRequestStreamBeforeExposingIt() throws Exception {
        AtomicBoolean flushed = new AtomicBoolean();
        OutputStream requestStream = new ByteArrayOutputStream() {
            @Override
            public void flush() {
                flushed.set(true);
            }
        };

        StreamExposerContent content = new StreamExposerContent();
        CompletableFuture<Void> writeTo = CompletableFuture.runAsync(() -> {
            try {
                content.writeTo(requestStream);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        try {
            OutputStream exposed = content.outputStream.get(30, TimeUnit.SECONDS);
            assertThat(exposed)
                    .isSameAs(requestStream);
            assertThat(flushed.get())
                    .isTrue();
        } finally {
            content.complete();
            writeTo.get(30, TimeUnit.SECONDS);
        }
    }
}
