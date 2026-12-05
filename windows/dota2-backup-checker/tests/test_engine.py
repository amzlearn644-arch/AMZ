import tempfile
import unittest
from pathlib import Path

from engine import (
    inspect_expected_chunkstore_files,
    parse_inspect_output,
    parse_sku_chunkstores,
    parse_verify_output,
)


class EngineParsingTests(unittest.TestCase):
    def test_detects_dota2_app_id(self):
        game, app_ids = parse_inspect_output(
            "SKU: Dota 2 (Disk 1/1)\nApps:\n- 570\nDepots:\n- 571, manifest: 123"
        )
        self.assertEqual(game, "Dota 2")
        self.assertEqual(app_ids, ["570"])

    def test_parses_nested_chunkstore_map(self):
        sku = '"SKU" { "chunkstores" { "570" { "0" "1234" "1" "5678" } } }'
        self.assertEqual(
            parse_sku_chunkstores(sku),
            {"570": {"0": "1234", "1": "5678"}},
        )

    def test_lists_exact_missing_csm_and_csd_files(self):
        sku = '"SKU" { "chunkstores" { "570" { "0" "1234" } } }'
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            sku_file = folder / "sku.sis"
            sku_file.write_text(sku, encoding="utf-8")
            errors = inspect_expected_chunkstore_files(sku_file)
        self.assertIn("Missing file: 570_depotcache_0.csm", errors)
        self.assertIn("Missing file: 570_depotcache_0.csd", errors)

    def test_reports_wrong_csd_size(self):
        sku = '"SKU" { "chunkstores" { "570" { "0" "12" } } }'
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            sku_file = folder / "sku.sis"
            sku_file.write_text(sku, encoding="utf-8")
            (folder / "570_depotcache_0.csm").write_bytes(b"manifest")
            (folder / "570_depotcache_0.csd").write_bytes(b"short")
            errors = inspect_expected_chunkstore_files(sku_file)
        self.assertTrue(any("Wrong size: 570_depotcache_0.csd" in item for item in errors))

    def test_complete_backup(self):
        errors, warnings, valid = parse_verify_output(
            "Game: Dota 2\nVerifying depot 570\nDepot files match SKU!\n"
        )
        self.assertTrue(valid)
        self.assertEqual(errors, [])
        self.assertEqual(warnings, [])

    def test_missing_chunkstore_is_incomplete(self):
        errors, _, valid = parse_verify_output(
            "Game: Dota 2\nVerifying depot 570\n- Missing chunkstore for depot 570\n"
        )
        self.assertFalse(valid)
        self.assertTrue(any("Missing chunkstore" in item for item in errors))

    def test_chunk_count_mismatch_is_incomplete(self):
        errors, _, valid = parse_verify_output(
            "Depot 570 has 120 chunks in manifest but 118 chunks on disk\n"
        )
        self.assertFalse(valid)
        self.assertTrue(errors)


if __name__ == "__main__":
    unittest.main()
