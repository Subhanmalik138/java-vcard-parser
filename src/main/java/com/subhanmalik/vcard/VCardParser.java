package com.subhanmalik.vcard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A hand-rolled RFC 6350 (vCard 3.0 / 4.0) parser.
 *
 * <p>Handles line unfolding, property groups ({@code item1.TEL}), parameters
 * (including quoted values and the bare {@code ;HOME} vCard 3.0 form), and
 * TEXT unescaping. Two modes:</p>
 * <ul>
 *   <li><b>Strict</b> — the first malformed construct throws
 *       {@link VCardParseException}.</li>
 *   <li><b>Tolerant</b> (default) — bad lines and bad cards are skipped and
 *       reported in {@link ParseResult#errors()}, so one broken card never
 *       loses the rest of the file.</li>
 * </ul>
 */
public final class VCardParser {

    private VCardParser() {
    }

    /** The outcome of a parse: every card that survived, plus every problem found. */
    public static final class ParseResult {
        private final List<VCard> cards;
        private final List<String> errors;

        ParseResult(List<VCard> cards, List<String> errors) {
            this.cards = List.copyOf(cards);
            this.errors = List.copyOf(errors);
        }

        public List<VCard> cards() {
            return cards;
        }

        public List<String> errors() {
            return errors;
        }

        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }

    /** Parse vCard text. {@code strict=true} throws on the first problem. */
    public static ParseResult parse(String text, boolean strict) {
        List<VCard> cards = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        List<String> lines = unfold(text);
        List<VCardProperty> current = null;
        int cardStartLine = -1;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int lineNo = i + 1;
            if (line.isBlank()) {
                continue;
            }
            int colon = indexOfValueSeparator(line);
            if (colon < 0) {
                fail(strict, errors, "line has no ':' value separator: " + line, lineNo);
                continue;
            }
            String left = line.substring(0, colon);
            String value = line.substring(colon + 1);
            String[] head = left.split(";", -1);
            String nameToken = head[0].trim();

            String group = null;
            String name = nameToken;
            int dot = nameToken.indexOf('.');
            if (dot > 0) {
                group = nameToken.substring(0, dot);
                name = nameToken.substring(dot + 1);
            }
            if (name.isBlank()) {
                fail(strict, errors, "property line has no name: " + line, lineNo);
                continue;
            }

            if (name.equalsIgnoreCase("BEGIN")) {
                if (current != null) {
                    fail(strict, errors, "BEGIN:VCARD inside an open card", lineNo);
                    if (strict) {
                        throw new VCardParseException("BEGIN:VCARD inside an open card", lineNo);
                    }
                }
                if (!value.equalsIgnoreCase("VCARD")) {
                    fail(strict, errors, "BEGIN value is not VCARD: " + value, lineNo);
                    current = null;
                    continue;
                }
                current = new ArrayList<>();
                cardStartLine = lineNo;
                continue;
            }

            if (name.equalsIgnoreCase("END")) {
                if (current == null) {
                    fail(strict, errors, "END:VCARD without a matching BEGIN", lineNo);
                    continue;
                }
                if (!value.equalsIgnoreCase("VCARD")) {
                    fail(strict, errors, "END value is not VCARD: " + value, lineNo);
                    current = null;
                    continue;
                }
                finishCard(cards, errors, current, strict, cardStartLine);
                current = null;
                continue;
            }

            if (current == null) {
                fail(strict, errors, "property outside a card: " + line, lineNo);
                continue;
            }

            Map<String, List<String>> params = new LinkedHashMap<>();
            boolean badParams = false;
            for (int p = 1; p < head.length; p++) {
                String token = head[p];
                int eq = token.indexOf('=');
                if (eq < 0) {
                    // vCard 3.0 bare form: TEL;HOME;VOICE — a bare token is a TYPE.
                    params.computeIfAbsent("TYPE", k -> new ArrayList<>()).add(unquote(token));
                } else {
                    String key = token.substring(0, eq).trim();
                    String raw = token.substring(eq + 1).trim();
                    if (key.isBlank()) {
                        fail(strict, errors, "parameter with no name: " + line, lineNo);
                        badParams = true;
                        break;
                    }
                    List<String> values = new ArrayList<>();
                    for (String v : splitParamValues(raw)) {
                        values.add(unquote(v.trim()));
                    }
                    params.computeIfAbsent(key, k -> new ArrayList<>()).addAll(values);
                }
            }
            if (badParams) {
                continue;
            }
            current.add(new VCardProperty(group, name, params, value));
        }

        if (current != null) {
            fail(strict, errors, "card starting at line " + cardStartLine + " has no END:VCARD", lines.size());
        }
        return new ParseResult(cards, errors);
    }

    /** Parse vCard text in tolerant mode. */
    public static ParseResult parse(String text) {
        return parse(text, false);
    }

    private static void finishCard(List<VCard> cards, List<String> errors,
                                   List<VCardProperty> props, boolean strict, int startLine) {
        boolean hasFn = props.stream().anyMatch(p -> p.name().equals("FN"));
        if (!hasFn) {
            fail(strict, errors, "card starting at line " + startLine + " has no FN property", startLine);
            if (strict) {
                throw new VCardParseException("card has no FN property", startLine);
            }
            return; // tolerant mode: drop the card, keep the error
        }
        cards.add(new VCard(props));
    }

    private static void fail(boolean strict, List<String> errors, String message, int lineNo) {
        if (strict) {
            throw new VCardParseException(message, lineNo);
        }
        errors.add(message + " (line " + lineNo + ")");
    }

    /**
     * Unfold: a line starting with a space or tab continues the previous
     * line (RFC 6350 §3.2). Splits on CRLF, LF or CR first.
     */
    static List<String> unfold(String text) {
        String[] raw = text.split("\r\n|\r|\n", -1);
        List<String> lines = new ArrayList<>();
        for (String line : raw) {
            if (!line.isEmpty() && (line.charAt(0) == ' ' || line.charAt(0) == '\t')
                    && !lines.isEmpty()) {
                int last = lines.size() - 1;
                lines.set(last, lines.get(last) + line.substring(1));
            } else {
                lines.add(line);
            }
        }
        return lines;
    }

    /**
     * Find the ':' that separates the property name/params from the value:
     * the first ':' that is not inside a double-quoted parameter value.
     */
    static int indexOfValueSeparator(String line) {
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ':' && !inQuotes) {
                return i;
            }
        }
        return -1;
    }

    /** Split a parameter value list on commas that are not inside quotes. */
    static List<String> splitParamValues(String raw) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if (c == ',' && !inQuotes) {
                out.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        out.add(current.toString());
        return out;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
