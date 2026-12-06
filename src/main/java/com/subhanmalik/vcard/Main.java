package com.subhanmalik.vcard;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code vcard} — a zero-dependency vCard (RFC 6350) toolkit CLI.
 *
 * <pre>
 *   vcard parse   [--strict] [--json] &lt;file.vcf | -&gt;   validate and summarise
 *   vcard list    [--json] &lt;file.vcf | -&gt;              one line per contact
 *   vcard show    &lt;index|query&gt; &lt;file.vcf | -&gt;      full detail of one contact
 *   vcard search  &lt;query&gt; [--json] &lt;file.vcf | -&gt;  contacts matching a query
 *   vcard dedupe  &lt;file.vcf | -&gt;                   duplicate groups
 *   vcard export  (--json | --csv) [--out FILE] &lt;file.vcf | -&gt;
 * </pre>
 *
 * {@code -} reads from stdin. Exit codes: 0 ok, 1 usage / I/O error,
 * 2 validation errors (strict mode or {@code parse} with problems).
 */
public final class Main {

    static final String VERSION = "1.0.0";

    public static void main(String[] args) {
        System.exit(new Main().run(args, System.out, System.err));
    }

    int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || args[0].equals("--help") || args[0].equals("-h")) {
            printHelp(out);
            return 0;
        }
        if (args[0].equals("--version") || args[0].equals("-v")) {
            out.println("vcard " + VERSION);
            return 0;
        }

        String command = args[0];
        List<String> rest = new ArrayList<>(List.of(args).subList(1, args.length));
        boolean strict = rest.remove("--strict");
        boolean json = rest.remove("--json");
        boolean csv = rest.remove("--csv");
        String outFile = null;
        for (int i = 0; i < rest.size(); i++) {
            if (rest.get(i).equals("--out") && i + 1 < rest.size()) {
                outFile = rest.remove(i + 1);
                rest.remove(i);
                break;
            }
        }

        try {
            return switch (command) {
                case "parse" -> cmdParse(rest, strict, json, out, err);
                case "list" -> cmdList(rest, json, out, err);
                case "show" -> cmdShow(rest, json, out, err);
                case "search" -> cmdSearch(rest, json, out, err);
                case "dedupe" -> cmdDedupe(rest, out, err);
                case "export" -> cmdExport(rest, json, csv, outFile, out, err);
                default -> {
                    err.println("unknown command: " + command);
                    printHelp(err);
                    yield 1;
                }
            };
        } catch (IOException e) {
            err.println("error: " + e.getMessage());
            return 1;
        } catch (IllegalArgumentException e) {
            err.println("error: " + e.getMessage());
            return 1;
        } catch (VCardParseException e) {
            err.println("error: " + e.getMessage());
            return 2;
        }
    }

    private String readInput(List<String> rest, PrintStream err) throws IOException {
        if (rest.isEmpty()) {
            err.println("error: missing input file (use - for stdin)");
            throw new IllegalArgumentException("missing input");
        }
        String source = rest.get(rest.size() - 1);
        if (source.equals("-")) {
            return new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Path path = Path.of(source);
        if (!Files.isRegularFile(path)) {
            throw new IOException("no such file: " + source);
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private VCardParser.ParseResult load(List<String> rest, boolean strict, PrintStream err)
            throws IOException {
        String text = readInput(rest, err);
        return VCardParser.parse(text, strict);
    }

    private int cmdParse(List<String> rest, boolean strict, boolean json,
                         PrintStream out, PrintStream err) throws IOException {
        VCardParser.ParseResult result = load(rest, strict, err);
        if (json) {
            out.print("{\"cards\": " + result.cards().size()
                    + ", \"errors\": " + result.errors().size() + ", \"problems\": [");
            for (int i = 0; i < result.errors().size(); i++) {
                if (i > 0) {
                    out.print(", ");
                }
                out.print(Json.quote(result.errors().get(i)));
            }
            out.println("]}");
        } else {
            out.println("cards:  " + result.cards().size());
            out.println("errors: " + result.errors().size());
            for (String e : result.errors()) {
                out.println("  - " + e);
            }
        }
        return result.hasErrors() ? 2 : 0;
    }

    private int cmdList(List<String> rest, boolean json, PrintStream out, PrintStream err)
            throws IOException {
        ContactBook book = ContactBook.of(load(rest, false, err).cards());
        if (json) {
            out.print(book.toJson());
            return 0;
        }
        for (int i = 0; i < book.contacts().size(); i++) {
            Contact c = book.contacts().get(i);
            out.printf("%3d  %-28s %-30s %-18s %s%n",
                    i + 1,
                    truncate(c.formattedName(), 28),
                    firstEmail(c),
                    firstPhone(c),
                    c.organization() == null ? "" : c.organization());
        }
        if (book.size() == 0) {
            out.println("(no contacts)");
        }
        return 0;
    }

    private int cmdShow(List<String> rest, boolean json, PrintStream out, PrintStream err)
            throws IOException {
        if (rest.size() < 2) {
            err.println("usage: vcard show <index|query> <file.vcf | ->");
            return 1;
        }
        String selector = rest.get(0);
        ContactBook book = ContactBook.of(load(rest, false, err).cards());
        Contact found = select(book, selector);
        if (found == null) {
            err.println("no contact matches: " + selector);
            return 1;
        }
        if (json) {
            out.print(ContactBook.of(List.of(book.cards().get(book.contacts().indexOf(found)))).toJson());
            return 0;
        }
        printContact(found, out);
        return 0;
    }

    private int cmdSearch(List<String> rest, boolean json, PrintStream out, PrintStream err)
            throws IOException {
        if (rest.size() < 2) {
            err.println("usage: vcard search <query> <file.vcf | ->");
            return 1;
        }
        String query = rest.get(0);
        ContactBook book = ContactBook.of(load(rest, false, err).cards());
        List<Contact> hits = book.search(query);
        if (json) {
            out.print(jsonArray(hits, book));
            return 0;
        }
        for (Contact c : hits) {
            out.printf("  %-28s %-30s %-18s %s%n",
                    truncate(c.formattedName(), 28), firstEmail(c), firstPhone(c),
                    c.organization() == null ? "" : c.organization());
        }
        out.println(hits.size() + " match(es)");
        return 0;
    }

    private int cmdDedupe(List<String> rest, PrintStream out, PrintStream err) throws IOException {
        ContactBook book = ContactBook.of(load(rest, false, err).cards());
        List<ContactBook.DuplicateGroup> groups = book.duplicateGroups();
        if (groups.isEmpty()) {
            out.println("no duplicates found in " + book.size() + " contact(s)");
            return 0;
        }
        out.println(groups.size() + " duplicate group(s):");
        for (ContactBook.DuplicateGroup group : groups) {
            out.println("  key: " + group.key());
            for (Contact c : group.members()) {
                out.println("    - " + c.formattedName()
                        + (c.emails().isEmpty() ? "" : " <" + c.emails().get(0).value() + ">"));
            }
        }
        return 0;
    }

    private int cmdExport(List<String> rest, boolean json, boolean csv, String outFile,
                          PrintStream out, PrintStream err) throws IOException {
        if (!json && !csv) {
            err.println("usage: vcard export (--json | --csv) [--out FILE] <file.vcf | ->");
            return 1;
        }
        ContactBook book = ContactBook.of(load(rest, false, err).cards());
        String text = json ? book.toJson() : book.toCsv();
        if (outFile != null) {
            Files.writeString(Path.of(outFile), text, StandardCharsets.UTF_8);
            out.println("wrote " + book.size() + " contact(s) to " + outFile);
        } else {
            out.print(text);
        }
        return 0;
    }

    private static Contact select(ContactBook book, String selector) {
        try {
            int index = Integer.parseInt(selector);
            if (index >= 1 && index <= book.contacts().size()) {
                return book.contacts().get(index - 1);
            }
            return null;
        } catch (NumberFormatException ignored) {
            // Not a number: treat as a search query, first hit wins.
        }
        List<Contact> hits = book.search(selector);
        return hits.isEmpty() ? null : hits.get(0);
    }

    private static String jsonArray(List<Contact> hits, ContactBook book) {
        // Rebuild a book from just the hits so the JSON shape stays identical.
        List<VCard> cards = new ArrayList<>();
        for (Contact c : hits) {
            cards.add(book.cards().get(book.contacts().indexOf(c)));
        }
        return ContactBook.of(cards).toJson();
    }

    private static void printContact(Contact c, PrintStream out) {
        out.println("Name:         " + c.formattedName());
        if (!c.givenName().isEmpty() || !c.familyName().isEmpty()) {
            out.println("Structured:   " + String.join(" ",
                    nonEmpty(c.prefix(), c.givenName(), c.additionalNames(),
                            c.familyName(), c.suffix())));
        }
        if (c.nickname() != null) {
            out.println("Nickname:     " + c.nickname());
        }
        if (c.organization() != null) {
            out.println("Organization: " + c.organization());
        }
        if (c.title() != null) {
            out.println("Title:        " + c.title());
        }
        for (Contact.LabeledValue e : c.emails()) {
            out.println("Email" + typesSuffix(e.types()) + ": " + e.value());
        }
        for (Contact.LabeledValue t : c.phones()) {
            out.println("Phone" + typesSuffix(t.types()) + ": " + t.value());
        }
        for (Contact.Address a : c.addresses()) {
            out.println("Address" + typesSuffix(a.types()) + ": "
                    + String.join(", ", nonEmpty(a.street(), a.city(), a.region(),
                            a.postalCode(), a.country())));
        }
        if (c.birthday() != null) {
            out.println("Birthday:     " + c.birthday());
        } else if (c.birthdayRaw() != null) {
            out.println("Birthday:     " + c.birthdayRaw() + " (unparsed)");
        }
        for (String u : c.urls()) {
            out.println("URL:          " + u);
        }
        if (!c.categories().isEmpty()) {
            out.println("Categories:   " + String.join(", ", c.categories()));
        }
        if (c.note() != null) {
            out.println("Note:         " + c.note());
        }
        if (c.uid() != null) {
            out.println("UID:          " + c.uid());
        }
    }

    private static String typesSuffix(List<String> types) {
        return types.isEmpty() ? "" : " (" + String.join(", ", types) + ")";
    }

    private static List<String> nonEmpty(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                out.add(v);
            }
        }
        return out;
    }

    private static String firstEmail(Contact c) {
        return c.emails().isEmpty() ? "" : c.emails().get(0).value();
    }

    private static String firstPhone(Contact c) {
        return c.phones().isEmpty() ? "" : c.phones().get(0).value();
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private void printHelp(PrintStream out) {
        out.println("vcard " + VERSION + " — vCard (RFC 6350) parser and contact toolkit");
        out.println();
        out.println("Usage: vcard <command> [options] <file.vcf | ->");
        out.println();
        out.println("Commands:");
        out.println("  parse    validate a file and report card / error counts");
        out.println("  list     one line per contact (name, email, phone, org)");
        out.println("  show     full detail of one contact, by index or query");
        out.println("  search   contacts matching a name, email or organisation");
        out.println("  dedupe   groups sharing a UID, email or name");
        out.println("  export   write the address book as JSON or CSV");
        out.println();
        out.println("Options:");
        out.println("  --strict   fail on the first malformed construct (parse only)");
        out.println("  --json     machine-readable output (parse, list, show, search, export)");
        out.println("  --csv      CSV output (export only)");
        out.println("  --out FILE write export output to a file instead of stdout");
        out.println("  -          read the .vcf input from stdin");
        out.println();
        out.println("Exit codes: 0 ok, 1 usage / I/O error, 2 validation errors");
    }
}
