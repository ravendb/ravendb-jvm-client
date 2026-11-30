package net.ravendb.client.documents.session;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.primitives.Reference;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class IncludesUtil {

    private static final Pattern INCLUDE_PREFIX_REGEX = Pattern.compile("(\\([^)]+\\))$", Pattern.CASE_INSENSITIVE);
    private static final Pattern INCLUDE_SUFFIX_REGEX = Pattern.compile("(\\[[{0}/][^\\]]+\\])$", Pattern.CASE_INSENSITIVE);

    private static final String COLLECTION_SEPARATOR = "[].";

    private static class IncludePath {
        public String path;
        public String addition;
    }

    private static IncludePath getIncludePath(String include, Reference<Boolean> isPrefix) {
        isPrefix.value = false;
        IncludePath result = new IncludePath();
        result.path = include;

        Matcher match = null;
        Matcher matchPrefix = INCLUDE_PREFIX_REGEX.matcher(include);
        if (matchPrefix.find()) {
            match = matchPrefix;
            isPrefix.value = true;
        } else {
            Matcher matchSuffix = INCLUDE_SUFFIX_REGEX.matcher(include);
            if (matchSuffix.find()) {
                match = matchSuffix;
            }
        }

        if (match != null) {
            result.addition = match.group(1);
            result.path = result.path.replace(result.addition, "");
            result.addition = result.addition.substring(1, result.addition.length() - 1);
        }

        return result;
    }

    public static void include(ObjectNode document, String include, Consumer<String> loadId) {
        if (StringUtils.isEmpty(include) || document == null) {
            return;
        }

        Reference<Boolean> isPrefixRef = new Reference<>();
        IncludePath path = getIncludePath(include, isPrefixRef);
        boolean isPrefix = isPrefixRef.value;

        for (JsonNode token : selectTokenWithRavenSyntaxReturningFlatStructure(document, path.path)) {
            executeInternal(token, path.addition, (value, addition) -> {
                value = addition != null
                        ? (isPrefix ? addition + value : addition.replace("{0}", value))
                        : value;

                loadId.accept(value);
            });
        }
    }

    private static void executeInternal(JsonNode token, String addition, BiConsumer<String, String> loadId) {
        if (token == null || token.isNull()) {
            return; // nothing to do
        }

        if (token.isArray()) {
            // mirrors C# IncludesUtil.ExecuteInternal, which recurses with the array index (an int),
            // not the item, so elements of a top-level array token never resolve to an id
            return;
        }

        if (token.isTextual()) {
            String value = token.asText();

            // we need to check on both of them, with id & without id
            // because people will do products/1 and details/products/1 and want to be able
            // to include on that
            loadId.accept(value, addition);

            if (addition != null) {
                loadId.accept(value, null);
            }
        } else if (token.isIntegralNumber()) {
            loadId.accept(token.asText(), addition);
        }

        // here we ignore everything else
        // if it ain't a string or array, it is invalid
        // as an id
    }

    private static List<JsonNode> selectTokenWithRavenSyntaxReturningFlatStructure(JsonNode self, String path) {
        List<JsonNode> results = new ArrayList<>();
        selectTokenWithRavenSyntaxReturningFlatStructure(self, path, results);
        return results;
    }

    private static void selectTokenWithRavenSyntaxReturningFlatStructure(JsonNode self, String path, List<JsonNode> results) {
        String[] pathParts = Arrays.stream(path.split(Pattern.quote(COLLECTION_SEPARATOR)))
                .filter(x -> !x.isEmpty())
                .toArray(String[]::new);

        JsonNode result = evaluatePath(self, pathParts[0]);

        if (pathParts.length == 1) {
            results.add(result);
            return;
        }

        String nestedPath = String.join(COLLECTION_SEPARATOR, Arrays.copyOfRange(pathParts, 1, pathParts.length));

        if (result == null || result.isNull()) {
            return;
        }

        if (result.isObject()) {
            Iterator<JsonNode> values = result.elements();
            while (values.hasNext()) {
                JsonNode value = values.next();
                if (value.isContainerNode()) {
                    selectTokenWithRavenSyntaxReturningFlatStructure(value, nestedPath, results);
                } else {
                    results.add(value);
                }
            }
        } else if (result.isArray()) {
            for (JsonNode item : result) {
                if (item.isContainerNode()) {
                    selectTokenWithRavenSyntaxReturningFlatStructure(item, nestedPath, results);
                } else {
                    results.add(item);
                }
            }
        } else {
            throw new IllegalArgumentException("Illegal path ('" + path + "'), cannot understand how to get tokens from: " + result);
        }
    }

    // port of C# BlittablePath: '.' separated members, numeric '[n]' / '(n)' indexers and '\' escapes
    private static JsonNode evaluatePath(JsonNode root, String expression) {
        JsonNode current = root;

        for (Object part : parsePath(expression)) {
            if (part instanceof String) {
                if (current instanceof ObjectNode) {
                    current = current.get((String) part);
                    if (current == null || current.isNull()) {
                        return null;
                    }
                } else {
                    // C# resolves Count/Length on arrays to an int, which is never an id
                    return null;
                }
            } else {
                int index = (Integer) part;
                if (!(current instanceof ArrayNode) || current.size() <= index) {
                    return null;
                }
                current = current.get(index);
            }
        }

        return current;
    }

    private static List<Object> parsePath(String expression) {
        List<Object> parts = new ArrayList<>();
        List<Integer> escapePositions = new ArrayList<>();

        int currentIndex = 0;
        int currentPartStartIndex = 0;
        boolean followingIndexer = false;
        boolean escapeChar = false;

        while (currentIndex < expression.length()) {
            char currentChar = expression.charAt(currentIndex);

            switch (currentChar) {
                case '[':
                case '(':
                    if (escapeChar) {
                        escapePositions.add(currentIndex);
                        escapeChar = false;
                        break;
                    }
                    if (currentIndex > currentPartStartIndex) {
                        parts.add(getEscapedMember(expression, currentPartStartIndex, currentIndex - currentPartStartIndex, escapePositions));
                    }

                    currentIndex = parseIndexer(expression, currentIndex, currentChar, parts);
                    currentPartStartIndex = currentIndex + 1;
                    followingIndexer = true;
                    break;
                case ']':
                case ')':
                    if (escapeChar) {
                        escapePositions.add(currentIndex);
                        escapeChar = false;
                        break;
                    }
                    throw new IllegalStateException("Unexpected character while parsing path: " + currentChar);
                case '.':
                    if (escapeChar) {
                        escapePositions.add(currentIndex);
                        escapeChar = false;
                        break;
                    }
                    if (currentIndex > currentPartStartIndex) {
                        parts.add(getEscapedMember(expression, currentPartStartIndex, currentIndex - currentPartStartIndex, escapePositions));
                    }
                    currentPartStartIndex = currentIndex + 1;
                    followingIndexer = false;
                    break;
                case '\\':
                    escapeChar = true;
                    break;
                default:
                    if (followingIndexer) {
                        throw new IllegalStateException("Unexpected character following indexer: " + currentChar);
                    }
                    escapeChar = false;
                    break;
            }

            currentIndex++;
        }

        if (currentIndex > currentPartStartIndex) {
            parts.add(getEscapedMember(expression, currentPartStartIndex, currentIndex - currentPartStartIndex, escapePositions));
        }

        return parts;
    }

    private static String getEscapedMember(String expression, int start, int length, List<Integer> escapePositions) {
        if (escapePositions.isEmpty()) {
            return expression.substring(start, start + length);
        }

        StringBuilder sb = new StringBuilder(length);
        int startPos = start;
        int remLength = length;
        for (int pos : escapePositions) {
            int chunkLength = pos - startPos;
            sb.append(expression, startPos, startPos + chunkLength - 1);
            startPos += chunkLength;
            remLength -= chunkLength;
        }
        sb.append(expression, startPos, startPos + remLength);
        escapePositions.clear();
        return sb.toString();
    }

    private static int parseIndexer(String expression, int currentIndex, char indexerOpenChar, List<Object> parts) {
        currentIndex++;

        char indexerCloseChar = indexerOpenChar == '[' ? ']' : ')';
        int indexerStart = currentIndex;
        int indexerLength = 0;
        boolean indexerClosed = false;

        while (currentIndex < expression.length()) {
            char currentCharacter = expression.charAt(currentIndex);
            if (Character.isDigit(currentCharacter)) {
                indexerLength++;
            } else if (currentCharacter == indexerCloseChar) {
                indexerClosed = true;
                break;
            } else {
                throw new IllegalStateException("Unexpected character while parsing path indexer: " + currentCharacter);
            }

            currentIndex++;
        }

        if (!indexerClosed) {
            throw new IllegalStateException("Path ended with open indexer. Expected " + indexerCloseChar);
        }

        if (indexerLength == 0) {
            throw new IllegalStateException("Empty path indexer.");
        }

        parts.add(Integer.parseInt(expression.substring(indexerStart, indexerStart + indexerLength)));
        return currentIndex;
    }

    public static boolean requiresQuotes(String include, Reference<String> escapedInclude) {
        for (int i = 0; i < include.length(); i++) {
            char ch = include.charAt(i);
            if (!Character.isLetterOrDigit(ch) && ch != '_' && ch != '.') {
                escapedInclude.value = include.replaceAll("'", "\\'");
                return true;
            }
        }

        escapedInclude.value = null;
        return false;
    }
}
