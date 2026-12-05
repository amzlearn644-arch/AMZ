from __future__ import annotations

import re
import subprocess
from dataclasses import dataclass, field
from pathlib import Path

DOTA2_APP_ID = "570"
SUCCESS_MARKER = "Depot files match SKU!"
TOKEN_RE = re.compile(r'"([^"]*)"|([{}])')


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


def parse_sku_chunkstores(text: str) -> dict[str, dict[str, str]]:
    """Read the nested chunkstores map from Steam's text-based sku.sis file."""
    tokens = [
        match.group(1) if match.group(1) is not None else match.group(2)
        for match in TOKEN_RE.finditer(text)
    ]

    def parse_block(position: int) -> tuple[dict, int]:
        result = {}
        while position < len(tokens) and tokens[position] != "}":
            key = tokens[position]
            position += 1
            if position >= len(tokens):
                break
            if tokens[position] == "{":
                value, position = parse_block(position + 1)
                if position < len(tokens) and tokens[position] == "}":
                    position += 1
            else:
                value = tokens[position]
                position += 1
            result[key] = value
        return result, position

    start = 2 if len(tokens) > 1 and tokens[0].upper() == "SKU" and tokens[1] == "{" else 0
    parsed, _ = parse_block(start)
    stores = parsed.get("chunkstores", parsed.get("ChunkStores", {}))
    if not isinstance(stores, dict):
        return {}
    return {
        str(depot): {str(index): str(length) for index, length in entries.items()}
        for depot, entries in stores.items()
        if isinstance(entries, dict)
    }


def inspect_expected_chunkstore_files(sku_file: Path) -> list[str]:
    """List exact CSM/CSD filenames required by this disk's SKU index."""
    try:
        text = sku_file.read_text(encoding="utf-8-sig")
        stores = parse_sku_chunkstores(text)
    except (OSError, UnicodeError) as exc:
        return [f"Could not read {sku_file.name}: {exc}"]

    if not stores:
        return ["The chunkstores section is missing or could not be read from sku.sis."]

    errors: list[str] = []
    for depot, entries in stores.items():
        for index, length_text in entries.items():
            stem = f"{depot}_depotcache_{index}"
            csm_path = sku_file.parent / f"{stem}.csm"
            csd_path = sku_file.parent / f"{stem}.csd"
            if not csm_path.is_file():
                errors.append(f"Missing file: {csm_path.name}")
            if not csd_path.is_file():
                errors.append(f"Missing file: {csd_path.name}")
            elif length_text.lstrip("-").isdigit():
                expected_length = int(length_text)
                if expected_length >= 0:
                    actual_length = csd_path.stat().st_size
                    if actual_length != expected_length:
                        errors.append(
                            f"Wrong size: {csd_path.name} — expected {expected_length:,} bytes, "
                            f"found {actual_length:,} bytes"
                        )
    return errors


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


def run_command(command: list[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        command,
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

    preflight_errors = inspect_expected_chunkstore_files(sku_file)
    command = [str(tev_path), "backup", "verify"]
    if fast:
        command.append("--fast")
    command.append(str(folder))
    checked = run_command(command)
    output = (checked.stdout or "") + (checked.stderr or "")
    errors, warnings, is_valid = parse_verify_output(output, checked.returncode)

    for error in preflight_errors + errors:
        if error not in result.errors:
            result.errors.append(error)
    result.warnings.extend(warnings)
    result.output = inspect_text + "\n" + output
    result.status = "COMPLETE" if is_valid and not preflight_errors else "INCOMPLETE"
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
