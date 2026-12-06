package com.subhanmalik.vcard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class VCardWriterTest {

    @Test
    void roundTripPreservesEveryProperty() {
        String text = VCardParserTest.ADA;
        VCard original = VCardParser.parse(text).cards().get(0);
        String written = VCardWriter.write(original);
        VCard reparsed = VCardParser.parse(written).cards().get(0);

        List<VCardProperty> a = original.properties();
        List<VCardProperty> b = reparsed.properties();
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).name(), b.get(i).name());
            assertEquals(a.get(i).value(), b.get(i).value());
            assertEquals(a.get(i).params(), b.get(i).params());
        }
    }

    @Test
    void foldedLinesNeverExceed75Characters() {
        String longNote = "word ".repeat(40).trim();
        VCard card = VCardParser.parse("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Fold Person
                NOTE:%s
                END:VCARD
                """.formatted(longNote)).cards().get(0);
        String written = VCardWriter.write(card);
        for (String line : written.split("\r\n")) {
            assertTrue(line.length() <= 75, "line too long: " + line.length());
        }
        // And the folded text still parses back to the same note.
        VCard reparsed = VCardParser.parse(written).cards().get(0);
        assertEquals(longNote, reparsed.property("NOTE").orElseThrow().value());
    }

    @Test
    void escapesSpecialCharactersOnWrite() {
        VCard card = VCardParser.parse("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Semi; Colon, Person
                NOTE:back\\slash and\\nnew line
                END:VCARD
                """).cards().get(0);
        String written = VCardWriter.write(card);
        assertTrue(written.contains("FN:Semi\\; Colon\\, Person"));
        VCard reparsed = VCardParser.parse(written).cards().get(0);
        assertEquals("Semi; Colon, Person", reparsed.property("FN").orElseThrow().value());
        assertEquals("back\\slash and\nnew line",
                reparsed.property("NOTE").orElseThrow().value());
    }

    @Test
    void structuredNameRoundTripsWithEscapedSeparator() {
        VCard card = VCardParser.parse("""
                BEGIN:VCARD
                VERSION:3.0
                FN:Weird Name
                N:O\\;Brien;Mary;;;
                END:VCARD
                """).cards().get(0);
        String written = VCardWriter.write(card);
        VCard reparsed = VCardParser.parse(written).cards().get(0);
        assertEquals("O;Brien", reparsed.property("N").orElseThrow().component(0));
        assertEquals("Mary", reparsed.property("N").orElseThrow().component(1));
    }

    @Test
    void versionIsWrittenFirstAfterBegin() {
        VCard card = VCardParser.parse(VCardParserTest.ADA).cards().get(0);
        String written = VCardWriter.write(card);
        assertTrue(written.startsWith("BEGIN:VCARD\r\nVERSION:3.0\r\n"));
        assertTrue(written.endsWith("END:VCARD\r\n"));
    }

    @Test
    void missingVersionDefaultsTo30() {
        VCard card = VCardParser.parse("""
                BEGIN:VCARD
                FN:No Version
                END:VCARD
                """).cards().get(0);
        assertTrue(VCardWriter.write(card).contains("VERSION:3.0"));
    }
}
