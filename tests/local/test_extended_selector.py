"""Exercise the actual Android SQLite predicate with synthetic student rows."""
import itertools
from pathlib import Path
import re
import sqlite3
import unittest


class ExtendedSelector(unittest.TestCase):
    def test_every_consent_combination(self):
        source = (Path(__file__).resolve().parents[2] /
                  "app/src/main/java/com/tridev/studysaathi/family/DigitalStudyOutbox.java")
        expression = source.read_text().split("String EXTENDED_SCOPE =", 1)[1].split(";", 1)[0]
        sql = "".join(re.findall(r'"([^"]*)"', expression))
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.execute("CREATE TABLE queue(student TEXT, table_name TEXT)")
        tables = ("student_profiles", "lesson_progress", "school_books",
                  "school_book_chapter_pages", "quiz_attempts", "smart_exam_results", "unknown")
        db.executemany("INSERT INTO queue VALUES (?,?)", itertools.product(("a", "b"), tables))
        for curriculum, content, quiz, exam in itertools.product((0, 1), repeat=4):
            args = (curriculum, curriculum, content, quiz, exam)
            rows = db.execute("SELECT * FROM queue q WHERE 1" + sql, ("a", *map(str, args)))
            expected = [("a", table) for table, enabled in zip(
                tables[2:6], (curriculum, curriculum and content, quiz, exam)) if enabled]
            self.assertCountEqual(expected, rows.fetchall(), args)


if __name__ == "__main__":
    unittest.main()
