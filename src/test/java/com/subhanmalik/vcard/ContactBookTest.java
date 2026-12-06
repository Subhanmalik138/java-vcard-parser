package com.subhanmalik.vcard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ContactBookTest {

    static final String BOOK = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Ada Lovelace
            EMAIL;TYPE=work:ada@analytical.example
            TEL:+44 20 7946 0000
            ORG:Analytical Engines Ltd
            UID:ada-1
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            FN:Grace Hopper
            EMAIL;TYPE=work:grace@navy.example
            ORG:US Navy
            UID:grace-1
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            FN:Ada Byron
            EMAIL;TYPE=work:ADA@analytical.example
            ORG:Analytical Engines Ltd
            END:VCARD
            """;

    @Test
    void parsesBookSize() {
        assertEquals(3, ContactBook.parse(BOOK, false).size());
    }

    @Test
    void searchMatchesNameCaseInsensitively() {
        List<Contact> hits = ContactBook.parse(BOOK, false).search("ADA");
        assertEquals(2, hits.size());
    }

    @Test
    void searchMatchesEmailAndOrganisation() {
        ContactBook book = ContactBook.parse(BOOK, false);
        assertEquals(1, book.search("navy.example").size());
        assertEquals(2, book.search("Analytical").size());
        assertEquals(1, book.search("Hopper").size());
    }

    @Test
    void searchReturnsNothingForUnknownQuery() {
        assertTrue(ContactBook.parse(BOOK, false).search("zzz-no-such-person").isEmpty());
    }

    @Test
    void duplicateGroupsFoundByEmailIgnoringCase() {
        ContactBook book = ContactBook.parse(BOOK, false);
        List<ContactBook.DuplicateGroup> groups = book.duplicateGroups();
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).members().size());
        assertEquals("email:ada@analytical.example", groups.get(0).key());
        assertEquals("Ada Lovelace", groups.get(0).members().get(0).formattedName());
        assertEquals("Ada Byron", groups.get(0).members().get(1).formattedName());
    }

    @Test
    void duplicateGroupsFoundByUid() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:First Copy
                UID:shared-uid
                END:VCARD
                BEGIN:VCARD
                VERSION:3.0
                FN:Second Copy
                UID:shared-uid
                END:VCARD
                """;
        List<ContactBook.DuplicateGroup> groups = ContactBook.parse(text, false).duplicateGroups();
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).members().size());
        assertEquals("uid:shared-uid", groups.get(0).key());
    }

    @Test
    void noDuplicatesWhenAllUnique() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:One
                EMAIL:one@example.com
                END:VCARD
                BEGIN:VCARD
                VERSION:3.0
                FN:Two
                EMAIL:two@example.com
                END:VCARD
                """;
        assertTrue(ContactBook.parse(text, false).duplicateGroups().isEmpty());
    }

    @Test
    void jsonExportContainsAllContacts() {
        String json = ContactBook.parse(BOOK, false).toJson();
        assertTrue(json.contains("\"name\": \"Ada Lovelace\""));
        assertTrue(json.contains("\"name\": \"Grace Hopper\""));
        assertTrue(json.contains("\"value\": \"ada@analytical.example\""));
        assertTrue(json.contains("\"organization\": \"Analytical Engines Ltd\""));
        assertTrue(json.startsWith("["));
        assertTrue(json.trim().endsWith("]"));
    }

    @Test
    void jsonExportEscapesQuotesAndNewlines() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Quote "Person"
                NOTE:line one\\nline two
                END:VCARD
                """;
        String json = ContactBook.parse(text, false).toJson();
        assertTrue(json.contains("Quote \\\"Person\\\""));
    }

    @Test
    void csvExportHasHeaderAndQuotedFields() {
        String json = ContactBook.parse(BOOK, false).toCsv();
        String[] lines = json.split("\n");
        assertEquals("name,given_name,family_name,emails,phones,organization,title,birthday", lines[0]);
        assertEquals(4, lines.length); // header + 3 contacts
        assertTrue(lines[1].startsWith("Ada Lovelace,"));
        assertTrue(lines[1].contains("ada@analytical.example"));
    }

    @Test
    void csvExportQuotesFieldsContainingCommas() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Comma, Person
                ORG:Big, Corp
                END:VCARD
                """;
        String csv = ContactBook.parse(text, false).toCsv();
        assertTrue(csv.contains("\"Comma, Person\""));
        assertTrue(csv.contains("\"Big, Corp\""));
    }

    @Test
    void emptyBookExportsEmptyCollections() {
        ContactBook book = ContactBook.parse("", false);
        assertEquals("[\n]\n", book.toJson());
        assertEquals("name,given_name,family_name,emails,phones,organization,title,birthday\n",
                book.toCsv());
    }
}
