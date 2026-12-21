#!/usr/bin/env python3
"""
Tik-Bible USFM-to-SQLite Importer & Validator.

Converts a directory or .zip archive of USFM Scripture files into a standalone
SQLite translation database (.db) ready to be placed in app/src/main/assets/bibles/
with zero Android code changes.

Never renumbers or generates Bible text. Reports missing, duplicate, or damaged
chapters and verses explicitly.
"""

from __future__ import annotations

import argparse
import dataclasses
import html
import os
import re
import sqlite3
import sys
import zipfile
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Tuple


@dataclasses.dataclass(frozen=True)
class CanonicalBook:
    number: int
    code: str
    testament: str  # "OT" or "NT"
    name_en: str
    name_am: str
    chapters: int


CANONICAL_BOOKS: Tuple[CanonicalBook, ...] = (
    CanonicalBook(1, "GEN", "OT", "Genesis", "ኦሪት ዘፍጥረት", 50),
    CanonicalBook(2, "EXO", "OT", "Exodus", "ኦሪት ዘጸአት", 40),
    CanonicalBook(3, "LEV", "OT", "Leviticus", "ኦሪት ዘሌዋውያን", 27),
    CanonicalBook(4, "NUM", "OT", "Numbers", "ኦሪት ዘኍልቍ", 36),
    CanonicalBook(5, "DEU", "OT", "Deuteronomy", "ኦሪት ዘዳግም", 34),
    CanonicalBook(6, "JOS", "OT", "Joshua", "መጽሐፈ ኢያሱ", 24),
    CanonicalBook(7, "JDG", "OT", "Judges", "መጽሐፈ መሳፍንት", 21),
    CanonicalBook(8, "RUT", "OT", "Ruth", "መጽሐፈ ሩት", 4),
    CanonicalBook(9, "1SA", "OT", "1 Samuel", "መጽሐፈ ሳሙኤል ቀዳማዊ", 31),
    CanonicalBook(10, "2SA", "OT", "2 Samuel", "መጽሐፈ ሳሙኤል ካልዕ", 24),
    CanonicalBook(11, "1KI", "OT", "1 Kings", "መጽሐፈ ነገሥት ቀዳማዊ", 22),
    CanonicalBook(12, "2KI", "OT", "2 Kings", "መጽሐፈ ነገሥት ካልዕ", 25),
    CanonicalBook(13, "1CH", "OT", "1 Chronicles", "መጽሐፈ ዜና መዋዕል ቀዳማዊ", 29),
    CanonicalBook(14, "2CH", "OT", "2 Chronicles", "መጽሐፈ ዜና መዋዕል ካልዕ", 36),
    CanonicalBook(15, "EZR", "OT", "Ezra", "መጽሐፈ ዕዝራ", 10),
    CanonicalBook(16, "NEH", "OT", "Nehemiah", "መጽሐፈ ነህምያ", 13),
    CanonicalBook(17, "EST", "OT", "Esther", "መጽሐፈ አስቴር", 10),
    CanonicalBook(18, "JOB", "OT", "Job", "መጽሐፈ ኢዮብ", 42),
    CanonicalBook(19, "PSA", "OT", "Psalms", "መዝሙረ ዳዊት", 150),
    CanonicalBook(20, "PRO", "OT", "Proverbs", "መጽሐፈ ምሳሌ", 31),
    CanonicalBook(21, "ECC", "OT", "Ecclesiastes", "መጽሐፈ መክብብ", 12),
    CanonicalBook(22, "SNG", "OT", "Song of Solomon", "መኃልየ መኃልይ ዘሰሎሞን", 8),
    CanonicalBook(23, "ISA", "OT", "Isaiah", "ትንቢተ ኢሳይያስ", 66),
    CanonicalBook(24, "JER", "OT", "Jeremiah", "ትንቢተ ኤርምያስ", 52),
    CanonicalBook(25, "LAM", "OT", "Lamentations", "ሰቆቃወ ኤርምያስ", 5),
    CanonicalBook(26, "EZK", "OT", "Ezekiel", "ትንቢተ ሕዝቅኤል", 48),
    CanonicalBook(27, "DAN", "OT", "Daniel", "ትንቢተ ዳንኤል", 12),
    CanonicalBook(28, "HOS", "OT", "Hosea", "ትንቢተ ሆሴዕ", 14),
    CanonicalBook(29, "JOL", "OT", "Joel", "ትንቢተ ኢዮኤል", 3),
    CanonicalBook(30, "AMO", "OT", "Amos", "ትንቢተ አሞጽ", 9),
    CanonicalBook(31, "OBA", "OT", "Obadiah", "ትንቢተ አብድዩ", 1),
    CanonicalBook(32, "JON", "OT", "Jonah", "ትንቢተ ዮናስ", 4),
    CanonicalBook(33, "MIC", "OT", "Micah", "ትንቢተ ሚክያስ", 7),
    CanonicalBook(34, "NAM", "OT", "Nahum", "ትንቢተ ናሆም", 3),
    CanonicalBook(35, "HAB", "OT", "Habakkuk", "ትንቢተ ዕንባቆም", 3),
    CanonicalBook(36, "ZEP", "OT", "Zephaniah", "ትንቢተ ሶፎንያስ", 3),
    CanonicalBook(37, "HAG", "OT", "Haggai", "ትንቢተ ሐጌ", 2),
    CanonicalBook(38, "ZEC", "OT", "Zechariah", "ትንቢተ ዘካርያስ", 14),
    CanonicalBook(39, "MAL", "OT", "Malachi", "ትንቢተ ሚልክያስ", 4),
    CanonicalBook(40, "MAT", "NT", "Matthew", "የማቴዎስ ወንጌል", 28),
    CanonicalBook(41, "MRK", "NT", "Mark", "የማርቆስ ወንጌል", 16),
    CanonicalBook(42, "LUK", "NT", "Luke", "የሉቃስ ወንጌል", 24),
    CanonicalBook(43, "JHN", "NT", "John", "የዮሐንስ ወንጌል", 21),
    CanonicalBook(44, "ACT", "NT", "Acts", "የሐዋርያት ሥራ", 28),
    CanonicalBook(45, "ROM", "NT", "Romans", "ወደ ሮሜ ሰዎች", 16),
    CanonicalBook(46, "1CO", "NT", "1 Corinthians", "1ኛ ወደ ቆሮንቶስ ሰዎች", 16),
    CanonicalBook(47, "2CO", "NT", "2 Corinthians", "2ኛ ወደ ቆሮንቶስ ሰዎች", 13),
    CanonicalBook(48, "GAL", "NT", "Galatians", "ወደ ገላትያ ሰዎች", 6),
    CanonicalBook(49, "EPH", "NT", "Ephesians", "ወደ ኤፌሶን ሰዎች", 6),
    CanonicalBook(50, "PHP", "NT", "Philippians", "ወደ ፊልጵስዩስ ሰዎች", 4),
    CanonicalBook(51, "COL", "NT", "Colossians", "ወደ ቆላስይስ ሰዎች", 4),
    CanonicalBook(52, "1TH", "NT", "1 Thessalonians", "1ኛ ወደ ተሰሎንቄ ሰዎች", 5),
    CanonicalBook(53, "2TH", "NT", "2 Thessalonians", "2ኛ ወደ ተሰሎንቄ ሰዎች", 3),
    CanonicalBook(54, "1TI", "NT", "1 Timothy", "1ኛ ወደ ጢሞቴዎስ", 6),
    CanonicalBook(55, "2TI", "NT", "2 Timothy", "2ኛ ወደ ጢሞቴዎስ", 4),
    CanonicalBook(56, "TIT", "NT", "Titus", "ወደ ቲቶ", 3),
    CanonicalBook(57, "PHM", "NT", "Philemon", "ወደ ፊልሞና", 1),
    CanonicalBook(58, "HEB", "NT", "Hebrews", "ወደ ዕብራውያን", 13),
    CanonicalBook(59, "JAS", "NT", "James", "የያዕቆብ መልእክት", 5),
    CanonicalBook(60, "1PE", "NT", "1 Peter", "1ኛ የጴጥሮስ መልእክት", 5),
    CanonicalBook(61, "2PE", "NT", "2 Peter", "2ኛ የጴጥሮስ መልእክት", 3),
    CanonicalBook(62, "1JN", "NT", "1 John", "1ኛ የዮሐንስ መልእክት", 5),
    CanonicalBook(63, "2JN", "NT", "2 John", "2ኛ የዮሐንስ መልእክት", 1),
    CanonicalBook(64, "3JN", "NT", "3 John", "3ኛ የዮሐንስ መልእክት", 1),
    CanonicalBook(65, "JUD", "NT", "Jude", "የይሁዳ መልእክት", 1),
    CanonicalBook(66, "REV", "NT", "Revelation", "የዮሐንስ ራእይ", 22),
)

CANONICAL_BY_CODE: Dict[str, CanonicalBook] = {b.code: b for b in CANONICAL_BOOKS}

FOOTNOTE_RE = re.compile(r"\\f\b.*?\\f\*", re.DOTALL)
XREF_RE = re.compile(r"\\x\b.*?\\x\*", re.DOTALL)
WORD_ATTR_RE = re.compile(r"\\w\s+([^|\\]+)\|[^\\]*\\w\*")
WORD_SIMPLE_RE = re.compile(r"\\w\s+([^\\]+)\\w\*")
INLINE_PLUS_RE = re.compile(r"\\\+[a-z0-9]+\*?")
INLINE_TAG_RE = re.compile(
    r"\\(?:wj|add|nd|tl|qt|bk|k|lit|pn|qs|qac|ord|sig|sls|wa|wg|wh|it|bd|bdit|em|sc|sup|no)\*?"
)
BLOCK_BREAK_TAG_RE = re.compile(r"\\(?:p|m|po|pr|cls|pmo|pm|pmc|pmr|pi\d*|mi|nb|q\d*|qr|qc|qd|qm\d*|b)\b")
ANY_MARKER_RE = re.compile(r"\\[a-zA-Z0-9+]+\*?")


@dataclasses.dataclass
class ParsedVerse:
    book_code: str
    chapter: int
    verse: int
    verse_label: str
    text: str
    heading: Optional[str]


@dataclasses.dataclass
class ValidationReport:
    books_imported: List[str]
    skipped_books: List[str]
    missing_chapters: List[str]
    missing_verses: List[str]
    duplicate_verses: List[str]
    empty_verses: List[str]
    verse_count: int
    chapter_count: int

    def has_critical_errors(self) -> bool:
        return bool(self.missing_chapters or self.duplicate_verses or self.empty_verses or self.verse_count == 0)


def clean_usfm_text(raw: str) -> str:
    text = FOOTNOTE_RE.sub("", raw)
    text = XREF_RE.sub("", text)
    text = WORD_ATTR_RE.sub(r"\1", text)
    text = WORD_SIMPLE_RE.sub(r"\1", text)
    text = INLINE_PLUS_RE.sub("", text)
    text = INLINE_TAG_RE.sub("", text)
    text = BLOCK_BREAK_TAG_RE.sub(" ", text)
    text = ANY_MARKER_RE.sub(" ", text)
    text = html.unescape(text)
    text = re.sub(r"\s+", " ", text).strip()
    return text


def parse_usfm_content(content: str) -> Tuple[Optional[str], List[ParsedVerse], List[str]]:
    """
    Parse a single USFM book text without renumbering or generating verses.
    Returns (book_code, verses, warnings).
    """
    warnings: List[str] = []
    book_code: Optional[str] = None
    current_chapter: Optional[int] = None
    pending_heading: Optional[str] = None
    verses: List[ParsedVerse] = []

    # Normalize line endings and tokenize around USFM tags
    normalized = content.replace("\r\n", "\n").replace("\r", "\n")

    # Replace footnotes/cross-refs with a sentinel so we can tell intentional manuscript-note omissions
    # apart from genuinely damaged empty verses, while never emitting footnote prose as Scripture.
    normalized = FOOTNOTE_RE.sub(" __USFM_FOOTNOTE__ ", normalized)
    normalized = XREF_RE.sub("", normalized)

    # Split into lines and process tags sequentially
    current_verse_label: Optional[str] = None
    current_verse_num: Optional[int] = None
    current_verse_chunks: List[str] = []

    def flush_verse() -> None:
        nonlocal current_verse_label, current_verse_num, current_verse_chunks, pending_heading
        if current_verse_num is not None and current_chapter is not None and book_code is not None:
            raw_joined = " ".join(current_verse_chunks)
            had_footnote = "__USFM_FOOTNOTE__" in raw_joined
            cleaned = clean_usfm_text(raw_joined.replace("__USFM_FOOTNOTE__", " "))
            if not cleaned and had_footnote:
                warnings.append(
                    f"{book_code} {current_chapter}:{current_verse_label} omitted in main text (footnote-only manuscript note)"
                )
            else:
                verses.append(
                    ParsedVerse(
                        book_code=book_code,
                        chapter=current_chapter,
                        verse=current_verse_num,
                        verse_label=current_verse_label or str(current_verse_num),
                        text=cleaned,
                        heading=pending_heading,
                    )
                )
            pending_heading = None
        current_verse_label = None
        current_verse_num = None
        current_verse_chunks = []

    # Ensure \c and \v always start on clean boundaries even when inline
    token_stream = re.sub(r"(?<!\n)(\\(?:id|c|v|s\d?|ms\d?|mr|r|d|sp)\b)", r"\n\1", normalized)

    for raw_line in token_stream.splitlines():
        line = raw_line.strip()
        if not line:
            continue

        if line.startswith("\\id "):
            parts = line.split()
            if len(parts) >= 2:
                book_code = parts[1].upper()
            continue

        if re.match(r"^\\(?:ide|h|toc\d?|mt\d?|imt\d?|iot|io\d?|ip|is\d?|cl|rem)\b", line):
            continue

        m_chap = re.match(r"^\\c\s+(\d+)(?:\s+(.*))?$", line)
        if m_chap:
            flush_verse()
            current_chapter = int(m_chap.group(1))
            pending_heading = None
            continue

        m_heading = re.match(r"^\\(?:s\d?|ms\d?)\s+(.+)$", line)
        if m_heading:
            flush_verse()
            h_clean = clean_usfm_text(m_heading.group(1))
            if h_clean:
                pending_heading = h_clean if not pending_heading else f"{pending_heading} — {h_clean}"
            continue

        if re.match(r"^\\(?:r|mr|d|sp)\b", line):
            # Descriptive psalm title (\d) or speaker (\sp) - prepend to next verse if \d
            if line.startswith("\\d ") and current_chapter is not None:
                d_text = clean_usfm_text(line[3:])
                if d_text:
                    pending_heading = d_text if not pending_heading else f"{pending_heading} — {d_text}"
            continue

        m_verse = re.match(r"^\\v\s+(\d+(?:-\d+)?[a-zA-Z]?)\s*(.*)$", line)
        if m_verse:
            flush_verse()
            if current_chapter is None:
                warnings.append(f"{book_code or 'UNK'}: verse {m_verse.group(1)} appeared before any \\c chapter marker")
                continue
            label = m_verse.group(1)
            m_num = re.match(r"^(\d+)", label)
            if not m_num:
                warnings.append(f"{book_code or 'UNK'} ch {current_chapter}: unparseable verse label '{label}'")
                continue
            current_verse_label = label
            current_verse_num = int(m_num.group(1))
            rest = m_verse.group(2)
            if rest:
                current_verse_chunks.append(rest)
            continue

        # Any other content line (e.g. \p, \q1, continuation text)
        if current_verse_num is not None:
            current_verse_chunks.append(line)

    flush_verse()
    return book_code, verses, warnings


def validate_books(
    parsed_by_book: Dict[str, List[ParsedVerse]],
    extra_warnings: List[str],
) -> ValidationReport:
    missing_chapters: List[str] = []
    missing_verses: List[str] = list(extra_warnings)
    duplicate_verses: List[str] = []
    empty_verses: List[str] = []
    total_chapters = 0
    total_verses = 0

    for code, verses in parsed_by_book.items():
        canon = CANONICAL_BY_CODE[code]
        chapters_map: Dict[int, List[ParsedVerse]] = {}
        seen_keys = set()
        for v in verses:
            key = (v.chapter, v.verse_label)
            if key in seen_keys:
                duplicate_verses.append(f"{code} {v.chapter}:{v.verse_label}")
            seen_keys.add(key)
            if not v.text.strip():
                empty_verses.append(f"{code} {v.chapter}:{v.verse_label}")
            chapters_map.setdefault(v.chapter, []).append(v)

        for ch in range(1, canon.chapters + 1):
            if ch not in chapters_map:
                missing_chapters.append(f"{code} {ch}")
                continue
            total_chapters += 1
            ch_verses = chapters_map[ch]
            total_verses += len(ch_verses)
            present_nums = set()
            for v in ch_verses:
                if "-" in v.verse_label:
                    parts = v.verse_label.split("-", 1)
                    try:
                        start_v = int(re.match(r"\d+", parts[0]).group(0))
                        end_v = int(re.match(r"\d+", parts[1]).group(0))
                        for n in range(start_v, end_v + 1):
                            present_nums.add(n)
                    except Exception:
                        present_nums.add(v.verse)
                else:
                    present_nums.add(v.verse)
            if present_nums:
                max_v = max(present_nums)
                for expected_v in range(1, max_v + 1):
                    if expected_v not in present_nums:
                        missing_verses.append(f"{code} {ch}:{expected_v}")

    return ValidationReport(
        books_imported=sorted(parsed_by_book.keys(), key=lambda c: CANONICAL_BY_CODE[c].number),
        skipped_books=[],
        missing_chapters=missing_chapters,
        missing_verses=missing_verses,
        duplicate_verses=duplicate_verses,
        empty_verses=empty_verses,
        verse_count=total_verses,
        chapter_count=total_chapters,
    )


def iter_usfm_sources(input_path: Path) -> Iterable[Tuple[str, str]]:
    if input_path.is_dir():
        for p in sorted(input_path.rglob("*.usfm")):
            yield p.name, p.read_text(encoding="utf-8", errors="replace")
    elif input_path.is_file() and input_path.suffix.lower() == ".zip":
        with zipfile.ZipFile(input_path, "r") as zf:
            for name in sorted(zf.namelist()):
                if name.lower().endswith(".usfm"):
                    yield name, zf.read(name).decode("utf-8", errors="replace")
    else:
        raise FileNotFoundError(f"Unsupported input path (expected directory or .zip): {input_path}")


def import_usfm_to_sqlite(
    input_path: Path,
    output_db: Path,
    translation_id: str,
    name: str,
    short_name: str,
    language: str,
    copyright_text: str,
    license_notice: str,
    strict: bool = False,
) -> ValidationReport:
    parsed_by_book: Dict[str, List[ParsedVerse]] = {}
    skipped: List[str] = []
    warnings: List[str] = []

    for filename, content in iter_usfm_sources(input_path):
        book_code, verses, book_warnings = parse_usfm_content(content)
        warnings.extend(book_warnings)
        if not book_code or book_code not in CANONICAL_BY_CODE:
            skipped.append(f"{filename} ({book_code or 'no-id'})")
            continue
        parsed_by_book[book_code] = verses

    report = validate_books(parsed_by_book, warnings)
    report.skipped_books = skipped

    if strict and report.has_critical_errors():
        raise ValueError(
            f"Strict validation failed: missing_chapters={len(report.missing_chapters)}, "
            f"duplicates={len(report.duplicate_verses)}, empty={len(report.empty_verses)}"
        )

    output_db.parent.mkdir(parents=True, exist_ok=True)
    if output_db.exists():
        output_db.unlink()

    conn = sqlite3.connect(str(output_db))
    try:
        cur = conn.cursor()
        cur.executescript(
            """
            PRAGMA journal_mode = OFF;
            PRAGMA synchronous = OFF;

            CREATE TABLE metadata (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );

            CREATE TABLE books (
                book_number INTEGER PRIMARY KEY,
                usfm_code TEXT NOT NULL UNIQUE,
                testament TEXT NOT NULL,
                name_en TEXT NOT NULL,
                name_am TEXT NOT NULL,
                chapter_count INTEGER NOT NULL
            );

            CREATE TABLE verses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_code TEXT NOT NULL,
                chapter INTEGER NOT NULL,
                verse INTEGER NOT NULL,
                verse_label TEXT NOT NULL,
                text TEXT NOT NULL,
                heading TEXT,
                search_text TEXT NOT NULL
            );

            CREATE INDEX idx_verses_lookup ON verses(book_code, chapter, verse);
            CREATE INDEX idx_verses_book ON verses(book_code);
            """
        )

        testaments = {CANONICAL_BY_CODE[c].testament for c in report.books_imported}
        coverage = "OT_NT" if testaments == {"OT", "NT"} else ("NT" if testaments == {"NT"} else "OT")

        meta_rows = [
            ("schema_version", "1"),
            ("translation_id", translation_id),
            ("name", name),
            ("short_name", short_name),
            ("language", language),
            ("copyright", copyright_text),
            ("license_notice", license_notice),
            ("testament_coverage", coverage),
            ("book_count", str(len(report.books_imported))),
            ("chapter_count", str(report.chapter_count)),
            ("verse_count", str(report.verse_count)),
        ]
        cur.executemany("INSERT INTO metadata(key, value) VALUES (?, ?)", meta_rows)

        book_rows = []
        verse_rows = []
        for code in report.books_imported:
            canon = CANONICAL_BY_CODE[code]
            actual_chapters = len({v.chapter for v in parsed_by_book[code]})
            book_rows.append((canon.number, canon.code, canon.testament, canon.name_en, canon.name_am, actual_chapters))
            for v in parsed_by_book[code]:
                verse_rows.append(
                    (
                        v.book_code,
                        v.chapter,
                        v.verse,
                        v.verse_label,
                        v.text,
                        v.heading,
                        v.text.lower(),
                    )
                )

        cur.executemany(
            "INSERT INTO books(book_number, usfm_code, testament, name_en, name_am, chapter_count) VALUES (?, ?, ?, ?, ?, ?)",
            book_rows,
        )
        cur.executemany(
            "INSERT INTO verses(book_code, chapter, verse, verse_label, text, heading, search_text) VALUES (?, ?, ?, ?, ?, ?, ?)",
            verse_rows,
        )
        conn.commit()
    finally:
        conn.close()

    return report


def main() -> int:
    parser = argparse.ArgumentParser(description="Convert USFM Bible files into a Tik-Bible SQLite database.")
    parser.add_argument("--input", required=True, type=Path, help="Directory or .zip containing .usfm files")
    parser.add_argument("--output", required=True, type=Path, help="Output .db file path")
    parser.add_argument("--id", required=True, dest="translation_id", help="Translation ID (e.g. amh1962_nt, web)")
    parser.add_argument("--name", required=True, help="Display name")
    parser.add_argument("--short-name", required=True, help="Short code (e.g. AMH 1962, WEB)")
    parser.add_argument("--language", required=True, help="ISO language code (e.g. am, en)")
    parser.add_argument("--copyright", required=True, help="Full copyright statement from source")
    parser.add_argument("--license-notice", required=True, help="Full license / permissions notice")
    parser.add_argument("--strict", action="store_true", help="Exit non-zero if critical validation errors exist")
    args = parser.parse_args()

    report = import_usfm_to_sqlite(
        input_path=args.input,
        output_db=args.output,
        translation_id=args.translation_id,
        name=args.name,
        short_name=args.short_name,
        language=args.language,
        copyright_text=args.copyright,
        license_notice=args.license_notice,
        strict=args.strict,
    )

    print(f"Imported '{args.translation_id}' -> {args.output}")
    print(f"  Books ({len(report.books_imported)}): {', '.join(report.books_imported)}")
    print(f"  Chapters: {report.chapter_count}, Verses: {report.verse_count}")
    if report.skipped_books:
        print(f"  Skipped non-66-canon files ({len(report.skipped_books)}): {', '.join(report.skipped_books)}")
    if report.missing_chapters:
        print(f"  Missing chapters ({len(report.missing_chapters)}): {', '.join(report.missing_chapters)}")
    if report.duplicate_verses:
        print(f"  Duplicate verses ({len(report.duplicate_verses)}): {', '.join(report.duplicate_verses[:20])}")
    if report.empty_verses:
        print(f"  Empty verses ({len(report.empty_verses)}): {', '.join(report.empty_verses[:20])}")
    if report.missing_verses:
        print(f"  Verse gaps / warnings ({len(report.missing_verses)}): {', '.join(report.missing_verses[:25])}")
        if len(report.missing_verses) > 25:
            print(f"    ... and {len(report.missing_verses) - 25} more (expected in critical-text editions such as omitted bracketed verses)")

    return 1 if (args.strict and report.has_critical_errors()) else 0


if __name__ == "__main__":
    sys.exit(main())
