package net.ravendb.client.documents.operations.etl.queue;

import java.util.Map;
import java.util.TreeMap;

public class KafkaConnectionSettings {

    private String bootstrapServers;

    private Map<String, String> connectionOptions;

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

    /**
     * Sets the Kafka client options. Keys are case-insensitive: the map is copied into a case-insensitive map.
     *
     * @param connectionOptions Kafka client options
     */
    public void setConnectionOptions(Map<String, String> connectionOptions) {
        if (connectionOptions == null) {
            this.connectionOptions = null;
            return;
        }

        Map<String, String> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        map.putAll(connectionOptions);
        this.connectionOptions = map;
    }

    public boolean isUseRavenCertificate() {
        return useRavenCertificate;
    }

    public void setUseRavenCertificate(boolean useRavenCertificate) {
        this.useRavenCertificate = useRavenCertificate;
    }
}
