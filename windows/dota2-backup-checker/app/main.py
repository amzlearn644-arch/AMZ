from __future__ import annotations

import threading
import tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox, ttk

from engine import find_tev_executable, verify_backup

BG = "#0b1220"
PANEL = "#121e31"
PANEL_2 = "#1a2a42"
TEXT = "#eef5ff"
MUTED = "#9db0c9"
ACCENT = "#67c8ff"
GREEN = "#65d6a0"
RED = "#ff7888"
AMBER = "#ffd27a"


class DotaBackupChecker:
    def __init__(self, root: tk.Tk):
        self.root = root
        self.root.title("Dota 2 Backup Checker")
        self.root.geometry("900x650")
        self.root.minsize(760, 560)
        self.root.configure(bg=BG)
        self.selected = tk.StringVar()
        self.fast = tk.BooleanVar(value=False)
        self.busy = False
        self.results = []
        self.last_report = "\\n".join(report)
        self.save_btn.configure(state="normal")
        self.details.configure(state="normal")
        self.details.delete("1.0", "end")
        self.details.insert("1.0", self.last_report or "No additional details.")
        self.details.configure(state="disabled")

    def show_selected_details(self, _event=None):
        selection = self.table.selection()
        if not selection:
            return
        index = self.table.index(selection[0])
        if index >= len(self.results):
            return
        result = self.results[index]
        lines = [f"Status: {result.status}", f"Folder: {result.folder}", f"Game: {result.game_name}"]
        lines.extend(f"MISSING / ERROR: {item}" for item in result.errors)
        lines.extend(f"WARNING: {item}" for item in result.warnings)
        if result.output:
            lines.extend(["", "VERIFIER OUTPUT:", result.output])
        self.details.configure(state="normal")
        self.details.delete("1.0", "end")
        self.details.insert("1.0", "\\n".join(lines))
        self.details.configure(state="disabled")

    def save_report(self):
        if not self.last_report:
            return
        destination = filedialog.asksaveasfilename(
            title="Save backup verification report", defaultextension=".txt",
            filetypes=[("Text report", "*.txt")], initialfile="Dota2-backup-report.txt"
        )
        if destination:
            Path(destination).write_text(self.last_report, encoding="utf-8")
            messagebox.showinfo("Report saved", "The verification report was saved successfully.")

