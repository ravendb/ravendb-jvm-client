package net.ravendb.client.documents.operations.etl.queue;

import com.fasterxml.jackson.annotation.JsonMerge;

import java.util.Map;
import java.util.TreeMap;

public class KafkaConnectionSettings {

    private String bootstrapServers;

    private Map<String, String> connectionOptions = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    private boolean useRavenCertificate;

    public String getBootstrapServers() {
        return bootstrapServers;
    }

    public void setBootstrapServers(String bootstrapServers) {
        this.bootstrapServers = bootstrapServers;
    }

    public Map<String, String> getConnectionOptions() {
        return connectionOptions;
    }

    @JsonMerge
    public void setConnectionOptions(Map<String, String> connectionOptions) {
        this.connectionOptions = connectionOptions;
    }

    public boolean isUseRavenCertificate() {
        return useRavenCertificate;
    }

    public void setUseRavenCertificate(boolean useRavenCertificate) {
        this.useRavenCertificate = useRavenCertificate;
    }
}
