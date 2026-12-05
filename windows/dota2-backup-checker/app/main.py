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
        self.last_report = ""
        self._build()

    def _build(self):
        style = ttk.Style()
        style.theme_use("clam")
        style.configure(
            "Treeview", background=PANEL, foreground=TEXT, fieldbackground=PANEL,
            rowheight=30, borderwidth=0, font=("Segoe UI", 10)
        )
        style.configure(
            "Treeview.Heading", background=PANEL_2, foreground=ACCENT,
            font=("Segoe UI", 9, "bold"), borderwidth=0
        )
        style.map("Treeview", background=[("selected", "#24496a")])

        header = tk.Frame(self.root, bg=BG)
        header.pack(fill="x", padx=26, pady=(22, 12))
        tk.Label(header, text="AMZ  /  DOTA 2", bg=BG, fg=ACCENT,
                 font=("Segoe UI", 10, "bold")).pack(anchor="w")
        tk.Label(header, text="Backup Integrity Checker", bg=BG, fg=TEXT,
                 font=("Segoe UI Semibold", 23)).pack(anchor="w", pady=(3, 0))
        tk.Label(header, text="Check Steam CSM / CSD backup files before you need to restore them.",
                 bg=BG, fg=MUTED, font=("Segoe UI", 10)).pack(anchor="w", pady=(4, 0))

        picker = tk.Frame(self.root, bg=PANEL, padx=16, pady=14)
        picker.pack(fill="x", padx=26, pady=8)
        tk.Label(picker, text="BACKUP FOLDER", bg=PANEL, fg=MUTED,
                 font=("Segoe UI", 9, "bold")).pack(anchor="w")
        line = tk.Frame(picker, bg=PANEL)
        line.pack(fill="x", pady=(8, 2))
        self.path_entry = tk.Entry(
            line, textvariable=self.selected, bg=PANEL_2, fg=TEXT,
            insertbackground=TEXT, relief="flat", font=("Segoe UI", 10)
        )
        self.path_entry.pack(side="left", fill="x", expand=True, ipady=9, padx=(0, 10))
        self.browse_btn = tk.Button(
            line, text="Browse…", command=self.browse, bg="#24496a", fg=TEXT,
            activebackground="#315d82", activeforeground=TEXT, relief="flat",
            font=("Segoe UI", 10, "bold"), padx=18, pady=8, cursor="hand2"
        )
        self.browse_btn.pack(side="right")

        options = tk.Frame(self.root, bg=BG)
        options.pack(fill="x", padx=28, pady=(4, 8))
        tk.Checkbutton(
            options, text="Fast check (skip individual chunk SHA-1 checks)",
            variable=self.fast, bg=BG, fg=MUTED, selectcolor=PANEL,
            activebackground=BG, activeforeground=TEXT, font=("Segoe UI", 9)
        ).pack(side="left")
        self.check_btn = tk.Button(
            options, text="CHECK BACKUP", command=self.start_check,
            bg=ACCENT, fg="#071321", activebackground="#9cddff",
            relief="flat", font=("Segoe UI", 10, "bold"), padx=24, pady=10,
            cursor="hand2"
        )
        self.check_btn.pack(side="right")

        self.progress = ttk.Progressbar(self.root, mode="indeterminate")
        self.progress.pack(fill="x", padx=28, pady=(0, 10))

        summary = tk.Frame(self.root, bg=PANEL, padx=14, pady=12)
        summary.pack(fill="x", padx=26, pady=4)
        self.status_label = tk.Label(summary, text="READY TO CHECK", bg=PANEL,
                                     fg=ACCENT, font=("Segoe UI", 11, "bold"))
        self.status_label.pack(anchor="w")
        self.summary_label = tk.Label(
            summary, text="Choose the folder that contains sku.sis and the CSM/CSD files.",
            bg=PANEL, fg=MUTED, font=("Segoe UI", 9), justify="left", wraplength=800
        )
        self.summary_label.pack(anchor="w", pady=(5, 0))

        results_frame = tk.Frame(self.root, bg=BG)
        results_frame.pack(fill="both", expand=True, padx=26, pady=(10, 4))
        tk.Label(results_frame, text="BACKUP DISKS / RESULTS", bg=BG, fg=MUTED,
                 font=("Segoe UI", 9, "bold")).pack(anchor="w", pady=(0, 7))
        columns = ("disk", "game", "status", "details")
        self.table = ttk.Treeview(results_frame, columns=columns, show="headings")
        self.table.heading("disk", text="BACKUP FOLDER")
        self.table.heading("game", text="GAME")
        self.table.heading("status", text="RESULT")
        self.table.heading("details", text="DETAILS")
        self.table.column("disk", width=210)
        self.table.column("game", width=140)
        self.table.column("status", width=110, anchor="center")
        self.table.column("details", width=350)
        self.table.pack(fill="both", expand=True)
        self.table.bind("<<TreeviewSelect>>", self.show_selected_details)
        detail_head = tk.Frame(results_frame, bg=BG)
        detail_head.pack(fill="x", pady=(9, 4))
        tk.Label(detail_head, text="MISSING / DAMAGED FILE DETAILS", bg=BG, fg=MUTED,\n                 font=("Segoe UI", 9, "bold")).pack(side="left")
        self.save_btn = tk.Button(\n            detail_head, text="Save report", command=self.save_report, state="disabled",\n            bg=PANEL_2, fg=TEXT, activebackground="#315d82", relief="flat",\n            font=("Segoe UI", 8, "bold"), padx=12, pady=5, cursor="hand2"\n        )\n        self.save_btn.pack(side="right")
        detail_box = tk.Frame(results_frame, bg=PANEL)\n        detail_box.pack(fill="both", expand=True, pady=(0, 5))\n        self.details = tk.Text(\n            detail_box, height=6, bg=PANEL, fg=TEXT, insertbackground=TEXT,\n            relief="flat", wrap="word", font=("Consolas", 9), padx=10, pady=8\n        )\n        detail_scroll = ttk.Scrollbar(detail_box, command=self.details.yview)\n        self.details.configure(yscrollcommand=detail_scroll.set, state="disabled")\n        self.details.pack(side="left", fill="both", expand=True)\n        detail_scroll.pack(side="right", fill="y")\n        self.table.tag_configure("good", foreground=GREEN)
        self.table.tag_configure("bad", foreground=RED)
        self.table.tag_configure("other", foreground=AMBER)

        footer = tk.Label(
            self.root,
            text="Full check verifies chunk data. Fast check only checks backup structure and file sizes.",
            bg=BG, fg="#71859f", font=("Segoe UI", 8)
        )
        footer.pack(anchor="w", padx=28, pady=(4, 14))

    def browse(self):
        chosen = filedialog.askdirectory(title="Select Dota 2 Steam backup folder")
        if chosen:
            self.selected.set(chosen)

    def start_check(self):
        if self.busy:
            return
        raw = self.selected.get().strip().strip('"')
        if not raw:
            messagebox.showinfo("Select a backup", "Choose the folder containing the Steam backup first.")
            return
        folder = Path(raw)
        if not folder.exists():
            messagebox.showerror("Folder not found", "The selected path does not exist.")
            return
        self.busy = True
        self.check_btn.configure(state="disabled", text="CHECKING…")
        self.browse_btn.configure(state="disabled")
        self.progress.start(12)
        self.status_label.configure(text="CHECKING BACKUP…", fg=ACCENT)
        self.summary_label.configure(text="Reading sku.sis and checking each backup disk. Large backups can take time.")
        for item in self.table.get_children():
            self.table.delete(item)
        threading.Thread(target=self._worker, args=(folder, self.fast.get()), daemon=True).start()

    def _worker(self, folder: Path, fast: bool):
        try:
            tev = find_tev_executable()
            results = verify_backup(folder, tev, fast)
            self.root.after(0, lambda: self._show_results(results, None))
        except Exception as exc:
            self.root.after(0, lambda: self._show_results([], str(exc)))

    def _show_results(self, results, error):
        self.progress.stop()
        self.busy = False
        self.check_btn.configure(state="normal", text="CHECK BACKUP")
        self.browse_btn.configure(state="normal")
        if error:
            self.status_label.configure(text="CHECK COULD NOT START", fg=RED)
            self.summary_label.configure(text=error)
            messagebox.showerror("Checker error", error)
            return

        self.results = results\n        complete = sum(r.status == "COMPLETE" for r in results)
        incomplete = sum(r.status == "INCOMPLETE" for r in results)
        other = sum(r.status == "NOT_DOTA2" for r in results)
        for result in results:
            disk = result.folder.name or str(result.folder)
            details = result.errors[0] if result.errors else "All depot files match the backup index."
            tag = "good" if result.status == "COMPLETE" else ("other" if result.status == "NOT_DOTA2" else "bad")
            self.table.insert("", "end", values=(disk, result.game_name, result.status, details), tags=(tag,))

        if incomplete == 0 and other == 0 and complete > 0:
            self.status_label.configure(text="BACKUP CHECK PASSED", fg=GREEN)
            self.summary_label.configure(
                text=f"{complete} backup disk(s) checked. The CSM/CSD data matches the SKU index."
            )
        elif incomplete > 0:
            self.status_label.configure(text="INCOMPLETE BACKUP DETECTED", fg=RED)
            self.summary_label.configure(
                text=f"{incomplete} incomplete disk(s), {complete} complete disk(s), {other} non-Dota backup(s). "
                     "Select a row to inspect the first reported problem in the details column."
            )
        else:
            self.status_label.configure(text="NO DOTA 2 BACKUP FOUND", fg=AMBER)
            self.summary_label.configure(text="No selected backup disk identified itself as Dota 2 (AppID 570).")

        report = []
        for result in results:
            report.append(f"[{result.status}] {result.folder}")
            report.extend(f"  ERROR: {item}" for item in result.errors)
            report.extend(f"  WARNING: {item}" for item in result.warnings)
            if result.output:
                report.append(result.output)
            report.append("")
        self.last_report = "\n".join(report)


def main():
    root = tk.Tk()
    DotaBackupChecker(root)
    root.mainloop()


if __name__ == "__main__":
    main()
