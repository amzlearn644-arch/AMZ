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
        self.root.geometry("940x760")
        self.root.minsize(780, 620)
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
        style.configure("Treeview", background=PANEL, foreground=TEXT, fieldbackground=PANEL,
                        rowheight=29, borderwidth=0, font=("Segoe UI", 9))
        style.configure("Treeview.Heading", background=PANEL_2, foreground=ACCENT,
                        font=("Segoe UI", 9, "bold"), borderwidth=0)
        style.map("Treeview", background=[("selected", "#24496a")])

        header = tk.Frame(self.root, bg=BG)
        header.pack(fill="x", padx=25, pady=(18, 10))
        tk.Label(header, text="AMZ  /  DOTA 2", bg=BG, fg=ACCENT,
                 font=("Segoe UI", 10, "bold")).pack(anchor="w")
        tk.Label(header, text="Backup Integrity Checker", bg=BG, fg=TEXT,
                 font=("Segoe UI Semibold", 22)).pack(anchor="w", pady=(2, 0))
        tk.Label(header, text="Check Steam CSM / CSD backup files before you need to restore them.",
                 bg=BG, fg=MUTED, font=("Segoe UI", 10)).pack(anchor="w", pady=(3, 0))

        picker = tk.Frame(self.root, bg=PANEL, padx=15, pady=12)
        picker.pack(fill="x", padx=25, pady=7)
        tk.Label(picker, text="BACKUP FOLDER", bg=PANEL, fg=MUTED,
                 font=("Segoe UI", 9, "bold")).pack(anchor="w")
        line = tk.Frame(picker, bg=PANEL)
        line.pack(fill="x", pady=(7, 0))
        tk.Entry(line, textvariable=self.selected, bg=PANEL_2, fg=TEXT,
                 insertbackground=TEXT, relief="flat", font=("Segoe UI", 10)
                 ).pack(side="left", fill="x", expand=True, ipady=8, padx=(0, 9))
        self.browse_btn = tk.Button(
            line, text="Browse…", command=self.browse, bg="#24496a", fg=TEXT,
            activebackground="#315d82", activeforeground=TEXT, relief="flat",
            font=("Segoe UI", 10, "bold"), padx=18, pady=7, cursor="hand2"
        )
        self.browse_btn.pack(side="right")

        options = tk.Frame(self.root, bg=BG)
        options.pack(fill="x", padx=27, pady=(3, 8))
        tk.Checkbutton(
            options, text="Fast check (skip SHA-1 check of each chunk)",
            variable=self.fast, bg=BG, fg=MUTED, selectcolor=PANEL,
            activebackground=BG, activeforeground=TEXT, font=("Segoe UI", 9)
        ).pack(side="left")
        self.check_btn = tk.Button(
            options, text="CHECK BACKUP", command=self.start_check,
            bg=ACCENT, fg="#071321", activebackground="#9cddff", relief="flat",
            font=("Segoe UI", 10, "bold"), padx=22, pady=9, cursor="hand2"
        )
        self.check_btn.pack(side="right")

        self.progress = ttk.Progressbar(self.root, mode="indeterminate")
        self.progress.pack(fill="x", padx=27, pady=(0, 8))

        summary = tk.Frame(self.root, bg=PANEL, padx=14, pady=10)
        summary.pack(fill="x", padx=25, pady=4)
        self.status_label = tk.Label(summary, text="READY TO CHECK", bg=PANEL,
                                     fg=ACCENT, font=("Segoe UI", 11, "bold"))
        self.status_label.pack(anchor="w")
        self.summary_label = tk.Label(
            summary, text="Choose the folder containing sku.sis and the CSM/CSD data files.",
            bg=PANEL, fg=MUTED, font=("Segoe UI", 9), justify="left", wraplength=850
        )
        self.summary_label.pack(anchor="w", pady=(4, 0))

        results_frame = tk.Frame(self.root, bg=BG)
        results_frame.pack(fill="both", expand=True, padx=25, pady=(9, 3))
        tk.Label(results_frame, text="BACKUP DISKS / RESULTS", bg=BG, fg=MUTED,
                 font=("Segoe UI", 9, "bold")).pack(anchor="w", pady=(0, 6))
        columns = ("disk", "game", "status", "details")
        self.table = ttk.Treeview(results_frame, columns=columns, show="headings", height=5)
        for key, label in (("disk", "BACKUP FOLDER"), ("game", "GAME"),
                           ("status", "RESULT"), ("details", "FIRST PROBLEM")):
            self.table.heading(key, text=label)
        self.table.column("disk", width=190)
        self.table.column("game", width=125)
        self.table.column("status", width=110, anchor="center")
        self.table.column("details", width=440)
        self.table.pack(fill="x", expand=False)
        self.table.bind("<<TreeviewSelect>>", self.show_selected_details)
        self.table.tag_configure("good", foreground=GREEN)
        self.table.tag_configure("bad", foreground=RED)
        self.table.tag_configure("other", foreground=AMBER)

        detail_head = tk.Frame(results_frame, bg=BG)
        detail_head.pack(fill="x", pady=(10, 5))
        tk.Label(detail_head, text="MISSING / DAMAGED FILE DETAILS", bg=BG, fg=MUTED,
                 font=("Segoe UI", 9, "bold")).pack(side="left")
        self.save_btn = tk.Button(
            detail_head, text="Save report", command=self.save_report, state="disabled",
            bg=PANEL_2, fg=TEXT, activebackground="#315d82", relief="flat",
            font=("Segoe UI", 8, "bold"), padx=12, pady=5, cursor="hand2"
        )
        self.save_btn.pack(side="right")

        detail_box = tk.Frame(results_frame, bg=PANEL)
        detail_box.pack(fill="both", expand=True)
        self.details = tk.Text(detail_box, height=10, bg=PANEL, fg=TEXT,
                               insertbackground=TEXT, relief="flat", wrap="word",
                               font=("Consolas", 9), padx=10, pady=8)
        detail_scroll = ttk.Scrollbar(detail_box, command=self.details.yview)
        self.details.configure(yscrollcommand=detail_scroll.set, state="disabled")
        self.details.pack(side="left", fill="both", expand=True)
        detail_scroll.pack(side="right", fill="y")

        tk.Label(
            self.root,
            text="Full check verifies chunk data. Fast check checks backup structure and file sizes only.",
            bg=BG, fg="#71859f", font=("Segoe UI", 8)
        ).pack(anchor="w", padx=27, pady=(5, 12))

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
        self.summary_label.configure(text="Reading sku.sis and verifying each backup disk. Large backups can take time.")
        self.details.configure(state="normal")
        self.details.delete("1.0", "end")
        self.details.insert("1.0", "Verification is running…")
        self.details.configure(state="disabled")
        for item in self.table.get_children():
            self.table.delete(item)
        threading.Thread(target=self._worker, args=(folder, self.fast.get()), daemon=True).start()

    def _worker(self, folder: Path, fast: bool):
        try:
            tev = find_tev_executable()
            results = verify_backup(folder, tev, fast)
            self.root.after(0, lambda: self._show_results(results, None))
        except Exception as exc:
            self.root.after(0, lambda error=str(exc): self._show_results([], error))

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

        self.results = results
        complete = sum(item.status == "COMPLETE" for item in results)
        incomplete = sum(item.status == "INCOMPLETE" for item in results)
        other = sum(item.status == "NOT_DOTA2" for item in results)

        for result in results:
            details = result.errors[0] if result.errors else "All depot files match the backup index."
            tag = "good" if result.status == "COMPLETE" else (
                "other" if result.status == "NOT_DOTA2" else "bad"
            )
            self.table.insert(
                "", "end",
                values=(result.folder.name or str(result.folder), result.game_name, result.status, details),
                tags=(tag,)
            )

        if complete > 0 and incomplete == 0 and other == 0:
            self.status_label.configure(text="BACKUP CHECK PASSED", fg=GREEN)
            self.summary_label.configure(
                text=f"{complete} backup disk(s) checked. All CSM/CSD data matches the SKU index."
            )
        elif incomplete > 0:
            self.status_label.configure(text="INCOMPLETE BACKUP DETECTED", fg=RED)
            self.summary_label.configure(
                text=f"{incomplete} incomplete disk(s), {complete} complete disk(s), {other} non-Dota backup(s). "
                     "Select each row to see all reported missing or damaged components."
            )
        else:
            self.status_label.configure(text="NO DOTA 2 BACKUP FOUND", fg=AMBER)
            self.summary_label.configure(text="No selected backup disk identified itself as Dota 2 (AppID 570).")

        report_parts = []
        for result in results:
            report_parts.append(f"[{result.status}] {result.folder}")
            report_parts.extend(f"ERROR: {item}" for item in result.errors)
            report_parts.extend(f"WARNING: {item}" for item in result.warnings)
            if result.output:
                report_parts.extend(["VERIFIER OUTPUT:", result.output])
            report_parts.append("")
        self.last_report = "\\n".join(report_parts)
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
        lines = [
            f"Status: {result.status}",
            f"Folder: {result.folder}",
            f"Game: {result.game_name}",
        ]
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
            title="Save backup verification report",
            defaultextension=".txt",
            filetypes=[("Text report", "*.txt")],
            initialfile="Dota2-backup-report.txt"
        )
        if destination:
            Path(destination).write_text(self.last_report, encoding="utf-8")
            messagebox.showinfo("Report saved", "The verification report was saved successfully.")


def main():
    root = tk.Tk()
    DotaBackupChecker(root)
    root.mainloop()


if __name__ == "__main__":
    main()
