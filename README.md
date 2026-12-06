# vCard Parser CLI

A zero-dependency Java 17 toolkit for **vCard (.vcf) contact files** (RFC 6350,
vCard 3.0 / 4.0): parse, validate, search, dedupe and export address books
from the command line.

## Why this exists

Every phone, email client and CRM on the planet speaks vCard — and every one
of them writes it slightly differently. Folded lines, grouped properties
(`item1.TEL`), bare `;HOME` parameters, quoted parameter values, escaped
semicolons in names: a naive line-split parser chokes on all of it. This
tool parses the format properly and gives you the contact list back in a
form you can actually use.

## Design decisions

- **Hand-rolled parser, zero dependencies.** The interesting work *is* the
  parsing — line unfolding, quoted parameter values, TEXT unescaping — so
  there is no library doing it for us. The only test dependency is JUnit 5.
- **Strict vs tolerant mode.** Real-world `.vcf` exports are messy. Tolerant
  mode (the default) skips broken lines and broken cards and reports them,
  so one bad card never loses the rest of the address book. `--strict`
  fails on the first problem, for CI gates.
- **Round-trip fidelity.** A parsed card can be written back to vCard text
  (75-character folding, escaping, structured `N`/`ADR` components) and
  re-parsed to an identical card — covered by tests, because an export
  tool that corrupts data is worse than no tool.
- **Duplicate detection is a union-find, not a single key.** Two contacts
  are duplicates when they share a UID *or* any email address, so a card
  that matches on email but carries a different UID is still caught.

## Usage

```bash
./build.sh            # compile, produces out/vcard-parser.jar
java -jar out/vcard-parser.jar <command> [options] <file.vcf | ->
```

| Command | What it does |
| --- | --- |
| `parse [--strict] [--json] <file>` | Validate a file; report card and error counts (exit 2 on errors) |
| `list [--json] <file>` | One line per contact: name, email, phone, organisation |
| `show <index\|query> <file>` | Full detail of one contact |
| `search <query> [--json] <file>` | Contacts matching a name, email or organisation |
| `dedupe <file>` | Groups sharing a UID, email or name |
| `export (--json \| --csv) [--out FILE] <file>` | Write the address book as JSON or CSV |

`-` reads the `.vcf` input from stdin. Exit codes: `0` ok, `1` usage / I/O
error, `2` validation errors.

### Examples

```bash
# Validate an export from your phone
java -jar out/vcard-parser.jar parse contacts.vcf

# Find everyone at a company
java -jar out/vcard-parser.jar search "Analytical Engines" contacts.vcf

# Spot the duplicate entries before importing into a CRM
java -jar out/vcard-parser.jar dedupe contacts.vcf

# Convert an address book to CSV for a spreadsheet
java -jar out/vcard-parser.jar export --csv --out contacts.csv contacts.vcf

# Pipe straight from stdin
cat contacts.vcf | java -jar out/vcard-parser.jar list -
```

## What it parses

- vCard 3.0 and 4.0, CRLF / LF / CR line endings
- Line unfolding (continuation lines starting with a space or tab)
- Property groups (`item1.TEL`), parameters including quoted values
  (`TYPE="work voice"`) and the bare vCard 3.0 form (`TEL;HOME;VOICE:`)
- TEXT unescaping (`\\`, `\n`, `\,`, `\;`) and structured values
  (`N`, `ADR`, `ORG`, `CATEGORIES`)
- Structured name parts, typed emails/phones/addresses, organisation,
  title, birthday (`19900115` and `1990-01-15`), URLs, categories, notes,
  UIDs

## Tests

```bash
./build.sh test     # 59 JUnit 5 tests
```

Coverage: parser edge cases (folding, quoting, strict/tolerant behaviour),
contact normalisation, writer round-trips, duplicate detection, JSON/CSV
export, and the full CLI surface.

## Tech stack

- Java 17, no runtime dependencies
- JUnit 5 (test only, via the standalone console jar)
- Build: plain `javac` + `jar` — see `build.sh`, no Maven/Gradle needed

## License

MIT — see [LICENSE](LICENSE).
