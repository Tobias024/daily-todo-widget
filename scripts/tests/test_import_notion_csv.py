import os
import sys
import unittest
from datetime import date, time

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import import_notion_csv as m  # noqa: E402

FIXTURE = os.path.join(os.path.dirname(__file__), "sample_notion_export.csv")


class ParseTest(unittest.TestCase):
    def test_status(self):
        self.assertEqual(m.parse_status("To do"), "TODO")
        self.assertEqual(m.parse_status("In progress"), "DOING")
        self.assertEqual(m.parse_status("Done"), "DONE")
        self.assertIsNone(m.parse_status("Bloqueado"))

    def test_priority(self):
        self.assertEqual(m.parse_priority("Won't"), "WONT")
        self.assertEqual(m.parse_priority("Won’t"), "WONT")
        self.assertEqual(m.parse_priority("🔴 Must"), "MUST")
        self.assertIsNone(m.parse_priority(""))

    def test_size(self):
        self.assertEqual(m.parse_size("XL"), "XL")
        self.assertEqual(m.parse_size("s"), "S")
        self.assertIsNone(m.parse_size("Grande"))

    def test_dates(self):
        self.assertEqual(m.parse_date("December 15, 2026 3:00 PM (GMT-3)"), (date(2026, 12, 15), time(15, 0)))
        self.assertEqual(m.parse_date("2026/12/15"), (date(2026, 12, 15), None))
        self.assertEqual(m.parse_date("15/12/2026 09:05"), (date(2026, 12, 15), time(9, 5)))
        self.assertEqual(m.parse_date("16 de diciembre de 2026"), (date(2026, 12, 16), None))
        self.assertEqual(m.parse_date("December 15, 2026 → December 17, 2026")[0], date(2026, 12, 15))
        self.assertEqual(m.parse_date(""), (None, None))
        with self.assertRaises(ValueError):
            m.parse_date("mañana")

    def test_fixture_excludes_done_and_is_idempotent(self):
        rows, warnings = m.read_rows(FIXTURE)
        self.assertEqual([r.title for r in rows], ["Comprar pan", "Revisar informe", "Llamar al banco", "Planificar semana", "Leer artículo"])
        self.assertEqual(warnings, [])
        p1 = [r.to_payload("x")["id"] for r in rows]
        p2 = [r.to_payload("y")["id"] for r in m.read_rows(FIXTURE)[0]]
        self.assertEqual(p1, p2)
        first = rows[0].to_payload("now")
        self.assertEqual((first["priority"], first["size"], first["due_date"], first["due_time"]), ("MUST", "XS", "2026-12-15", "09:30"))


if __name__ == "__main__":
    unittest.main()
