package com.subhanmalik.vcard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

    @TempDir
    Path tmp;

    private Path writeBook() throws Exception {
        Path file = tmp.resolve("contacts.vcf");
        Files.writeString(file, ContactBookTest.BOOK, StandardCharsets.UTF_8);
        return file;
    }

    private record Run(int code, String out, String err) {
    }

    private Run run(String... args) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        int code = new Main().run(args,
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));
        return new Run(code,
                outBytes.toString(StandardCharsets.UTF_8),
                errBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void parseReportsCardAndErrorCounts() throws Exception {
        Run r = run("parse", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("cards:  3"));
        assertTrue(r.out().contains("errors: 0"));
    }

    @Test
    void parseWithErrorsExits2() throws Exception {
        Path file = tmp.resolve("bad.vcf");
        Files.writeString(file, "FN:Orphan\n" + ContactBookTest.BOOK, StandardCharsets.UTF_8);
        Run r = run("parse", file.toString());
        assertEquals(2, r.code());
        assertTrue(r.out().contains("cards:  3"));
        assertTrue(r.out().contains("errors: 1"));
    }

    @Test
    void parseJsonShape() throws Exception {
        Run r = run("parse", "--json", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("\"cards\": 3"));
        assertTrue(r.out().contains("\"errors\": 0"));
    }

    @Test
    void listShowsAllContacts() throws Exception {
        Run r = run("list", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("Ada Lovelace"));
        assertTrue(r.out().contains("Grace Hopper"));
        assertTrue(r.out().contains("Ada Byron"));
    }

    @Test
    void searchFiltersContacts() throws Exception {
        Run r = run("search", "hopper", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("Grace Hopper"));
        assertTrue(r.out().contains("1 match(es)"));
    }

    @Test
    void showByIndexPrintsDetail() throws Exception {
        Run r = run("show", "2", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("Name:         Grace Hopper"));
        assertTrue(r.out().contains("grace@navy.example"));
        assertTrue(r.out().contains("Organization: US Navy"));
    }

    @Test
    void showByQueryFindsFirstHit() throws Exception {
        Run r = run("show", "ada", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("Ada Lovelace"));
    }

    @Test
    void showUnknownSelectorExits1() throws Exception {
        Run r = run("show", "nobody-here", writeBook().toString());
        assertEquals(1, r.code());
        assertTrue(r.err().contains("no contact matches"));
    }

    @Test
    void dedupeReportsGroups() throws Exception {
        Run r = run("dedupe", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("1 duplicate group(s)"));
        assertTrue(r.out().contains("Ada Lovelace"));
        assertTrue(r.out().contains("Ada Byron"));
    }

    @Test
    void exportJsonWritesToFile() throws Exception {
        Path outFile = tmp.resolve("out.json");
        Run r = run("export", "--json", "--out", outFile.toString(), writeBook().toString());
        assertEquals(0, r.code());
        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("\"name\": \"Ada Lovelace\""));
        assertTrue(content.contains("\"name\": \"Grace Hopper\""));
    }

    @Test
    void exportCsvToStdout() throws Exception {
        Run r = run("export", "--csv", writeBook().toString());
        assertEquals(0, r.code());
        assertTrue(r.out().startsWith("name,given_name,family_name,emails,phones,organization,title,birthday"));
        assertTrue(r.out().contains("Grace Hopper"));
    }

    @Test
    void unknownCommandExits1() {
        Run r = run("frobnicate");
        assertEquals(1, r.code());
        assertTrue(r.err().contains("unknown command"));
    }

    @Test
    void missingFileExits1() {
        Run r = run("list", tmp.resolve("does-not-exist.vcf").toString());
        assertEquals(1, r.code());
        assertTrue(r.err().contains("no such file"));
    }

    @Test
    void helpAndVersionExit0() {
        assertEquals(0, run("--help").code());
        assertEquals(0, run().code()); // no args prints help
        Run v = run("--version");
        assertEquals(0, v.code());
        assertTrue(v.out().contains("vcard " + Main.VERSION));
    }

    @Test
    void strictModeExits2OnBadInput() throws Exception {
        Path file = tmp.resolve("bad.vcf");
        Files.writeString(file, "BEGIN:VCARD\nVERSION:3.0\nEMAIL:x@example.com\nEND:VCARD\n",
                StandardCharsets.UTF_8);
        Run r = run("parse", "--strict", file.toString());
        assertEquals(2, r.code());
    }
}
