# Dota 2 Backup Checker for Windows

A Windows desktop utility for checking Steam's CSM/CSD backup format for Dota 2 (Steam AppID 570).

## What it checks
- Finds `sku.sis` in the selected folder and nested multi-disc folders such as `Disk_1`, `Disk_2`, and so on.
- Confirms that the backup identifies Dota 2 (AppID 570).
- Reads the backup's SKU index and lists the exact expected `<depot>_depotcache_<index>.csm` and matching `.csd` filenames.
- Reports missing CSM/CSD files by their exact filenames.
- Compares each CSD file's actual size with the size recorded in `sku.sis`.
- Runs the open-source `tev backup verify` verifier against each disk to check chunk-store structure and the data stored in CSD files.
- Detects unreadable chunks, damaged chunk data, wrong sizes, and chunk-count inconsistencies.
- Full verification checks individual chunk SHA-1 digests. Fast mode skips those digest checks.

## Missing-file download checklist
For each selected backup disk, the GUI shows a dedicated **Files to download / replace** list:
- `DOWNLOAD` means the exact CSM/CSD filename expected by that disk's `sku.sis` is absent.
- `REPLACE` means a CSD file exists but its byte size does not match the value recorded in `sku.sis`.
- The filename list can be copied to the clipboard.

Recover these files from the same original Steam backup set (for example, another backup copy or the corresponding original backup disk). A filename alone is not enough to safely download a matching file from an unrelated source. Put recovered files in the same disk folder as the matching `sku.sis`.

If `sku.sis` itself is missing, the program cannot know the exact expected CSM/CSD filenames for that disk. Recover the original `sku.sis` from the same backup set first.

## Important
The app validates the internal consistency of the backup represented by its `sku.sis` index. It does not compare the backup with the latest live Dota 2 installation, and it cannot prove that optional user configuration or Workshop content is included. A backup may be internally complete but outdated.

The verifier reports missing or damaged backup components. Listing the original installed game filenames inside the archives requires the matching Steam content manifest; those manifests are not normally included in a Steam backup.

## Build
The GitHub Actions workflow builds a standalone Windows executable and uploads it as the `Dota2-Backup-Checker-Windows` artifact.

## Third-party engine
Verification is powered by [tev (Thermal Expansion Valve)](https://github.com/str4d/tev), licensed under Apache-2.0 or MIT. Its Windows build includes the required Dokan runtime component. See THIRD-PARTY-NOTICES.md.
