import os
import sys
import threading
import time
import winreg
from tkinter import filedialog, messagebox
from typing import Dict, List, Optional

import customtkinter as ctk
import pystray
import win32api
import win32con
import win32event
import winerror
from PIL import Image

from popup_overlay import BottomRightUsbPopup
from tts_uzbek import UzbekTtsEngine
from usb_watcher import (
    ExplorerEntry,
    UsbStorageDevice,
    Win32UsbWatcher,
    copy_disk_item_to_pc,
    copy_mtp_item_to_pc,
    format_gb_mb,
    format_short_size,
    list_disk_directory,
    list_mtp_children,
    scan_usb_and_mtp_devices,
)


APP_NAME = "USB Manager Pro"
RUN_REG_PATH = r"Software\Microsoft\Windows\CurrentVersion\Run"


def resource_path(rel_path: str) -> str:
    base = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
    return os.path.join(base, rel_path)


def app_data_dir() -> str:
    base = os.environ.get("LOCALAPPDATA") or os.path.expanduser("~")
    path = os.path.join(base, "USBManagerPro")
    os.makedirs(path, exist_ok=True)
    return path


def set_autostart(enabled: bool) -> bool:
    try:
        key = winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_REG_PATH, 0, winreg.KEY_SET_VALUE)
        if enabled:
            if getattr(sys, "frozen", False):
                cmd = f'"{sys.executable}" --tray'
            else:
                cmd = f'"{sys.executable}" "{os.path.abspath(__file__)}" --tray'
            winreg.SetValueEx(key, "USBManagerPro", 0, winreg.REG_SZ, cmd)
        else:
            try:
                winreg.DeleteValue(key, "USBManagerPro")
            except FileNotFoundError:
                pass
        winreg.CloseKey(key)
        return True
    except Exception:
        return False


def is_autostart_enabled() -> bool:
    try:
        key = winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_REG_PATH, 0, winreg.KEY_READ)
        winreg.QueryValueEx(key, "USBManagerPro")
        winreg.CloseKey(key)
        return True
    except Exception:
        return False


class UsbManagerProApp:
    def __init__(self, start_in_tray: bool = False):
        ctk.set_appearance_mode("dark")
        ctk.set_default_color_theme("dark-blue")

        self.data_dir = app_data_dir()
        self.wake_flag_path = os.path.join(self.data_dir, "wake_window.flag")
        self.icon_png = resource_path(os.path.join("assets", "usb_icon.png"))
        self.icon_ico = resource_path(os.path.join("assets", "usb_manager.ico"))

        self.root = ctk.CTk()
        self.root.title(APP_NAME)
        self.root.geometry("1040x680")
        self.root.minsize(880, 580)
        self.root.configure(fg_color="#071122")
        if os.path.exists(self.icon_ico):
            try:
                self.root.iconbitmap(self.icon_ico)
            except Exception:
                pass

        self.root.protocol("WM_DELETE_WINDOW", self.hide_to_tray)

        # Register auto-start on first open so Windows starts USB Manager Pro automatically
        if not is_autostart_enabled():
            set_autostart(True)

        self.tts = UzbekTtsEngine(cache_dir=os.path.join(self.data_dir, "tts_cache"))
        self.popup = BottomRightUsbPopup(self.root, icon_path=self.icon_png)
        self.watcher = Win32UsbWatcher(on_change=lambda: self.root.after(0, self.on_hardware_changed))

        self.devices: Dict[str, UsbStorageDevice] = {}
        self.selected_device_id: Optional[str] = None
        self.current_disk_path: Optional[str] = None
        self.current_mtp_trail: List[str] = []
        self.current_entries: List[ExplorerEntry] = []
        self.tray_icon: Optional[pystray.Icon] = None
        self._is_exiting = False

        self._build_ui()
        self._start_tray_icon()
        self.watcher.start()

        # Initial hardware scan
        initial = scan_usb_and_mtp_devices()
        self.devices = {d.device_id: d for d in initial}
        self._render_devices()

        if start_in_tray:
            self.root.withdraw()
        else:
            self._announce_on_window_open()

        self.root.after(450, self._poll_wake_flag)

    def _build_ui(self) -> None:
        # Top Header
        header = ctk.CTkFrame(
            self.root,
            fg_color="#0E1B33",
            border_color="#233963",
            border_width=1,
            corner_radius=16,
        )
        header.pack(fill="x", padx=16, pady=(14, 10))

        left = ctk.CTkFrame(header, fg_color="transparent")
        left.pack(side="left", padx=16, pady=12)

        if os.path.exists(self.icon_png):
            try:
                pil_img = Image.open(self.icon_png).resize((40, 40), Image.Resampling.LANCZOS)
                logo = ctk.CTkImage(light_image=pil_img, dark_image=pil_img, size=(40, 40))
                ctk.CTkLabel(left, image=logo, text="").pack(side="left", padx=(0, 12))
            except Exception:
                pass

        title_box = ctk.CTkFrame(left, fg_color="transparent")
        title_box.pack(side="left")
        ctk.CTkLabel(
            title_box,
            text=APP_NAME,
            font=ctk.CTkFont(size=20, weight="bold"),
            text_color="#F1F5F9",
        ).pack(anchor="w")
        self.status_badge = ctk.CTkLabel(
            title_box,
            text="USB holati tekshirilmoqda...",
            font=ctk.CTkFont(size=12),
            text_color="#00E5FF",
        )
        self.status_badge.pack(anchor="w")

        controls = ctk.CTkFrame(header, fg_color="transparent")
        controls.pack(side="right", padx=16, pady=12)

        self.autostart_var = ctk.BooleanVar(value=is_autostart_enabled())
        ctk.CTkSwitch(
            controls,
            text="Avto-ishga tushish",
            variable=self.autostart_var,
            command=self._toggle_autostart,
            progress_color="#00E5FF",
        ).pack(side="left", padx=(0, 14))

        self.tts_var = ctk.BooleanVar(value=True)
        ctk.CTkSwitch(
            controls,
            text="O'zbekcha ovoz (TTS)",
            variable=self.tts_var,
            command=self._toggle_tts,
            progress_color="#00E5FF",
        ).pack(side="left", padx=(0, 14))

        ctk.CTkButton(
            controls,
            text="Yangilash",
            width=110,
            fg_color="#00E5FF",
            text_color="#071122",
            hover_color="#38BDF8",
            font=ctk.CTkFont(weight="bold"),
            command=self.manual_refresh,
        ).pack(side="left")

        # Main Body Split
        self.body_frame = ctk.CTkFrame(self.root, fg_color="transparent")
        self.body_frame.pack(fill="both", expand=True, padx=16, pady=(0, 16))

        # Empty State Banner (shown when no USB connected)
        self.empty_card = ctk.CTkFrame(
            self.body_frame,
            fg_color="#0E1B33",
            border_color="#233963",
            border_width=1,
            corner_radius=20,
        )
        self._build_empty_state()

        # Active Workspace (Left sidebar: USB list & storage specs; Right pane: File Explorer)
        self.workspace = ctk.CTkFrame(self.body_frame, fg_color="transparent")

        self.sidebar = ctk.CTkScrollableFrame(
            self.workspace,
            width=340,
            fg_color="#0E1B33",
            border_color="#233963",
            border_width=1,
            corner_radius=18,
        )
        self.sidebar.pack(side="left", fill="y", padx=(0, 12))

        self.explorer_card = ctk.CTkFrame(
            self.workspace,
            fg_color="#0E1B33",
            border_color="#233963",
            border_width=1,
            corner_radius=18,
        )
        self.explorer_card.pack(side="left", fill="both", expand=True)
        self._build_explorer_panel()

    def _build_empty_state(self) -> None:
        inner = ctk.CTkFrame(self.empty_card, fg_color="transparent")
        inner.place(relx=0.5, rely=0.5, anchor="center")

        if os.path.exists(self.icon_png):
            try:
                pil_img = Image.open(self.icon_png).resize((96, 96), Image.Resampling.LANCZOS)
                big_icon = ctk.CTkImage(light_image=pil_img, dark_image=pil_img, size=(96, 96))
                ctk.CTkLabel(inner, image=big_icon, text="").pack(pady=(0, 16))
            except Exception:
                pass

        ctk.CTkLabel(
            inner,
            text="USB mavjud emas, USB ulang",
            font=ctk.CTkFont(size=26, weight="bold"),
            text_color="#FFB300",
        ).pack(pady=(0, 8))

        ctk.CTkLabel(
            inner,
            text=(
                "Kompyuterga USB fleshka, tashqi disk yoki USB kabel orqali telefon ulang.\n"
                "Qurilma ulanganda ilova avtomatik 'dud' tovushi bilan o'zbek tilida modelini aytadi,\n"
                "o'ng pastki burchakda 3 soniyali xabar chiqadi va barcha fayllar hamda xotira hajmi ko'rinadi."
            ),
            font=ctk.CTkFont(size=14),
            text_color="#94A3B8",
            justify="center",
        ).pack(pady=(0, 20))

        ctk.CTkButton(
            inner,
            text="Qayta tekshirish",
            width=180,
            height=42,
            fg_color="#00E5FF",
            text_color="#071122",
            hover_color="#38BDF8",
            font=ctk.CTkFont(size=14, weight="bold"),
            command=self.manual_refresh,
        ).pack()

    def _build_explorer_panel(self) -> None:
        top = ctk.CTkFrame(self.explorer_card, fg_color="#152544", corner_radius=14)
        top.pack(fill="x", padx=14, pady=14)

        self.back_btn = ctk.CTkButton(
            top,
            text="⬅ Orqaga",
            width=95,
            fg_color="#233963",
            hover_color="#2F4C82",
            command=self.navigate_up,
        )
        self.back_btn.pack(side="left", padx=8, pady=8)

        self.path_label = ctk.CTkLabel(
            top,
            text="USB fayllari",
            font=ctk.CTkFont(size=13, weight="bold"),
            text_color="#F1F5F9",
            anchor="w",
        )
        self.path_label.pack(side="left", fill="x", expand=True, padx=8)

        self.search_var = ctk.StringVar()
        self.search_var.trace_add("write", lambda *_: self._refresh_file_list_ui())
        search_entry = ctk.CTkEntry(
            top,
            placeholder_text="Fayl qidirish...",
            textvariable=self.search_var,
            width=190,
        )
        search_entry.pack(side="right", padx=8, pady=8)

        self.files_scroll = ctk.CTkScrollableFrame(self.explorer_card, fg_color="transparent")
        self.files_scroll.pack(fill="both", expand=True, padx=10, pady=(0, 10))

    def _toggle_autostart(self) -> None:
        ok = set_autostart(self.autostart_var.get())
        if not ok:
            messagebox.showwarning(APP_NAME, "Avto-yuklash sozlamasini saqlab bo'lmadi.")

    def _toggle_tts(self) -> None:
        self.tts.enabled = self.tts_var.get()

    def manual_refresh(self) -> None:
        self.on_hardware_changed(force_announce=True)

    def _announce_on_window_open(self) -> None:
        if self.devices:
            first = next(iter(self.devices.values()))
            self.popup.show("USB ulandi", first.model, is_connected=True, duration_ms=3000)
            self.tts.speak(f"USB ulandi. Qurilma modeli: {first.model}", with_chime=True)
        else:
            self.tts.speak("USB mavjud emas, USB ulang.", with_chime=False)

    def on_hardware_changed(self, force_announce: bool = False) -> None:
        latest_list = scan_usb_and_mtp_devices()
        latest_map = {d.device_id: d for d in latest_list}

        added = [d for uid, d in latest_map.items() if uid not in self.devices]
        removed = [d for uid, d in self.devices.items() if uid not in latest_map]

        self.devices = latest_map
        self._render_devices()

        for dev in added:
            self.popup.show("USB ulandi", dev.model, is_connected=True, duration_ms=3000)
            self.tts.speak(f"USB ulandi. Qurilma modeli: {dev.model}", with_chime=True)

        for dev in removed:
            self.popup.show("USB uzildi", dev.model, is_connected=False, duration_ms=3000)
            self.tts.speak(f"USB uzildi. Qurilma: {dev.model}", with_chime=True)

        if force_announce and not added and not removed:
            if self.devices:
                first = next(iter(self.devices.values()))
                self.popup.show("USB ulandi", first.model, is_connected=True, duration_ms=3000)
                self.tts.speak(f"USB ulandi. Qurilma modeli: {first.model}", with_chime=True)
            else:
                self.tts.speak("USB mavjud emas, USB ulang.", with_chime=False)

    def _render_devices(self) -> None:
        if not self.devices:
            self.status_badge.configure(text="USB mavjud emas", text_color="#FFB300")
            self.workspace.pack_forget()
            self.empty_card.pack(fill="both", expand=True)
            self.selected_device_id = None
            return

        self.empty_card.pack_forget()
        self.workspace.pack(fill="both", expand=True)
        self.status_badge.configure(
            text=f"{len(self.devices)} ta USB qurilma ulangan",
            text_color="#00E676",
        )

        for child in self.sidebar.winfo_children():
            child.destroy()

        if self.selected_device_id not in self.devices:
            self.selected_device_id = next(iter(self.devices.keys()))
            self._open_device_root(self.devices[self.selected_device_id])

        for uid, dev in self.devices.items():
            is_sel = uid == self.selected_device_id
            card = ctk.CTkFrame(
                self.sidebar,
                fg_color="#152544" if is_sel else "#0B162B",
                border_color="#00E5FF" if is_sel else "#233963",
                border_width=2 if is_sel else 1,
                corner_radius=14,
            )
            card.pack(fill="x", padx=8, pady=6)

            badge = "TELEFON (MTP)" if dev.kind == "MTP_PHONE" else f"DISK ({dev.drive_letter})"
            ctk.CTkLabel(
                card,
                text=badge,
                font=ctk.CTkFont(size=11, weight="bold"),
                text_color="#00E5FF",
            ).pack(anchor="w", padx=12, pady=(10, 2))

            ctk.CTkLabel(
                card,
                text=dev.model,
                font=ctk.CTkFont(size=15, weight="bold"),
                text_color="#F1F5F9",
                wraplength=290,
                justify="left",
            ).pack(anchor="w", padx=12)

            ctk.CTkLabel(
                card,
                text=f"Tizim: {dev.file_system}  •  Serial: {dev.serial_number}",
                font=ctk.CTkFont(size=11),
                text_color="#94A3B8",
            ).pack(anchor="w", padx=12, pady=(2, 8))

            if dev.total_bytes > 0:
                prog = ctk.CTkProgressBar(card, height=8, progress_color="#00E5FF")
                prog.set(dev.used_percent)
                prog.pack(fill="x", padx=12, pady=(0, 8))

                ctk.CTkLabel(
                    card,
                    text=(
                        f"Jami: {format_gb_mb(dev.total_bytes)}\n"
                        f"Band: {format_gb_mb(dev.used_bytes)}\n"
                        f"Bo'sh: {format_gb_mb(dev.free_bytes)}"
                    ),
                    font=ctk.CTkFont(size=12),
                    text_color="#CBD5E1",
                    justify="left",
                ).pack(anchor="w", padx=12, pady=(0, 8))
            elif dev.extra_storages:
                lines = [f"• {s['name']}" for s in dev.extra_storages]
                ctk.CTkLabel(
                    card,
                    text="Telefon xotiralari:\n" + "\n".join(lines),
                    font=ctk.CTkFont(size=12),
                    text_color="#CBD5E1",
                    justify="left",
                ).pack(anchor="w", padx=12, pady=(0, 8))

            ctk.CTkButton(
                card,
                text="Fayllarni ochish",
                height=34,
                fg_color="#00E5FF" if is_sel else "#233963",
                text_color="#071122" if is_sel else "#F1F5F9",
                font=ctk.CTkFont(weight="bold"),
                command=lambda d=dev: self._select_and_open_device(d),
            ).pack(fill="x", padx=12, pady=(0, 12))

    def _select_and_open_device(self, dev: UsbStorageDevice) -> None:
        self.selected_device_id = dev.device_id
        self._render_devices()
        self._open_device_root(dev)

    def _open_device_root(self, dev: UsbStorageDevice) -> None:
        self.search_var.set("")
        if dev.kind == "MTP_PHONE":
            self.current_disk_path = None
            self.current_mtp_trail = []
            self._load_mtp_directory(dev)
        else:
            root_path = dev.drive_letter + "\\"
            self.current_mtp_trail = []
            self._load_disk_directory(root_path)

    def _load_disk_directory(self, path: str) -> None:
        self.current_disk_path = path
        self.path_label.configure(text=path)
        self.current_entries = list_disk_directory(path)
        self._refresh_file_list_ui()

    def _load_mtp_directory(self, dev: UsbStorageDevice) -> None:
        trail_text = " / ".join([dev.model] + self.current_mtp_trail)
        self.path_label.configure(text=trail_text)
        self.current_entries = list_mtp_children(dev.mtp_path_hint, self.current_mtp_trail)
        self._refresh_file_list_ui()

    def _refresh_file_list_ui(self) -> None:
        for child in self.files_scroll.winfo_children():
            child.destroy()

        query = self.search_var.get().strip().lower()
        filtered = [e for e in self.current_entries if not query or query in e.name.lower()]

        if not filtered:
            ctk.CTkLabel(
                self.files_scroll,
                text="Bu papka bo'sh yoki fayl topilmadi.",
                font=ctk.CTkFont(size=14),
                text_color="#94A3B8",
            ).pack(pady=40)
            return

        for entry in filtered:
            row = ctk.CTkFrame(self.files_scroll, fg_color="#0B162B", corner_radius=10)
            row.pack(fill="x", pady=3, padx=4)

            icon_txt = "📁" if entry.is_dir else "📄"
            size_txt = "Papka" if entry.is_dir else format_short_size(entry.size_bytes)

            name_btn = ctk.CTkButton(
                row,
                text=f"{icon_txt}  {entry.name}",
                anchor="w",
                fg_color="transparent",
                hover_color="#152544",
                text_color="#F1F5F9",
                command=lambda e=entry: self._on_entry_click(e),
            )
            name_btn.pack(side="left", fill="x", expand=True, padx=6, pady=4)

            ctk.CTkLabel(
                row,
                text=size_txt,
                font=ctk.CTkFont(size=12),
                text_color="#94A3B8",
                width=90,
            ).pack(side="left", padx=6)

            ctk.CTkButton(
                row,
                text="Olish",
                width=74,
                height=28,
                fg_color="#2979FF",
                hover_color="#3B82F6",
                command=lambda e=entry: self._export_entry(e),
            ).pack(side="right", padx=8, pady=4)

    def _on_entry_click(self, entry: ExplorerEntry) -> None:
        dev = self.devices.get(self.selected_device_id or "")
        if not dev:
            return
        if entry.is_dir:
            if entry.is_mtp:
                self.current_mtp_trail.append(entry.name)
                self._load_mtp_directory(dev)
            else:
                self._load_disk_directory(entry.full_path)
        else:
            if entry.is_mtp:
                self._export_entry(entry)
            else:
                try:
                    os.startfile(entry.full_path)
                except Exception as exc:
                    messagebox.showerror(APP_NAME, f"Faylni ochib bo'lmadi: {exc}")

    def navigate_up(self) -> None:
        dev = self.devices.get(self.selected_device_id or "")
        if not dev:
            return
        if dev.kind == "MTP_PHONE":
            if self.current_mtp_trail:
                self.current_mtp_trail.pop()
                self._load_mtp_directory(dev)
        elif self.current_disk_path:
            root_drive = dev.drive_letter + "\\"
            if os.path.normpath(self.current_disk_path) != os.path.normpath(root_drive):
                parent = os.path.dirname(os.path.normpath(self.current_disk_path))
                if not parent.endswith("\\"):
                    parent += "\\"
                self._load_disk_directory(parent)

    def _export_entry(self, entry: ExplorerEntry) -> None:
        dest_dir = filedialog.askdirectory(title="Qayerga saqlash kerak?")
        if not dest_dir:
            return
        dev = self.devices.get(self.selected_device_id or "")
        if not dev:
            return

        def worker():
            ok = False
            if entry.is_mtp:
                ok = copy_mtp_item_to_pc(dev.mtp_path_hint, self.current_mtp_trail, entry.name, dest_dir)
            else:
                try:
                    copy_disk_item_to_pc(entry.full_path, dest_dir)
                    ok = True
                except Exception:
                    ok = False
            self.root.after(
                0,
                lambda: messagebox.showinfo(
                    APP_NAME,
                    f"'{entry.name}' muvaffaqiyatli saqlandi!" if ok else f"'{entry.name}' nusxalanmadi.",
                ),
            )

        threading.Thread(target=worker, daemon=True).start()

    def _start_tray_icon(self) -> None:
        try:
            img = Image.open(self.icon_png) if os.path.exists(self.icon_png) else Image.new("RGB", (64, 64), "#00E5FF")
            menu = pystray.Menu(
                pystray.MenuItem("Ochish (USB Manager Pro)", lambda _i, _m: self.root.after(0, self.show_from_tray), default=True),
                pystray.MenuItem("Chiqish", lambda _i, _m: self.root.after(0, self.quit_app)),
            )
            self.tray_icon = pystray.Icon("USBManagerPro", img, APP_NAME, menu)
            threading.Thread(target=self.tray_icon.run, daemon=True).start()
        except Exception:
            self.tray_icon = None

    def hide_to_tray(self) -> None:
        self.root.withdraw()

    def show_from_tray(self) -> None:
        self.root.deiconify()
        self.root.lift()
        self.root.focus_force()
        self.on_hardware_changed(force_announce=True)

    def _poll_wake_flag(self) -> None:
        if self._is_exiting:
            return
        if os.path.exists(self.wake_flag_path):
            try:
                os.remove(self.wake_flag_path)
            except OSError:
                pass
            self.show_from_tray()
        self.root.after(450, self._poll_wake_flag)

    def quit_app(self) -> None:
        self._is_exiting = True
        self.watcher.stop()
        self.tts.stop()
        self.popup.dismiss()
        if self.tray_icon is not None:
            try:
                self.tray_icon.stop()
            except Exception:
                pass
        self.root.destroy()

    def run(self) -> None:
        self.root.mainloop()


def main() -> None:
    start_in_tray = "--tray" in sys.argv
    mutex = win32event.CreateMutex(None, False, "Local\\USBManagerPro_SingleInstance_Mutex")
    if win32api.GetLastError() == winerror.ERROR_ALREADY_EXISTS:
        # Signal existing background instance to open its window unless --tray was passed
        if not start_in_tray:
            flag = os.path.join(app_data_dir(), "wake_window.flag")
            with open(flag, "w", encoding="utf-8") as f:
                f.write(str(time.time()))
        return

    app = UsbManagerProApp(start_in_tray=start_in_tray)
    try:
        app.run()
    finally:
        if mutex:
            win32api.CloseHandle(mutex)


if __name__ == "__main__":
    main()
