package dev.aether.core.json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dependency-free JSON value model with a strict recursive-descent parser.
 *
 * <p>AETHER deliberately avoids third-party JSON libraries so that the launcher, the
 * in-game bridge and the build tooling all agree on one implementation. The parser is
 * strict (no trailing commas, no comments, no unquoted keys), enforces a nesting depth
 * limit to protect against malicious configuration files and reports byte offsets.</p>
 */
public final class Json {

    public enum Type { OBJECT, ARRAY, STRING, NUMBER, BOOLEAN, NULL }

    public static final class JsonException extends RuntimeException {
        public JsonException(String message) {
            super(message);
        }
    }

    public static final Json NULL = new Json(Type.NULL);
    public static final Json TRUE = new Json(true);
    public static final Json FALSE = new Json(false);
    private static final int MAX_DEPTH = 256;

    private final Type type;
    private final LinkedHashMap<String, Json> object;
    private final ArrayList<Json> array;
    private final String string;
    private final double number;
    private final boolean bool;

    private Json(Type type) {
        this.type = type;
        this.object = type == Type.OBJECT ? new LinkedHashMap<>() : null;
        this.array = type == Type.ARRAY ? new ArrayList<>() : null;
        this.string = null;
        this.number = 0;
        this.bool = false;
    }

    private Json(String s) {
        this.type = Type.STRING;
        this.object = null;
        this.array = null;
        this.string = s;
        this.number = 0;
        this.bool = false;
    }

    private Json(double d) {
        this.type = Type.NUMBER;
        this.object = null;
        this.array = null;
        this.string = null;
        this.number = d;
        this.bool = false;
    }

    private Json(boolean b) {
        this.type = Type.BOOLEAN;
        this.object = null;
        this.array = null;
        this.string = null;
        this.number = 0;
        this.bool = b;
    }

    public static Json object() {
        return new Json(Type.OBJECT);
    }

    public static Json array() {
        return new Json(Type.ARRAY);
    }

    public static Json of(String s) {
        return s == null ? NULL : new Json(s);
    }

    public static Json of(double d) {
        return Double.isFinite(d) ? new Json(d) : NULL;
    }

    public static Json of(int i) {
        return new Json(i);
    }

    public static Json of(boolean b) {
        return b ? TRUE : FALSE;
    }

    /* ------------------------------------------------------------------ access */

    public Type type() {
        return type;
    }

    public boolean isObject() {
        return type == Type.OBJECT;
    }

    public boolean isArray() {
        return type == Type.ARRAY;
    }

    public boolean isString() {
        return type == Type.STRING;
    }

    public boolean isNumber() {
        return type == Type.NUMBER;
    }

    public boolean isBoolean() {
        return type == Type.BOOLEAN;
    }

    public boolean isNull() {
        return type == Type.NULL;
    }

    /** Object getter that never returns {@code null}; missing keys yield {@link #NULL}. */
    public Json get(String key) {
        if (type != Type.OBJECT || key == null) return NULL;
        Json v = object.get(key);
        return v == null ? NULL : v;
    }

    public Json at(int index) {
        if (type != Type.ARRAY || index < 0 || index >= array.size()) return NULL;
        return array.get(index);
    }

    public Json path(String... keys) {
        Json current = this;
        for (String k : keys) {
            current = current.get(k);
            if (current.isNull()) return NULL;
        }
        return current;
    }

    public boolean has(String key) {
        return type == Type.OBJECT && object.containsKey(key);
    }

    public int size() {
        if (type == Type.OBJECT) return object.size();
        if (type == Type.ARRAY) return array.size();
        return 0;
    }

    public List<Json> values() {
        return type == Type.ARRAY ? Collections.unmodifiableList(array) : List.of();
    }

    public Map<String, Json> entries() {
        return type == Type.OBJECT ? Collections.unmodifiableMap(object) : Map.of();
    }

    public List<String> keys() {
        return type == Type.OBJECT ? List.copyOf(object.keySet()) : List.of();
    }

    public String asString(String fallback) {
        return type == Type.STRING ? string : fallback;
    }

    public String asString() {
        return asString("");
    }

    public double asDouble(double fallback) {
        if (type == Type.NUMBER) return number;
        if (type == Type.STRING) {
            try {
                return Double.parseDouble(string);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public float asFloat(float fallback) {
        return (float) asDouble(fallback);
    }

    public int asInt(int fallback) {
        double d = asDouble(fallback);
        return (int) Math.round(d);
    }

    public long asLong(long fallback) {
        return (long) asDouble(fallback);
    }

    public boolean asBoolean(boolean fallback) {
        if (type == Type.BOOLEAN) return bool;
        if (type == Type.STRING) {
            if (string.equalsIgnoreCase("true")) return true;
            if (string.equalsIgnoreCase("false")) return false;
        }
        return fallback;
    }

    /* ----------------------------------------------------------------- mutators */

    public Json put(String key, String value) {
        requireObject();
        object.put(key, of(value));
        return this;
    }

    public Json put(String key, double value) {
        requireObject();
        object.put(key, of(value));
        return this;
    }

    public Json put(String key, int value) {
        requireObject();
        object.put(key, of(value));
        return this;
    }

    public Json put(String key, long value) {
        requireObject();
        object.put(key, of((double) value));
        return this;
    }

    public Json put(String key, boolean value) {
        requireObject();
        object.put(key, of(value));
        return this;
    }

    public Json put(String key, Json value) {
        requireObject();
        object.put(key, value == null ? NULL : value);
        return this;
    }

    public Json remove(String key) {
        requireObject();
        object.remove(key);
        return this;
    }

    public Json add(Json value) {
        requireArray();
        array.add(value == null ? NULL : value);
        return this;
    }

    public Json add(String value) {
        return add(of(value));
    }

    public Json add(double value) {
        return add(of(value));
    }

    public Json addAll(List<Json> values) {
        for (Json v : values) add(v);
        return this;
    }

    private void requireObject() {
        if (type != Type.OBJECT) throw new JsonException("Value is not an object");
    }

    private void requireArray() {
        if (type != Type.ARRAY) throw new JsonException("Value is not an array");
    }

    public Json copy() {
        return parse(write());
    }

    /* ------------------------------------------------------------------ writing */

    public String write() {
        StringBuilder sb = new StringBuilder(size() * 24 + 16);
        writeCompact(sb);
        return sb.toString();
    }

    public String pretty() {
        StringBuilder sb = new StringBuilder(size() * 32 + 16);
        writePretty(sb, 0);
        sb.append('\n');
        return sb.toString();
    }

    private void writeCompact(StringBuilder sb) {
        switch (type) {
            case NULL -> sb.append("null");
            case BOOLEAN -> sb.append(bool);
            case NUMBER -> sb.append(numberText());
            case STRING -> writeString(sb, string);
            case ARRAY -> {
                sb.append('[');
                for (int i = 0; i < array.size(); i++) {
                    if (i > 0) sb.append(',');
                    array.get(i).writeCompact(sb);
                }
                sb.append(']');
            }
            case OBJECT -> {
                sb.append('{');
                int i = 0;
                for (Map.Entry<String, Json> e : object.entrySet()) {
                    if (i++ > 0) sb.append(',');
                    writeString(sb, e.getKey());
                    sb.append(':');
                    e.getValue().writeCompact(sb);
                }
                sb.append('}');
            }
        }
    }

    private void writePretty(StringBuilder sb, int indent) {
        String pad = "  ".repeat(indent);
        String childPad = "  ".repeat(indent + 1);
        switch (type) {
            case ARRAY -> {
                if (array.isEmpty()) {
                    sb.append("[]");
                    return;
                }
                sb.append("[\n");
                for (int i = 0; i < array.size(); i++) {
                    sb.append(childPad);
                    array.get(i).writePretty(sb, indent + 1);
                    if (i < array.size() - 1) sb.append(',');
                    sb.append('\n');
                }
                sb.append(pad).append(']');
            }
            case OBJECT -> {
                if (object.isEmpty()) {
                    sb.append("{}");
                    return;
                }
                sb.append("{\n");
                int i = 0;
                for (Map.Entry<String, Json> e : object.entrySet()) {
                    sb.append(childPad);
                    writeString(sb, e.getKey());
                    sb.append(": ");
                    e.getValue().writePretty(sb, indent + 1);
                    if (++i < object.size()) sb.append(',');
                    sb.append('\n');
                }
                sb.append(pad).append('}');
            }
            default -> writeCompact(sb);
        }
    }

    private String numberText() {
        if (number == Math.rint(number) && Math.abs(number) < 1e15) {
            return Long.toString((long) number);
        }
        return Double.toString(number);
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }

    /* ------------------------------------------------------------------ parsing */

    public static Json parse(String text) {
        if (text == null) throw new JsonException("JSON input was null");
        Parser p = new Parser(text);
        p.skipWhitespace();
        Json value = p.parseValue(0);
        p.skipWhitespace();
        if (!p.atEnd()) throw p.error("Unexpected trailing content");
        return value;
    }

    private static final class Parser {
        private final String src;
        private int i;

        Parser(String src) {
            this.src = src;
        }

        boolean atEnd() {
            return i >= src.length();
        }

        void skipWhitespace() {
            while (i < src.length()) {
                char c = src.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
                else break;
            }
        }

        JsonException error(String message) {
            int line = 1;
            int col = 1;
            for (int k = 0; k < Math.min(i, src.length()); k++) {
                if (src.charAt(k) == '\n') {
                    line++;
                    col = 1;
                } else {
                    col++;
                }
            }
            return new JsonException(message + " at line " + line + ", column " + col);
        }

        Json parseValue(int depth) {
            if (depth > MAX_DEPTH) throw error("Maximum JSON nesting depth exceeded");
            if (atEnd()) throw error("Unexpected end of input");
            char c = src.charAt(i);
            return switch (c) {
                case '{' -> parseObject(depth);
                case '[' -> parseArray(depth);
                case '"' -> new Json(parseString());
                case 't' -> {
                    expectWord("true");
                    yield TRUE;
                }
                case 'f' -> {
                    expectWord("false");
                    yield FALSE;
                }
                case 'n' -> {
                    expectWord("null");
                    yield NULL;
                }
                default -> parseNumber();
            };
        }

        private void expectWord(String word) {
            if (!src.startsWith(word, i)) throw error("Invalid literal, expected " + word);
            i += word.length();
        }

        private Json parseObject(int depth) {
            Json obj = object();
            i++; // {
            skipWhitespace();
            if (peek() == '}') {
                i++;
                return obj;
            }
            while (true) {
                skipWhitespace();
                if (peek() != '"') throw error("Expected a quoted object key");
                String key = parseString();
                if (obj.has(key)) throw error("Duplicate object key '" + key + "'");
                skipWhitespace();
                if (peek() != ':') throw error("Expected ':' after object key");
                i++;
                skipWhitespace();
                obj.put(key, parseValue(depth + 1));
                skipWhitespace();
                char c = peek();
                if (c == ',') {
                    i++;
                    skipWhitespace();
                    if (peek() == '}') throw error("Trailing comma in object");
                } else if (c == '}') {
                    i++;
                    return obj;
                } else {
                    throw error("Expected ',' or '}' in object");
                }
            }
        }

        private Json parseArray(int depth) {
            Json arr = array();
            i++; // [
            skipWhitespace();
            if (peek() == ']') {
                i++;
                return arr;
            }
            while (true) {
                skipWhitespace();
                if (peek() == ']') throw error("Trailing comma in array");
                arr.add(parseValue(depth + 1));
                skipWhitespace();
                char c = peek();
                if (c == ',') {
                    i++;
                } else if (c == ']') {
                    i++;
                    return arr;
                } else {
                    throw error("Expected ',' or ']' in array");
                }
            }
        }

        private char peek() {
            if (atEnd()) throw error("Unexpected end of input");
            return src.charAt(i);
        }

        private String parseString() {
            i++; // opening quote
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (atEnd()) throw error("Unterminated string");
                char c = src.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (atEnd()) throw error("Unterminated escape sequence");
                    char esc = src.charAt(i++);
                    switch (esc) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (i + 4 > src.length()) throw error("Truncated unicode escape");
                            String hex = src.substring(i, i + 4);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw error("Invalid unicode escape \\u" + hex);
                            }
                            i += 4;
                        }
                        default -> throw error("Invalid escape character '\\" + esc + "'");
                    }
                } else if (c < 0x20) {
                    throw error("Unescaped control character in string");
                } else {
                    sb.append(c);
                }
            }
        }

        private Json parseNumber() {
            int start = i;
            if (peek() == '-') i++;
            if (atEnd()) throw error("Truncated number");
            if (peek() == '0') {
                i++;
            } else if (peek() >= '1' && peek() <= '9') {
                while (!atEnd() && Character.isDigit(src.charAt(i))) i++;
            } else {
                throw error("Invalid number");
            }
            if (!atEnd() && peek() == '.') {
                i++;
                if (atEnd() || !Character.isDigit(src.charAt(i))) throw error("Invalid fractional part");
                while (!atEnd() && Character.isDigit(src.charAt(i))) i++;
            }
            if (!atEnd() && (peek() == 'e' || peek() == 'E')) {
                i++;
                if (!atEnd() && (peek() == '+' || peek() == '-')) i++;
                if (atEnd() || !Character.isDigit(src.charAt(i))) throw error("Invalid exponent");
                while (!atEnd() && Character.isDigit(src.charAt(i))) i++;
            }
            String raw = src.substring(start, i);
            try {
                double d = Double.parseDouble(raw);
                if (!Double.isFinite(d)) throw error("Number out of range");
                return new Json(d);
            } catch (NumberFormatException e) {
                throw error("Invalid number '" + raw + "'");
            }
        }
    }

    @Override
    public String toString() {
        return write();
    }
}
