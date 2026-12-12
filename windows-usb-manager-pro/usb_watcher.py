import os
import shutil
import string
import threading
import time
from dataclasses import dataclass, field
from typing import Callable, List, Optional

import psutil
import pythoncom
import win32api
import win32con
import win32file
import win32gui
import win32com.client
import wmi


WM_DEVICECHANGE = 0x0219
DBT_DEVICEARRIVAL = 0x8000
DBT_DEVICEREMOVECOMPLETE = 0x8004
DBT_DEVNODES_CHANGED = 0x0007
CSIDL_DRIVES = 17  # My Computer / This PC


@dataclass
class UsbStorageDevice:
    device_id: str
    kind: str  # "USB_DISK" or "MTP_PHONE"
    model: str
    manufacturer: str
    drive_letter: str  # e.g. "E:" or "MTP"
    file_system: str
    serial_number: str
    total_bytes: int
    used_bytes: int
    free_bytes: int
    mtp_path_hint: str = ""
    extra_storages: List[dict] = field(default_factory=list)

    @property
    def used_percent(self) -> float:
        if self.total_bytes <= 0:
            return 0.0
        return max(0.0, min(1.0, self.used_bytes / self.total_bytes))


@dataclass
class ExplorerEntry:
    name: str
    full_path: str
    is_dir: bool
    size_bytes: int
    modified_str: str
    is_mtp: bool = False
    shell_item: object = None


def format_gb_mb(num_bytes: int) -> str:
    if num_bytes <= 0:
        return "0 MB"
    mb = num_bytes / (1024.0 * 1024.0)
    gb = num_bytes / (1024.0 * 1024.0 * 1024.0)
    if gb >= 1.0:
        return f"{gb:.2f} GB ({mb:,.0f} MB)"
    return f"{mb:.1f} MB"


def format_short_size(num_bytes: int) -> str:
    if num_bytes < 1024:
        return f"{num_bytes} B"
    kb = num_bytes / 1024.0
    if kb < 1024.0:
        return f"{kb:.1f} KB"
    mb = kb / 1024.0
    if mb < 1024.0:
        return f"{mb:.1f} MB"
    gb = mb / 1024.0
    return f"{gb:.2f} GB"


def _parse_wpd_size_text(text: str) -> int:
    """Parses Shell property strings like '118 GB' or '45.2 GB' into approximate bytes if numeric raw value isn't given."""
    if not text:
        return 0
    cleaned = text.strip().replace(",", ".").replace("\xa0", " ")
    parts = cleaned.split()
    if not parts:
        return 0
    try:
        val = float("".join(ch for ch in parts[0] if ch.isdigit() or ch == "."))
    except ValueError:
        return 0
    unit = parts[1].upper() if len(parts) > 1 else "B"
    if "TB" in unit:
        return int(val * (1024 ** 4))
    if "GB" in unit:
        return int(val * (1024 ** 3))
    if "MB" in unit:
        return int(val * (1024 ** 2))
    if "KB" in unit:
        return int(val * 1024)
    return int(val)


def scan_usb_and_mtp_devices() -> List[UsbStorageDevice]:
    """Enumerates real Windows USB Mass Storage drives (WMI + Win32) and MTP/WPD phones (Shell COM)."""
    pythoncom.CoInitialize()
    results: List[UsbStorageDevice] = []
    seen_ids = set()

    try:
        c = wmi.WMI()
        usb_disks = []
        try:
            usb_disks = c.Win32_DiskDrive(InterfaceType="USB")
        except Exception:
            usb_disks = []

        mapped_letters = set()
        for disk in usb_disks:
            model = (disk.Model or disk.Caption or "USB Fleshka").strip()
            mfg = (disk.Manufacturer or "USB").strip()
            serial = (disk.SerialNumber or "Noma'lum").strip()
            disk_size = int(disk.Size or 0)
            partitions = disk.associators("Win32_DiskDriveToDiskPartition")
            found_logical = False
            for part in partitions:
                logical_disks = part.associators("Win32_LogicalDiskToPartition")
                for ld in logical_disks:
                    found_logical = True
                    letter = ld.DeviceID  # e.g. "E:"
                    mapped_letters.add(letter.upper())
                    fs = (ld.FileSystem or "FAT32").strip()
                    vol_name = (ld.VolumeName or "").strip()
                    display_model = f"{model} ({vol_name})" if vol_name and vol_name.lower() not in model.lower() else model
                    total_b = int(ld.Size or disk_size or 0)
                    free_b = int(ld.FreeSpace or 0)
                    if total_b == 0:
                        try:
                            usage = psutil.disk_usage(letter + "\\")
                            total_b, free_b = usage.total, usage.free
                        except Exception:
                            pass
                    used_b = max(0, total_b - free_b)
                    uid = f"DISK:{letter}:{serial}"
                    if uid not in seen_ids:
                        seen_ids.add(uid)
                        results.append(
                            UsbStorageDevice(
                                device_id=uid,
                                kind="USB_DISK",
                                model=display_model,
                                manufacturer=mfg,
                                drive_letter=letter,
                                file_system=fs,
                                serial_number=serial,
                                total_bytes=total_b,
                                used_bytes=used_b,
                                free_bytes=free_b,
                            )
                        )
            if not found_logical:
                uid = f"DISK_RAW:{disk.DeviceID}"
                if uid not in seen_ids:
                    seen_ids.add(uid)
                    results.append(
                        UsbStorageDevice(
                            device_id=uid,
                            kind="USB_DISK",
                            model=model,
                            manufacturer=mfg,
                            drive_letter="Ulanmoqda",
                            file_system="RAW / Unmounted",
                            serial_number=serial,
                            total_bytes=disk_size,
                            used_bytes=0,
                            free_bytes=disk_size,
                        )
                    )

        # Fallback check for removable drive letters not returned as InterfaceType='USB' (e.g. USB card readers)
        for letter_char in string.ascii_uppercase:
            drive_root = f"{letter_char}:\\"
            letter_key = f"{letter_char}:"
            if letter_key in mapped_letters:
                continue
            try:
                if win32file.GetDriveType(drive_root) == win32con.DRIVE_REMOVABLE:
                    usage = psutil.disk_usage(drive_root)
                    vol_info = win32api.GetVolumeInformation(drive_root)
                    vol_label = vol_info[0] or "USB Xotira"
                    fs = vol_info[4] or "FAT32"
                    serial = f"{vol_info[1]:08X}"
                    uid = f"REM:{letter_key}:{serial}"
                    if uid not in seen_ids:
                        seen_ids.add(uid)
                        results.append(
                            UsbStorageDevice(
                                device_id=uid,
                                kind="USB_DISK",
                                model=vol_label,
                                manufacturer="Removable Drive",
                                drive_letter=letter_key,
                                file_system=fs,
                                serial_number=serial,
                                total_bytes=usage.total,
                                used_bytes=usage.used,
                                free_bytes=usage.free,
                            )
                        )
            except Exception:
                continue

        # Scan Windows Portable Devices (MTP Phones / Tablets) via Shell.Application COM
        try:
            shell = win32com.client.Dispatch("Shell.Application")
            this_pc = shell.Namespace(CSIDL_DRIVES)
            if this_pc is not None:
                for item in this_pc.Items():
                    item_path = str(item.Path or "")
                    # Portable devices in Windows Shell have GUID paths like ::{20D04FE0-...}\\\?\usb#...
                    is_portable = ("::{" in item_path and "usb" in item_path.lower()) or (
                        "portable" in str(item.Type or "").lower()
                    )
                    if not is_portable:
                        continue
                    phone_name = str(item.Name or "Telefon (MTP)").strip()
                    total_b = 0
                    free_b = 0
                    sub_storages = []
                    try:
                        folder = item.GetFolder
                        if folder is not None:
                            for sub in folder.Items():
                                sub_name = str(sub.Name or "Telefon xotirasi")
                                # Columns 2/3/4 on WPD items often expose Free Space / Total Size
                                col_free = str(folder.GetDetailsOf(sub, 2) or "")
                                col_total = str(folder.GetDetailsOf(sub, 3) or "")
                                s_free = _parse_wpd_size_text(col_free)
                                s_total = _parse_wpd_size_text(col_total)
                                if s_total == 0:
                                    # Try ExtendedProperty for Capacity / FreeSpace
                                    try:
                                        s_total = int(sub.ExtendedProperty("System.Capacity") or 0)
                                        s_free = int(sub.ExtendedProperty("System.FreeSpace") or 0)
                                    except Exception:
                                        pass
                                total_b += s_total
                                free_b += s_free
                                sub_storages.append(
                                    {
                                        "name": sub_name,
                                        "total_bytes": s_total,
                                        "free_bytes": s_free,
                                    }
                                )
                    except Exception:
                        pass

                    used_b = max(0, total_b - free_b)
                    uid = f"MTP:{phone_name}:{item_path}"
                    if uid not in seen_ids:
                        seen_ids.add(uid)
                        results.append(
                            UsbStorageDevice(
                                device_id=uid,
                                kind="MTP_PHONE",
                                model=phone_name,
                                manufacturer="Telefon / MTP Qurilma",
                                drive_letter="MTP",
                                file_system="MTP / WPD",
                                serial_number="USB-MTP",
                                total_bytes=total_b,
                                used_bytes=used_b,
                                free_bytes=free_b,
                                mtp_path_hint=item_path,
                                extra_storages=sub_storages,
                            )
                        )
        except Exception:
            pass
    finally:
        pythoncom.CoUninitialize()

    return results


def list_disk_directory(path: str) -> List[ExplorerEntry]:
    entries: List[ExplorerEntry] = []
    if not os.path.exists(path):
        return entries
    with os.scandir(path) as it:
        for entry in it:
            try:
                is_dir = entry.is_dir(follow_symlinks=False)
                stat = entry.stat(follow_symlinks=False)
                mod = time.strftime("%Y-%m-%d %H:%M", time.localtime(stat.st_mtime))
                entries.append(
                    ExplorerEntry(
                        name=entry.name,
                        full_path=entry.path,
                        is_dir=is_dir,
                        size_bytes=0 if is_dir else stat.st_size,
                        modified_str=mod,
                        is_mtp=False,
                    )
                )
            except Exception:
                continue
    entries.sort(key=lambda e: (not e.is_dir, e.name.lower()))
    return entries


def list_mtp_children(device_path_hint: str, folder_trail: List[str]) -> List[ExplorerEntry]:
    """Navigates inside a connected phone's MTP storage using Windows Shell COM."""
    pythoncom.CoInitialize()
    entries: List[ExplorerEntry] = []
    try:
        shell = win32com.client.Dispatch("Shell.Application")
        this_pc = shell.Namespace(CSIDL_DRIVES)
        target_folder = None
        for item in this_pc.Items():
            if str(item.Path or "") == device_path_hint:
                target_folder = item.GetFolder
                break
        if target_folder is None:
            return entries

        for segment in folder_trail:
            found_next = None
            for sub in target_folder.Items():
                if str(sub.Name or "") == segment:
                    found_next = sub.GetFolder
                    break
            if found_next is None:
                return entries
            target_folder = found_next

        for child in target_folder.Items():
            is_dir = bool(child.IsFolder)
            name = str(child.Name or "Nomsiz")
            size_val = 0
            if not is_dir:
                try:
                    size_val = int(child.Size or 0)
                except Exception:
                    size_val = 0
                if size_val == 0:
                    try:
                        size_val = _parse_wpd_size_text(str(target_folder.GetDetailsOf(child, 2) or ""))
                    except Exception:
                        pass
            entries.append(
                ExplorerEntry(
                    name=name,
                    full_path="/".join(folder_trail + [name]),
                    is_dir=is_dir,
                    size_bytes=size_val,
                    modified_str="MTP",
                    is_mtp=True,
                )
            )
    finally:
        pythoncom.CoUninitialize()

    entries.sort(key=lambda e: (not e.is_dir, e.name.lower()))
    return entries


def copy_mtp_item_to_pc(device_path_hint: str, folder_trail: List[str], item_name: str, dest_dir: str) -> bool:
    """Copies a file or folder from an MTP phone directly to a Windows PC folder using Shell CopyHere."""
    pythoncom.CoInitialize()
    try:
        os.makedirs(dest_dir, exist_ok=True)
        shell = win32com.client.Dispatch("Shell.Application")
        this_pc = shell.Namespace(CSIDL_DRIVES)
        target_folder = None
        for item in this_pc.Items():
            if str(item.Path or "") == device_path_hint:
                target_folder = item.GetFolder
                break
        if target_folder is None:
            return False

        for segment in folder_trail:
            found_next = None
            for sub in target_folder.Items():
                if str(sub.Name or "") == segment:
                    found_next = sub.GetFolder
                    break
            if found_next is None:
                return False
            target_folder = found_next

        target_item = None
        for child in target_folder.Items():
            if str(child.Name or "") == item_name:
                target_item = child
                break
        if target_item is None:
            return False

        dest_namespace = shell.NameSpace(dest_dir)
        if dest_namespace is None:
            return False
        dest_namespace.CopyHere(target_item, 16)
        return True
    except Exception:
        return False
    finally:
        pythoncom.CoUninitialize()


def copy_disk_item_to_pc(src_path: str, dest_dir: str) -> str:
    os.makedirs(dest_dir, exist_ok=True)
    base = os.path.basename(src_path)
    target = os.path.join(dest_dir, base)
    if os.path.isdir(src_path):
        if os.path.exists(target):
            target = os.path.join(dest_dir, f"{base}_{int(time.time())}")
        shutil.copytree(src_path, target)
    else:
        shutil.copy2(src_path, target)
    return target


class Win32UsbWatcher:
    """Listens to native Windows WM_DEVICECHANGE events in a hidden message window."""

    def __init__(self, on_change: Callable[[], None]):
        self._on_change = on_change
        self._thread: Optional[threading.Thread] = None
        self._hwnd = None
        self._debounce_timer: Optional[threading.Timer] = None

    def start(self) -> None:
        if self._thread and self._thread.is_alive():
            return
        self._thread = threading.Thread(target=self._message_loop, daemon=True)
        self._thread.start()

    def stop(self) -> None:
        if self._hwnd:
            try:
                win32gui.PostMessage(self._hwnd, win32con.WM_CLOSE, 0, 0)
            except Exception:
                pass

    def _trigger_debounced(self) -> None:
        if self._debounce_timer:
            self._debounce_timer.cancel()
        self._debounce_timer = threading.Timer(0.65, self._on_change)
        self._debounce_timer.daemon = True
        self._debounce_timer.start()

    def _wnd_proc(self, hwnd, msg, wparam, lparam):
        if msg == WM_DEVICECHANGE and wparam in (DBT_DEVICEARRIVAL, DBT_DEVICEREMOVECOMPLETE, DBT_DEVNODES_CHANGED):
            self._trigger_debounced()
        elif msg == win32con.WM_DESTROY:
            win32gui.PostQuitMessage(0)
        return win32gui.DefWindowProc(hwnd, msg, wparam, lparam)

    def _message_loop(self) -> None:
        wc = win32gui.WNDCLASS()
        wc.lpszClassName = "USBManagerProWatcherWnd"
        wc.lpfnWndProc = self._wnd_proc
        wc.hInstance = win32api.GetModuleHandle(None)
        try:
            class_atom = win32gui.RegisterClass(wc)
        except Exception:
            class_atom = wc.lpszClassName
        self._hwnd = win32gui.CreateWindow(
            class_atom,
            "USBManagerProWatcher",
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            wc.hInstance,
            None,
        )
        win32gui.PumpMessages()
