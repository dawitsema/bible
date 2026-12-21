#!/usr/bin/env python3
"""Unit tests for tools/usfm_to_sqlite.py."""

import sqlite3
import tempfile
import unittest
from pathlib import Path

from usfm_to_sqlite import clean_usfm_text, import_usfm_to_sqlite, parse_usfm_content


class UsfmToSqliteTests(unittest.TestCase):
    def test_clean_usfm_removes_strongs_footnotes_and_keeps_words(self) -> None:
        raw = r'\w In|strong="H8064"\w* the \w beginning|strong="H7225"\w*\f + \fr 1:1 \ft note\f* God \wj spoke\wj*.'
        self.assertEqual(clean_usfm_text(raw), "In the beginning God spoke.")

    def test_parse_never_renumbers_missing_verse(self) -> None:
        sample = """\\id MAT Test
\\c 17
\\p
\\v 20 Faith moves mountains.
\\v 22 When they gathered in Galilee.
"""
        code, verses, warnings = parse_usfm_content(sample)
        self.assertEqual(code, "MAT")
        self.assertEqual(warnings, [])
        self.assertEqual([v.verse for v in verses], [20, 22])
        self.assertEqual(verses[1].text, "When they gathered in Galilee.")

    def test_import_reports_missing_chapter_and_verse_gaps(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            usfm_dir = Path(tmp) / "usfm"
            usfm_dir.mkdir()
            # 3JN has 1 canonical chapter
            (usfm_dir / "64-3JN.usfm").write_text(
                "\\id 3JN Test\n\\c 1\n\\v 1 Elder to Gaius.\n\\v 3 For I rejoiced.\n",
                encoding="utf-8",
            )
            # JUD has 1 chapter, write empty chapter 2 skipped / missing chapter 1 test with 2JN
            (usfm_dir / "63-2JN.usfm").write_text(
                "\\id 2JN Test\n\\c 1\n\\v 1\n",
                encoding="utf-8",
            )
            db_path = Path(tmp) / "test.db"
            report = import_usfm_to_sqlite(
                input_path=usfm_dir,
                output_db=db_path,
                translation_id="test",
                name="Test Bible",
                short_name="TST",
                language="en",
                copyright_text="Public Domain",
                license_notice="Test license",
                strict=False,
            )
            self.assertIn("3JN 1:2", report.missing_verses)
            self.assertIn("2JN 1:1", report.empty_verses)

            conn = sqlite3.connect(str(db_path))
            try:
                rows = conn.execute("SELECT book_code, chapter, verse, text FROM verses WHERE book_code='3JN'").fetchall()
                self.assertEqual(rows, [("3JN", 1, 1, "Elder to Gaius."), ("3JN", 1, 3, "For I rejoiced.")])
            finally:
                conn.close()


if __name__ == "__main__":
    unittest.main()
