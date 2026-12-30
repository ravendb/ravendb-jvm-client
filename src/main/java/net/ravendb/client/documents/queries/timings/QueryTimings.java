package net.ravendb.client.documents.queries.timings;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.documents.queries.QueryResult;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.extensions.JsonExtensions;

import java.util.Map;
import java.util.TreeMap;

public class QueryTimings {

    private long durationInMs;
    private Map<String, QueryTimings> timings;
    private ObjectNode queryPlan;
    private QueryInspectionNode queryPlanNode;

    public long getDurationInMs() {
        return durationInMs;
    }

    public void setDurationInMs(long durationInMs) {
        this.durationInMs = durationInMs;
    }

    public Map<String, QueryTimings> getTimings() {
        return timings;
    }

    public void setTimings(Map<String, QueryTimings> timings) {
        this.timings = timings;
    }

    public ObjectNode getQueryPlan() {
        return queryPlan;
    }

    public void setQueryPlan(ObjectNode queryPlan) {
        this.queryPlan = queryPlan;
        this.queryPlanNode = toQueryInspectionNode(queryPlan);
    }

    /**
     * @return query plan returned by the server mapped to {@link QueryInspectionNode}, or null when not available
     */
    @JsonIgnore
    public QueryInspectionNode getQueryPlanNode() {
        return queryPlanNode;
    }

    private static QueryInspectionNode toQueryInspectionNode(ObjectNode queryPlan) {
        if (queryPlan == null) {
            return null;
        }

        try {
            return JsonExtensions.getDefaultMapper().treeToValue(queryPlan, QueryInspectionNode.class);
        } catch (JsonProcessingException e) {
            throw new RavenException("Unable to read query plan from query timings", e);
        }
    }

    public QueryTimings clone() {
        Map<String, QueryTimings> clonedTimings = null;
        if (timings != null) {
            clonedTimings = new TreeMap<>();
            for (Map.Entry<String, QueryTimings> entry : timings.entrySet()) {
                clonedTimings.put(entry.getKey(), entry.getValue().clone());
            }
        }

        QueryTimings cloned = new QueryTimings();
        cloned.setDurationInMs(durationInMs);
        cloned.setTimings(clonedTimings);
        cloned.queryPlan = queryPlan != null ? queryPlan.deepCopy() : null;
        cloned.queryPlanNode = queryPlanNode != null ? queryPlanNode.clone() : null;
        return cloned;
    }

    public void update(QueryResult queryResult) {
        durationInMs = 0;
        timings = null;

        if (queryResult.getTimings() == null) {
            return;
        }

        durationInMs = queryResult.getTimings().getDurationInMs();
        timings = queryResult.getTimings().getTimings();
        queryPlan = queryResult.getTimings().getQueryPlan();
        queryPlanNode = queryResult.getTimings().getQueryPlanNode();
    }
}
