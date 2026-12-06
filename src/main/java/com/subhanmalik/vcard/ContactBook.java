package com.subhanmalik.vcard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A parsed address book: the cards, their normalised {@link Contact} views,
 * and the operations the CLI exposes — search, duplicate detection, and
 * JSON / CSV export.
 */
public final class ContactBook {

    private final List<VCard> cards;
    private final List<Contact> contacts;

    private ContactBook(List<VCard> cards) {
        this.cards = List.copyOf(cards);
        List<Contact> list = new ArrayList<>(cards.size());
        for (VCard card : cards) {
            list.add(card.toContact());
        }
        this.contacts = List.copyOf(list);
    }

    public static ContactBook parse(String text, boolean strict) {
        return new ContactBook(VCardParser.parse(text, strict).cards());
    }

    public static ContactBook of(List<VCard> cards) {
        return new ContactBook(cards);
    }

    public List<VCard> cards() {
        return cards;
    }

    public List<Contact> contacts() {
        return contacts;
    }

    public int size() {
        return cards.size();
    }

    /** Case-insensitive substring match on name, nickname, emails and org. */
    public List<Contact> search(String query) {
        String q = query.toLowerCase();
        List<Contact> out = new ArrayList<>();
        for (Contact c : contacts) {
            if (matches(c, q)) {
                out.add(c);
            }
        }
        return out;
    }

    private static boolean matches(Contact c, String q) {
        if (contains(c.formattedName(), q) || contains(c.nickname(), q)
                || contains(c.organization(), q)
                || contains(c.familyName(), q) || contains(c.givenName(), q)) {
            return true;
        }
        for (Contact.LabeledValue e : c.emails()) {
            if (contains(e.value(), q)) {
                return true;
            }
        }
        for (Contact.LabeledValue t : c.phones()) {
            if (contains(t.value(), q)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase().contains(needle);
    }

    /**
     * Groups of contacts that are duplicates of each other: any two contacts
     * sharing a UID or an email address land in the same group (union-find
     * over identity keys, so a chain A=B, B=C groups all three). Contacts
     * with neither a UID nor an email fall back to their name. Only groups
     * with more than one member are returned, each labelled with the key
     * that first linked its members.
     */
    public record DuplicateGroup(String key, List<Contact> members) {
    }

    public List<DuplicateGroup> duplicateGroups() {
        int n = contacts.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        Map<String, Integer> firstSeen = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            for (String key : identityKeys(contacts.get(i))) {
                Integer other = firstSeen.get(key);
                if (other == null) {
                    firstSeen.put(key, i);
                } else {
                    union(parent, other, i);
                }
            }
        }
        Map<Integer, List<Contact>> byRoot = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            byRoot.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(contacts.get(i));
        }
        List<DuplicateGroup> out = new ArrayList<>();
        for (List<Contact> group : byRoot.values()) {
            if (group.size() > 1) {
                out.add(new DuplicateGroup(sharedKey(group), group));
            }
        }
        return out;
    }

    /** Identity keys: the UID, every email, or the name when nothing else exists. */
    static List<String> identityKeys(Contact c) {
        List<String> keys = new ArrayList<>();
        if (c.uid() != null && !c.uid().isBlank()) {
            keys.add("uid:" + c.uid().trim().toLowerCase());
        }
        for (Contact.LabeledValue e : c.emails()) {
            keys.add("email:" + e.value().trim().toLowerCase());
        }
        if (keys.isEmpty()) {
            keys.add("name:" + (c.formattedName() == null ? ""
                    : c.formattedName().trim().toLowerCase()));
        }
        return keys;
    }

    private static String sharedKey(List<Contact> group) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Contact c : group) {
            for (String k : identityKeys(c)) {
                counts.merge(k, 1, Integer::sum);
            }
        }
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > 1) {
                return e.getKey();
            }
        }
        return group.get(0).dedupeKey();
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a);
        int rb = find(parent, b);
        if (ra != rb) {
            parent[rb] = ra;
        }
    }

    /** The address book as a JSON array of contact objects. */
    public String toJson() {
        StringBuilder out = new StringBuilder();
        out.append("[\n");
        for (int i = 0; i < contacts.size(); i++) {
            Contact c = contacts.get(i);
            out.append("  {");
            field(out, "name", c.formattedName(), true);
            field(out, "givenName", c.givenName(), false);
            field(out, "familyName", c.familyName(), false);
            field(out, "nickname", c.nickname(), false);
            field(out, "organization", c.organization(), false);
            field(out, "title", c.title(), false);
            field(out, "birthday", c.birthday() != null ? c.birthday().toString() : c.birthdayRaw(), false);
            field(out, "uid", c.uid(), false);
            out.append(", \"emails\": [");
            joinLabeled(out, c.emails());
            out.append("], \"phones\": [");
            joinLabeled(out, c.phones());
            out.append("], \"urls\": [");
            for (int j = 0; j < c.urls().size(); j++) {
                if (j > 0) {
                    out.append(", ");
                }
                out.append(Json.quote(c.urls().get(j)));
            }
            out.append("], \"categories\": [");
            for (int j = 0; j < c.categories().size(); j++) {
                if (j > 0) {
                    out.append(", ");
                }
                out.append(Json.quote(c.categories().get(j)));
            }
            out.append("]}");
            if (i + 1 < contacts.size()) {
                out.append(",");
            }
            out.append("\n");
        }
        return out.append("]\n").toString();
    }

    private static void field(StringBuilder out, String key, String value, boolean first) {
        if (!first) {
            out.append(", ");
        }
        out.append(Json.quote(key)).append(": ").append(Json.quote(value));
    }

    private static void joinLabeled(StringBuilder out, List<Contact.LabeledValue> values) {
        for (int i = 0; i < values.size(); i++) {
            Contact.LabeledValue v = values.get(i);
            if (i > 0) {
                out.append(", ");
            }
            out.append("{\"value\": ").append(Json.quote(v.value())).append(", \"types\": [");
            for (int j = 0; j < v.types().size(); j++) {
                if (j > 0) {
                    out.append(", ");
                }
                out.append(Json.quote(v.types().get(j)));
            }
            out.append("]}");
        }
    }

    /** The address book as CSV (RFC 4180 quoting). Columns: name, given, family, emails, phones, org, title, birthday. */
    public String toCsv() {
        StringBuilder out = new StringBuilder();
        out.append("name,given_name,family_name,emails,phones,organization,title,birthday\n");
        for (Contact c : contacts) {
            csvField(out, c.formattedName());
            csvField(out, c.givenName());
            csvField(out, c.familyName());
            csvField(out, joinValues(c.emails()));
            csvField(out, joinValues(c.phones()));
            csvField(out, c.organization());
            csvField(out, c.title());
            csvField(out, c.birthday() != null ? c.birthday().toString() : c.birthdayRaw());
            out.append('\n');
        }
        return out.toString();
    }

    private static String joinValues(List<Contact.LabeledValue> values) {
        List<String> parts = new ArrayList<>();
        for (Contact.LabeledValue v : values) {
            parts.add(v.value());
        }
        return String.join(" | ", parts);
    }

    private static void csvField(StringBuilder out, String value) {
        if (out.charAt(out.length() - 1) != '\n') {
            out.append(',');
        }
        if (value == null) {
            return;
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (needsQuotes) {
            out.append('"').append(value.replace("\"", "\"\"")).append('"');
        } else {
            out.append(value);
        }
    }
}
