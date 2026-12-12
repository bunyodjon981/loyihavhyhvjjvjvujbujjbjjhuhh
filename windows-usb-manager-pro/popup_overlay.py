import os
import tkinter as tk
import customtkinter as ctk
from PIL import Image


class BottomRightUsbPopup:
    """Displays a 3-second bottom-right toast window with a USB icon and device model name."""

    def __init__(self, root: ctk.CTk, icon_path: str):
        self.root = root
        self.icon_path = icon_path
        self._window: ctk.CTkToplevel | None = None
        self._after_id: str | None = None

    def show(self, title: str, model_name: str, is_connected: bool = True, duration_ms: int = 3000) -> None:
        self.dismiss()

        win = ctk.CTkToplevel(self.root)
        win.overrideredirect(True)
        win.attributes("-topmost", True)
        try:
            win.attributes("-alpha", 0.96)
        except Exception:
            pass

        width = 340
        height = 92
        screen_w = self.root.winfo_screenwidth()
        screen_h = self.root.winfo_screenheight()
        x = max(12, screen_w - width - 22)
        y = max(12, screen_h - height - 64)
        win.geometry(f"{width}x{height}+{x}+{y}")

        accent = "#00E5FF" if is_connected else "#FF5252"
        frame = ctk.CTkFrame(
            win,
            fg_color="#0E1B33",
            border_color=accent,
            border_width=2,
            corner_radius=16,
        )
        frame.pack(fill="both", expand=True)

        content = ctk.CTkFrame(frame, fg_color="transparent")
        content.pack(fill="both", expand=True, padx=14, pady=12)

        if os.path.exists(self.icon_path):
            try:
                pil_img = Image.open(self.icon_path).resize((48, 48), Image.Resampling.LANCZOS)
                ctk_img = ctk.CTkImage(light_image=pil_img, dark_image=pil_img, size=(48, 48))
                img_label = ctk.CTkLabel(content, image=ctk_img, text="")
                img_label.pack(side="left", padx=(0, 12))
            except Exception:
                pass

        text_col = ctk.CTkFrame(content, fg_color="transparent")
        text_col.pack(side="left", fill="both", expand=True)

        title_lbl = ctk.CTkLabel(
            text_col,
            text=title,
            font=ctk.CTkFont(size=15, weight="bold"),
            text_color=accent,
            anchor="w",
        )
        title_lbl.pack(fill="x", pady=(2, 2))

        model_lbl = ctk.CTkLabel(
            text_col,
            text=model_name,
            font=ctk.CTkFont(size=13),
            text_color="#F1F5F9",
            anchor="w",
            wraplength=230,
            justify="left",
        )
        model_lbl.pack(fill="x")

        frame.bind("<Button-1>", lambda _e: self.dismiss())
        self._window = win
        self._after_id = self.root.after(duration_ms, self.dismiss)

    def dismiss(self) -> None:
        if self._after_id is not None:
            try:
                self.root.after_cancel(self._after_id)
            except Exception:
                pass
            self._after_id = None
        if self._window is not None:
            try:
                self._window.destroy()
            except Exception:
                pass
            self._window = None
