package com.subhanmalik.vcard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One property line of a vCard, e.g. {@code EMAIL;TYPE=work:ada@example.com}
 * or {@code item1.TEL;TYPE=voice:+44 20 7946 0000}.
 *
 * <p>The raw value is kept exactly as it appeared in the file (after line
 * unfolding). {@link #value()} returns the value with RFC 6350 text
 * unescaping applied, and {@link #components()} splits structured values
 * (N, ADR, ORG, ...) on their unescaped {@code ;} separators.</p>
 */
public final class VCardProperty {

    private final String group; // may be null
    private final String name;  // upper-case, e.g. "EMAIL"
    private final Map<String, List<String>> params; // key upper-case, insertion order
    private final String rawValue;

    public VCardProperty(String group, String name,
                         Map<String, List<String>> params, String rawValue) {
        this.group = group;
        this.name = name.toUpperCase();
        Map<String, List<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : params.entrySet()) {
            copy.put(e.getKey().toUpperCase(), List.copyOf(e.getValue()));
        }
        this.params = Collections.unmodifiableMap(copy);
        this.rawValue = rawValue;
    }

    public String group() {
        return group;
    }

    public String name() {
        return name;
    }

    public Map<String, List<String>> params() {
        return params;
    }

    /** First value of a parameter, or {@code null} if absent. */
    public String param(String key) {
        List<String> values = params.get(key.toUpperCase());
        return (values == null || values.isEmpty()) ? null : values.get(0);
    }

    /** All values of a parameter (empty list if absent). */
    public List<String> paramValues(String key) {
        return params.getOrDefault(key.toUpperCase(), List.of());
    }

    /** True when the TYPE parameter contains {@code type} (case-insensitive). */
    public boolean hasType(String type) {
        for (String v : paramValues("TYPE")) {
            if (v.equalsIgnoreCase(type)) {
                return true;
            }
        }
        return false;
    }

    /** The raw value exactly as written in the file (after unfolding). */
    public String rawValue() {
        return rawValue;
    }

    /** The value with RFC 6350 text unescaping applied. */
    public String value() {
        return unescape(rawValue);
    }

    /**
     * Structured-value components: the raw value split on unescaped
     * {@code ;}, each component unescaped. For a plain text value this is a
     * single-element list holding {@link #value()}.
     */
    public List<String> components() {
        List<String> parts = splitUnescaped(rawValue, ';');
        List<String> out = new ArrayList<>(parts.size());
        for (String p : parts) {
            out.add(unescape(p));
        }
        return out;
    }

    /** A component at {@code index}, or "" when the value has fewer parts. */
    public String component(int index) {
        List<String> parts = components();
        return index < parts.size() ? parts.get(index) : "";
    }

    /** Split on a separator that is not preceded by a backslash. */
    static List<String> splitUnescaped(String raw, char separator) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                current.append(c).append(raw.charAt(i + 1));
                i++;
            } else if (c == separator) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        parts.add(current.toString());
        return parts;
    }

    /** Undo RFC 6350 TEXT escaping: {@code \\}, {@code \n}, {@code \,}, {@code \;}. */
    public static String unescape(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(i + 1);
                switch (next) {
                    case 'n':
                    case 'N':
                        out.append('\n');
                        break;
                    case '\\':
                    case ',':
                    case ';':
                        out.append(next);
                        break;
                    default:
                        // Unknown escape: keep both characters verbatim.
                        out.append(c).append(next);
                        break;
                }
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Apply RFC 6350 TEXT escaping to a plain value. */
    public static String escape(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\n", "\\n")
                .replace(",", "\\,")
                .replace(";", "\\;");
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (group != null) {
            sb.append(group).append('.');
        }
        sb.append(name);
        for (Map.Entry<String, List<String>> e : params.entrySet()) {
            sb.append(';').append(e.getKey()).append('=')
              .append(String.join(",", e.getValue()));
        }
        return sb.append(':').append(rawValue).toString();
    }
}
