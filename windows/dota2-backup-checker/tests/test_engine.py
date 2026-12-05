import unittest

from engine import parse_inspect_output, parse_verify_output


class EngineParsingTests(unittest.TestCase):
    def test_detects_dota2_app_id(self):
        game, app_ids = parse_inspect_output(
            "SKU: Dota 2 (Disk 1/1)\nApps:\n- 570\nDepots:\n- 571, manifest: 123"
        )
        self.assertEqual(game, "Dota 2")
        self.assertEqual(app_ids, ["570"])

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
