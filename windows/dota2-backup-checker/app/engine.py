from __future__ import annotations

import os
import re
import subprocess
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable

DOTA2_APP_ID = "570"
SUCCESS_MARKER = "Depot files match SKU!"


@dataclass
class BackupResult:
    folder: Path
    game_name: str = "Unknown"
    status: str = "INCOMPLETE"
    app_ids: list[str] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)
    output: str = ""


def find_sku_files(root: Path) -> list[Path]:
    """Find Steam backup index files, including multi-disc Disk_* folders."""
    if root.is_file() and root.name.lower() == "sku.sis":
        return [root]
    if not root.is_dir():
        return []
    return sorted(
        (p for p in root.rglob("*") if p.is_file() and p.name.lower() == "sku.sis"),
        key=lambda p: str(p).lower(),
    )


def parse_inspect_output(output: str) -> tuple[str, list[str]]:
    game = "Unknown"
    app_ids: list[str] = []
    in_apps = False
    for raw in output.splitlines():
        line = raw.strip()
        if line.startswith("SKU:"):
            game = line[4:].strip().split(" (Disk", 1)[0].strip()
        elif line == "Apps:":
            in_apps = True
        elif line == "Depots:":
            in_apps = False
        elif in_apps and line.startswith("-"):
            value = line[1:].strip().split()[0].strip(",")
            if value.isdigit():
                app_ids.append(value)
    return game, app_ids


def parse_verify_output(output: str, return_code: int = 0) -> tuple[list[str], list[str], bool]:
    errors: list[str] = []
    warnings: list[str] = []
    success_marker = SUCCESS_MARKER in output

    for raw in output.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith("Failed to verify "):
            errors.append(line)
        elif line.startswith("- "):
            errors.append(line[2:].strip())
        elif "has " in line and " chunks in manifest but " in line and " chunks on disk" in line:
            errors.append(line)
        elif "Cannot find manifest " in line or "does not belong to depot" in line:
            errors.append(line)

    if return_code != 0:
        errors.append(f"Verifier exited with code {return_code}.")
    if not success_marker and not errors:
        errors.append("The verifier did not confirm that depot files match the backup index.")
    return errors, warnings, success_marker and not errors and return_code == 0


def run_command(command: list[str], cwd: Path | None = None) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        command,
        cwd=str(cwd) if cwd else None,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
    )


def verify_one_backup(sku_file: Path, tev_path: Path, fast: bool = False) -> BackupResult:
    folder = sku_file.parent
    result = BackupResult(folder=folder)

    inspected = run_command([str(tev_path), "inspect", str(sku_file)])
    inspect_text = (inspected.stdout or "") + (inspected.stderr or "")
    result.game_name, result.app_ids = parse_inspect_output(inspect_text)

    if inspected.returncode != 0:
        result.errors.append("Could not read sku.sis: " + inspect_text.strip())
        result.output = inspect_text
        return result

    if DOTA2_APP_ID not in result.app_ids:
        result.status = "NOT_DOTA2"
        result.errors.append(
            f"This backup does not identify Dota 2 (Steam AppID {DOTA2_APP_ID}). "
            f"Detected AppID(s): {', '.join(result.app_ids) or 'none'}."
        )
        result.output = inspect_text
        return result

    command = [str(tev_path), "backup", "verify"]
    if fast:
        command.append("--fast")
    command.append(str(folder))
    checked = run_command(command)
    output = (checked.stdout or "") + (checked.stderr or "")
    errors, warnings, is_valid = parse_verify_output(output, checked.returncode)
    result.errors.extend(errors)
    result.warnings.extend(warnings)
    result.output = inspect_text + "\n" + output
    result.status = "COMPLETE" if is_valid else "INCOMPLETE"
    return result


def verify_backup(root: Path, tev_path: Path, fast: bool = False) -> list[BackupResult]:
    sku_files = find_sku_files(root)
    if not sku_files:
        result = BackupResult(folder=root)
        result.errors.append(
            "sku.sis was not found. This folder does not look like a standard Steam CSM/CSD backup, "
            "or the index file is missing."
        )
        return [result]
    return [verify_one_backup(sku, tev_path, fast) for sku in sku_files]


def find_tev_executable() -> Path:
    import sys

    base = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
    candidates = [base / "tev.exe", base / "vendor" / "tev.exe"]
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    raise FileNotFoundError(
        "tev.exe was not found. Reinstall the application using the official build package."
    )
