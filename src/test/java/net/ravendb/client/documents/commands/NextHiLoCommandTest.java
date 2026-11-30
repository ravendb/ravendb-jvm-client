package net.ravendb.client.documents.commands;

import net.ravendb.client.http.ServerNode;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

public class NextHiLoCommandTest {

    @Test
    public void shouldIncludeLastMaxZeroInUrlWhenLastRangeMaxIsZero() throws Exception {
        NextHiLoCommand command = new NextHiLoCommand("users", 0, new Date(), '/', 0);

        String uri = command.createRequest(node()).getUri().toString();

        assertThat(uri).contains("lastMax=0");
    }

    @Test
    public void shouldIncludeLastMaxWhenLastRangeMaxIsPositive() throws Exception {
        NextHiLoCommand command = new NextHiLoCommand("users", 32, new Date(), '/', 1024);

        String uri = command.createRequest(node()).getUri().toString();

        assertThat(uri).contains("lastMax=1024");
    }

    private static ServerNode node() {
        ServerNode node = new ServerNode();
        node.setUrl("http://localhost:8080");
        node.setDatabase("testdb");
        return node;
    }
}
