package com.subhanmalik.vcard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class VCardParserTest {

    static final String ADA = """
            BEGIN:VCARD
            VERSION:3.0
            N:Lovelace;Ada;;Dr.;
            FN:Dr. Ada Lovelace
            EMAIL;TYPE=work:ada@analytical.example
            TEL;TYPE=voice,home:+44 20 7946 0000
            ORG:Analytical Engines Ltd
            END:VCARD
            """;

    @Test
    void parsesBasicCard() {
        VCardParser.ParseResult result = VCardParser.parse(ADA);
        assertEquals(1, result.cards().size());
        assertFalse(result.hasErrors());
        VCard card = result.cards().get(0);
        assertEquals("3.0", card.version());
        assertEquals("Dr. Ada Lovelace", card.property("FN").orElseThrow().value());
        assertEquals("Lovelace", card.property("N").orElseThrow().component(0));
        assertEquals("Ada", card.property("N").orElseThrow().component(1));
        assertEquals("Dr.", card.property("N").orElseThrow().component(3));
    }

    @Test
    void parsesMultipleCards() {
        String text = ADA + "\n" + ADA.replace("Ada", "Grace").replace("ada@", "grace@");
        VCardParser.ParseResult result = VCardParser.parse(text);
        assertEquals(2, result.cards().size());
        assertFalse(result.hasErrors());
    }

    @Test
    void unfoldsFoldedLines() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Eliza
                 beth Smith
                NOTE:This is a very long note that was
                  folded across two lines.
                END:VCARD
                """;
        VCard card = VCardParser.parse(text).cards().get(0);
        assertEquals("Elizabeth Smith", card.property("FN").orElseThrow().value());
        assertEquals("This is a very long note that was folded across two lines.",
                card.property("NOTE").orElseThrow().value());
    }

    @Test
    void handlesCrlfLineEndings() {
        String text = ADA.replace("\n", "\r\n");
        VCardParser.ParseResult result = VCardParser.parse(text);
        assertEquals(1, result.cards().size());
        assertFalse(result.hasErrors());
    }

    @Test
    void parsesGroupsAndBareTypeParams() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Grouped Person
                item1.TEL;HOME;VOICE:+1 555 0100
                EMAIL;TYPE="work":g@example.com
                END:VCARD
                """;
        VCard card = VCardParser.parse(text).cards().get(0);
        VCardProperty tel = card.property("TEL").orElseThrow();
        assertEquals("item1", tel.group());
        assertTrue(tel.hasType("home"));
        assertTrue(tel.hasType("voice"));
        assertEquals("work", card.property("EMAIL").orElseThrow().param("TYPE"));
    }

    @Test
    void unescapesTextValues() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Escaped\\; Person
                NOTE:Line one\\nLine two\\\\end\\, done
                END:VCARD
                """;
        VCard card = VCardParser.parse(text).cards().get(0);
        assertEquals("Escaped; Person", card.property("FN").orElseThrow().value());
        assertEquals("Line one\nLine two\\end, done",
                card.property("NOTE").orElseThrow().value());
    }

    @Test
    void propertyNamesAreCaseInsensitive() {
        String text = """
                begin:vcard
                version:4.0
                fn:Lowercase Person
                end:vcard
                """;
        VCardParser.ParseResult result = VCardParser.parse(text);
        assertEquals(1, result.cards().size());
        assertFalse(result.hasErrors());
        assertEquals("4.0", result.cards().get(0).version());
    }

    @Test
    void strictModeRejectsCardWithoutFn() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                EMAIL:no-name@example.com
                END:VCARD
                """;
        assertThrows(VCardParseException.class, () -> VCardParser.parse(text, true));
    }

    @Test
    void tolerantModeDropsCardWithoutFnButReportsIt() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                EMAIL:no-name@example.com
                END:VCARD
                """ + ADA;
        VCardParser.ParseResult result = VCardParser.parse(text, false);
        assertEquals(1, result.cards().size());
        assertTrue(result.hasErrors());
        assertEquals("Dr. Ada Lovelace",
                result.cards().get(0).property("FN").orElseThrow().value());
    }

    @Test
    void strictModeRejectsMissingEnd() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Never Closed
                """;
        assertThrows(VCardParseException.class, () -> VCardParser.parse(text, true));
    }

    @Test
    void tolerantModeReportsUnclosedCard() {
        String text = "BEGIN:VCARD\nVERSION:3.0\nFN:Never Closed\n";
        VCardParser.ParseResult result = VCardParser.parse(text, false);
        assertEquals(0, result.cards().size());
        assertTrue(result.hasErrors());
    }

    @Test
    void tolerantModeSkipsPropertyOutsideCard() {
        String text = "FN:Orphan\n" + ADA;
        VCardParser.ParseResult result = VCardParser.parse(text, false);
        assertEquals(1, result.cards().size());
        assertTrue(result.hasErrors());
    }

    @Test
    void strictModeRejectsPropertyOutsideCard() {
        assertThrows(VCardParseException.class,
                () -> VCardParser.parse("FN:Orphan\n", true));
    }

    @Test
    void strictModeRejectsBeginWithWrongValue() {
        String text = """
                BEGIN:NOTVCARD
                FN:Wrong
                END:VCARD
                """;
        assertThrows(VCardParseException.class, () -> VCardParser.parse(text, true));
    }

    @Test
    void emptyInputParsesToNoCards() {
        VCardParser.ParseResult result = VCardParser.parse("");
        assertEquals(0, result.cards().size());
        assertFalse(result.hasErrors());
    }

    @Test
    void valueSeparatorIgnoresColonsInsideQuotedParams() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Quoted Colon
                URL;TYPE="weird:value":https://example.com/profile
                END:VCARD
                """;
        VCard card = VCardParser.parse(text).cards().get(0);
        assertEquals("https://example.com/profile",
                card.property("URL").orElseThrow().value());
        assertEquals("weird:value",
                card.property("URL").orElseThrow().param("TYPE"));
    }

    @Test
    void blankLinesInsideCardAreIgnored() {
        String text = "BEGIN:VCARD\nVERSION:3.0\n\nFN:Blank Lines\n\nEND:VCARD\n";
        VCardParser.ParseResult result = VCardParser.parse(text);
        assertEquals(1, result.cards().size());
        assertFalse(result.hasErrors());
    }

    @Test
    void adrComponentsSplitCorrectly() {
        String text = """
                BEGIN:VCARD
                VERSION:3.0
                FN:Address Person
                ADR;TYPE=home:;;10 Downing Street;London;;SW1A 2AA;United Kingdom
                END:VCARD
                """;
        VCardProperty adr = VCardParser.parse(text).cards().get(0)
                .property("ADR").orElseThrow();
        List<String> parts = adr.components();
        assertEquals(7, parts.size());
        assertEquals("10 Downing Street", parts.get(2));
        assertEquals("London", parts.get(3));
        assertEquals("United Kingdom", parts.get(6));
    }
}
