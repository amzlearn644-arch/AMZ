# Dota 2 Backup Checker for Windows

A small Windows desktop utility for checking Steam's legacy CSM/CSD backup format for Dota 2 (Steam AppID 570).

## What it checks
- Finds `sku.sis` in the selected folder and nested `Disk_1`, `Disk_2`, etc. folders.
- Confirms that the backup identifies Dota 2 (AppID 570).
- Runs the open-source `tev backup verify` verifier against each disk.
- Detects missing/unreadable chunk stores, missing CSM/CSD data, unexpected file sizes, chunk read errors, and chunk-count inconsistencies.
- Full verification checks individual chunk SHA-1 digests. Fast mode skips those digest checks.

## Important
The app validates the internal consistency of the Steam backup represented by its `sku.sis` index. It does not compare the backup with the latest live Dota 2 installation, and it cannot prove that the backup contains optional user configuration or Workshop content. A backup may also be valid but outdated.

The verifier prints exact missing or damaged backup components when it can identify them. The program does not invent a list of game files from CSM/CSD names alone.

## Build
The GitHub Actions workflow builds a standalone Windows executable and uploads it as the `Dota2-Backup-Checker-Windows` artifact.

## Third-party engine
Verification is powered by [tev (Thermal Expansion Valve)](https://github.com/str4d/tev), licensed under Apache-2.0 or MIT. See THIRD-PARTY-NOTICES.md.
