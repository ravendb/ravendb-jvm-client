package net.ravendb.client.documents.queries.timings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Node of the query plan returned by the server (Corax) inside query timings.
 * Exposed by {@link QueryTimings#getQueryPlanNode()}; the raw JSON plan is available via {@link QueryTimings#getQueryPlan()}.
 */
public class QueryInspectionNode {
    private String operation;
    private Map<String, String> parameters;
    private List<QueryInspectionNode> children;

    public QueryInspectionNode() {
        // Deserialization
        // This class mirrors the structure of the Corax QueryInspectionNode for deserialization.
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public Map<String, String> getParameters() {
        return parameters;
    }

    public void setParameters(Map<String, String> parameters) {
        this.parameters = parameters;
    }

    public List<QueryInspectionNode> getChildren() {
        return children;
    }

    public void setChildren(List<QueryInspectionNode> children) {
        this.children = children;
    }

    public QueryInspectionNode clone() {
        QueryInspectionNode cloned = new QueryInspectionNode();
        cloned.setOperation(operation);

        if (parameters != null) {
            cloned.setParameters(new LinkedHashMap<>(parameters));
        }

        if (children != null) {
            List<QueryInspectionNode> clonedChildren = new ArrayList<>(children.size());
            for (QueryInspectionNode child : children) {
                clonedChildren.add(child.clone());
            }
            cloned.setChildren(clonedChildren);
        }

        return cloned;
    }
}
