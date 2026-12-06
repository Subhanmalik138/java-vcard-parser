package com.subhanmalik.vcard;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * A normalised, easy-to-consume view of one vCard: the fields people
 * actually ask for, without the raw property plumbing.
 */
public final class Contact {

    /** A value with its TYPE labels, e.g. an email tagged {@code work}. */
    public record LabeledValue(String value, List<String> types) {
    }

    /** A structured postal address (ADR components, RFC 6350 order). */
    public record Address(String poBox, String extended, String street, String city,
                          String region, String postalCode, String country,
                          List<String> types) {
    }

    private final String formattedName;
    private final String familyName;
    private final String givenName;
    private final String additionalNames;
    private final String prefix;
    private final String suffix;
    private final String nickname;
    private final List<LabeledValue> emails;
    private final List<LabeledValue> phones;
    private final List<Address> addresses;
    private final String organization;
    private final String title;
    private final String role;
    private final LocalDate birthday;
    private final String birthdayRaw;
    private final List<String> urls;
    private final List<String> categories;
    private final String note;
    private final String uid;

    private Contact(String formattedName, String familyName, String givenName,
                    String additionalNames, String prefix, String suffix, String nickname,
                    List<LabeledValue> emails, List<LabeledValue> phones,
                    List<Address> addresses, String organization, String title, String role,
                    LocalDate birthday, String birthdayRaw, List<String> urls,
                    List<String> categories, String note, String uid) {
        this.formattedName = formattedName;
        this.familyName = familyName;
        this.givenName = givenName;
        this.additionalNames = additionalNames;
        this.prefix = prefix;
        this.suffix = suffix;
        this.nickname = nickname;
        this.emails = List.copyOf(emails);
        this.phones = List.copyOf(phones);
        this.addresses = List.copyOf(addresses);
        this.organization = organization;
        this.title = title;
        this.role = role;
        this.birthday = birthday;
        this.birthdayRaw = birthdayRaw;
        this.urls = List.copyOf(urls);
        this.categories = List.copyOf(categories);
        this.note = note;
        this.uid = uid;
    }

    public static Contact from(VCard card) {
        String fn = card.property("FN").map(VCardProperty::value).orElse(null);

        String family = "";
        String given = "";
        String additional = "";
        String prefix = "";
        String suffix = "";
        VCardProperty n = card.property("N").orElse(null);
        if (n != null) {
            family = n.component(0);
            given = n.component(1);
            additional = n.component(2);
            prefix = n.component(3);
            suffix = n.component(4);
        }
        if (fn == null || fn.isBlank()) {
            // Build a display name from the structured name when FN is absent.
            List<String> parts = new ArrayList<>();
            if (!prefix.isBlank()) {
                parts.add(prefix);
            }
            if (!given.isBlank()) {
                parts.add(given);
            }
            if (!additional.isBlank()) {
                parts.add(additional);
            }
            if (!family.isBlank()) {
                parts.add(family);
            }
            if (!suffix.isBlank()) {
                parts.add(suffix);
            }
            fn = String.join(" ", parts);
        }

        List<LabeledValue> emails = labeled(card, "EMAIL");
        List<LabeledValue> phones = labeled(card, "TEL");

        List<Address> addresses = new ArrayList<>();
        for (VCardProperty a : card.properties("ADR")) {
            addresses.add(new Address(
                    a.component(0), a.component(1), a.component(2), a.component(3),
                    a.component(4), a.component(5), a.component(6),
                    a.paramValues("TYPE")));
        }

        String org = card.property("ORG")
                .map(p -> String.join(", ", p.components()))
                .orElse(null);
        String title = card.property("TITLE").map(VCardProperty::value).orElse(null);
        String role = card.property("ROLE").map(VCardProperty::value).orElse(null);

        LocalDate birthday = null;
        String birthdayRaw = card.property("BDAY").map(VCardProperty::value).orElse(null);
        if (birthdayRaw != null && !birthdayRaw.isBlank()) {
            birthday = parseBirthday(birthdayRaw);
        }

        List<String> urls = new ArrayList<>();
        for (VCardProperty u : card.properties("URL")) {
            urls.add(u.value());
        }
        List<String> categories = new ArrayList<>();
        for (VCardProperty c : card.properties("CATEGORIES")) {
            for (String part : VCardProperty.splitUnescaped(c.rawValue(), ',')) {
                String v = VCardProperty.unescape(part).trim();
                if (!v.isEmpty()) {
                    categories.add(v);
                }
            }
        }
        String nickname = card.property("NICKNAME").map(VCardProperty::value).orElse(null);
        String note = card.property("NOTE").map(VCardProperty::value).orElse(null);
        String uid = card.property("UID").map(VCardProperty::value).orElse(null);

        return new Contact(fn, family, given, additional, prefix, suffix, nickname,
                emails, phones, addresses, org, title, role,
                birthday, birthdayRaw, urls, categories, note, uid);
    }

    private static List<LabeledValue> labeled(VCard card, String name) {
        List<LabeledValue> out = new ArrayList<>();
        for (VCardProperty p : card.properties(name)) {
            out.add(new LabeledValue(p.value(), p.paramValues("TYPE")));
        }
        return out;
    }

    /** Accepts {@code 19900115} and {@code 1990-01-15}; returns null otherwise. */
    static LocalDate parseBirthday(String raw) {
        String v = raw.trim();
        try {
            if (v.matches("\\d{8}")) {
                return LocalDate.parse(v, DateTimeFormatter.BASIC_ISO_DATE);
            }
            return LocalDate.parse(v, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** A key for duplicate detection: UID when present, else first email. */
    public String dedupeKey() {
        if (uid != null && !uid.isBlank()) {
            return "uid:" + uid.trim().toLowerCase();
        }
        if (!emails.isEmpty()) {
            return "email:" + emails.get(0).value().trim().toLowerCase();
        }
        return "name:" + (formattedName == null ? "" : formattedName.trim().toLowerCase());
    }

    public String formattedName() {
        return formattedName;
    }

    public String familyName() {
        return familyName;
    }

    public String givenName() {
        return givenName;
    }

    public String additionalNames() {
        return additionalNames;
    }

    public String prefix() {
        return prefix;
    }

    public String suffix() {
        return suffix;
    }

    public String nickname() {
        return nickname;
    }

    public List<LabeledValue> emails() {
        return emails;
    }

    public List<LabeledValue> phones() {
        return phones;
    }

    public List<Address> addresses() {
        return addresses;
    }

    public String organization() {
        return organization;
    }

    public String title() {
        return title;
    }

    public String role() {
        return role;
    }

    public LocalDate birthday() {
        return birthday;
    }

    public String birthdayRaw() {
        return birthdayRaw;
    }

    public List<String> urls() {
        return urls;
    }

    public List<String> categories() {
        return categories;
    }

    public String note() {
        return note;
    }

    public String uid() {
        return uid;
    }
}
