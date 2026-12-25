"""Tests for build.py. Run with: python3 -m unittest discover -s tools/catalogue"""
import unittest

import build


def row(**changes):
    base = {"brand": "B", "line": "L", "name": "Red", "finish": "", "code": "1", "hex": "#ff0000",
            "hex_source": "official", "gtin": "", "source": ""}
    return {**base, **changes}


class SeeThroughPaints(unittest.TestCase):
    def test_no_colour_for_paints_that_do_not_cover(self):
        for change in ({"name": "TRANSPARENT RED", "hex": "#ffffff"}, {"name": "GINGER RED TRANSP."},
                       {"line": "GOLD - Transparent Colors"}, {"finish": "Semi-Transparent"},
                       {"finish": "Clear"}, {"name": "Triple Thick Glaze"}, {"name": "Frosted Glass"}):
            out = build.convert(row(**change), "test")
            self.assertEqual(("", ""), (out["hex"], out["src"]), change)

    def test_no_colour_for_products_their_data_sheet_calls_see_through(self):
        for code in ("267028", "214944"):
            out = build.convert(row(brand="Rust-Oleum", code=code, hex="#ffffff"), "test")
            self.assertEqual(("", ""), (out["hex"], out["src"]), code)

    def test_opaque_paints_keep_their_colour(self):
        for name in ("Red", "Frostbite", "Transport Yellow", "Pure White"):
            self.assertEqual("ff0000", build.convert(row(name=name), "test")["hex"], name)


class Uniqueness(unittest.TestCase):
    def check(self, *rows):
        build.check_unique([build.convert(r, "test") for r in rows])

    def test_a_shared_barcode_fails_in_either_printed_form(self):
        with self.assertRaisesRegex(SystemExit, "duplicate barcode"):
            self.check(row(code="1", gtin="036000291452"), row(code="2", gtin="0036000291452"))

    def test_different_barcodes_and_missing_ones_pass(self):
        self.check(row(code="1", gtin="036000291452"), row(code="2", gtin="4006381333931"), row(code="3"), row(code="4"))


if __name__ == "__main__":
    unittest.main()
