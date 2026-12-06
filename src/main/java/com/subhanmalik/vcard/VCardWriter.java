package com.subhanmalik.vcard;

import java.util.List;
import java.util.Set;

/**
 * Serialises parsed cards back to vCard text, folding long lines at
 * 75 characters per RFC 6350 §3.2. A parse → write → parse round trip
 * preserves every property.
 */
public final class VCardWriter {

    /** Properties whose values are {@code ;}-separated components. */
    private static final Set<String> STRUCTURED = Set.of("N", "ADR", "ORG");

    /** Properties whose values are {@code ,}-separated lists. */
    private static final Set<String> COMMA_LIST = Set.of("CATEGORIES", "NICKNAME");

    private VCardWriter() {
    }

    public static String write(VCard card) {
        StringBuilder out = new StringBuilder();
        out.append("BEGIN:VCARD\r\n");
        String version = card.version();
        if (version == null) {
            version = "3.0";
        }
        out.append(fold("VERSION:" + version));
        for (VCardProperty p : card.properties()) {
            if (p.name().equals("VERSION")) {
                continue; // already written, always first after BEGIN
            }
            out.append(fold(serialize(p)));
        }
        out.append("END:VCARD\r\n");
        return out.toString();
    }

    public static String write(List<VCard> cards) {
        StringBuilder out = new StringBuilder();
        for (VCard card : cards) {
            out.append(write(card));
        }
        return out.toString();
    }

    static String serialize(VCardProperty p) {
        StringBuilder sb = new StringBuilder();
        if (p.group() != null) {
            sb.append(p.group()).append('.');
        }
        sb.append(p.name());
        for (var e : p.params().entrySet()) {
            sb.append(';').append(e.getKey()).append('=');
            boolean first = true;
            for (String v : e.getValue()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(quoteIfNeeded(v));
            }
        }
        sb.append(':');
        if (STRUCTURED.contains(p.name())) {
            List<String> parts = p.components();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) {
                    sb.append(';');
                }
                sb.append(VCardProperty.escape(parts.get(i)));
            }
        } else if (COMMA_LIST.contains(p.name())) {
            List<String> parts = VCardProperty.splitUnescaped(p.rawValue(), ',');
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(VCardProperty.escape(VCardProperty.unescape(parts.get(i))));
            }
        } else {
            sb.append(VCardProperty.escape(p.value()));
        }
        return sb.toString();
    }

    private static String quoteIfNeeded(String value) {
        if (value.contains(":") || value.contains(";") || value.contains(",")
                || value.contains(" ") || value.contains("\"")) {
            return "\"" + value + "\"";
        }
        return value;
    }

    /**
     * Fold a single logical line at 75 characters: the first line holds
     * 75 characters, each continuation line starts with a space and holds
     * 74 more. Lines use CRLF, as the spec requires.
     */
    static String fold(String line) {
        if (line.length() <= 75) {
            return line + "\r\n";
        }
        StringBuilder out = new StringBuilder();
        out.append(line, 0, 75).append("\r\n");
        int i = 75;
        while (i < line.length()) {
            int end = Math.min(i + 74, line.length());
            out.append(' ').append(line, i, end).append("\r\n");
            i = end;
        }
        return out.toString();
    }
}
