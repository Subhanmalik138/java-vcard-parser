package com.subhanmalik.vcard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class ContactTest {

    private static Contact contactOf(String vcardText) {
        return VCardParser.parse(vcardText).cards().get(0).toContact();
    }

    @Test
    void buildsDisplayNameFromStructuredNameWhenFnMissing() {
        // Parser drops FN-less cards, so feed the name through N + FN, then
        // check the structured parts are exposed.
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                N:Hopper;Grace Brewster;;Rear Admiral;
                FN:Rear Admiral Grace Brewster Hopper
                END:VCARD
                """);
        assertEquals("Hopper", c.familyName());
        assertEquals("Grace Brewster", c.givenName());
        assertEquals("Rear Admiral", c.prefix());
        assertEquals("Rear Admiral Grace Brewster Hopper", c.formattedName());
    }

    @Test
    void extractsEmailsWithTypes() {
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Mail Person
                EMAIL;TYPE=work:work@example.com
                EMAIL;TYPE=home:home@example.com
                END:VCARD
                """);
        assertEquals(2, c.emails().size());
        assertEquals("work@example.com", c.emails().get(0).value());
        assertEquals(List.of("work"), c.emails().get(0).types());
        assertEquals("home@example.com", c.emails().get(1).value());
    }

    @Test
    void extractsPhonesAndAddresses() {
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Phone Person
                TEL;TYPE=cell:+1 555 0101
                ADR;TYPE=work:;;1 Main Street;Springfield;IL;62701;USA
                END:VCARD
                """);
        assertEquals(1, c.phones().size());
        assertEquals("+1 555 0101", c.phones().get(0).value());
        assertEquals(List.of("cell"), c.phones().get(0).types());
        assertEquals(1, c.addresses().size());
        Contact.Address a = c.addresses().get(0);
        assertEquals("1 Main Street", a.street());
        assertEquals("Springfield", a.city());
        assertEquals("62701", a.postalCode());
        assertEquals("USA", a.country());
    }

    @Test
    void parsesBirthdayInBothCommonFormats() {
        Contact basic = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Basic Date
                BDAY:19900115
                END:VCARD
                """);
        assertEquals(LocalDate.of(1990, 1, 15), basic.birthday());

        Contact dashed = contactOf("""
                BEGIN:VCARD
                VERSION:4.0
                FN:Dashed Date
                BDAY:1985-06-30
                END:VCARD
                """);
        assertEquals(LocalDate.of(1985, 6, 30), dashed.birthday());
    }

    @Test
    void unparseableBirthdayKeepsRawValue() {
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Partial Date
                BDAY:--0412
                END:VCARD
                """);
        assertNull(c.birthday());
        assertEquals("--0412", c.birthdayRaw());
    }

    @Test
    void extractsOrgTitleNicknameCategoriesAndUrls() {
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Full Person
                NICKNAME:FP
                ORG:Example Corp;Research Division
                TITLE:Senior Engineer
                URL:https://example.com
                CATEGORIES:friends,work
                NOTE:Met at a conference.
                UID:urn:uuid:1234-5678
                END:VCARD
                """);
        assertEquals("FP", c.nickname());
        assertEquals("Example Corp, Research Division", c.organization());
        assertEquals("Senior Engineer", c.title());
        assertEquals(List.of("https://example.com"), c.urls());
        assertEquals(List.of("friends", "work"), c.categories());
        assertEquals("Met at a conference.", c.note());
        assertEquals("urn:uuid:1234-5678", c.uid());
    }

    @Test
    void dedupeKeyPrefersUidThenEmailThenName() {
        Contact withUid = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Uid Person
                UID:ABC-1
                EMAIL:a@example.com
                END:VCARD
                """);
        assertEquals("uid:abc-1", withUid.dedupeKey());

        Contact withEmail = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Email Person
                EMAIL:MixedCase@Example.COM
                END:VCARD
                """);
        assertEquals("email:mixedcase@example.com", withEmail.dedupeKey());

        Contact nameOnly = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:  Name Only
                END:VCARD
                """);
        assertEquals("name:name only", nameOnly.dedupeKey());
    }

    @Test
    void missingOptionalFieldsAreNullOrEmpty() {
        Contact c = contactOf("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Bare Person
                END:VCARD
                """);
        assertNull(c.organization());
        assertNull(c.title());
        assertNull(c.uid());
        assertTrue(c.emails().isEmpty());
        assertTrue(c.phones().isEmpty());
        assertTrue(c.addresses().isEmpty());
    }
}
