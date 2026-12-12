import asyncio
import hashlib
import math
import os
import queue
import struct
import threading
import wave
import winsound
from ctypes import windll, create_unicode_buffer

import edge_tts
import pyttsx3


def _mci_send(cmd: str) -> None:
    buf = create_unicode_buffer(256)
    windll.winmm.mciSendStringW(cmd, buf, 255, 0)


class UzbekTtsEngine:
    """Plays a crisp 'dud' notification chime and speaks Uzbek TTS using edge-tts with offline SAPI fallback."""

    def __init__(self, cache_dir: str, voice: str = "uz-UZ-MadinaNeural"):
        self.cache_dir = cache_dir
        self.voice = voice
        os.makedirs(self.cache_dir, exist_ok=True)
        self.chime_path = os.path.join(self.cache_dir, "usb_dud_chime.wav")
        self._ensure_dud_chime()
        self._queue: "queue.Queue[tuple[str, bool]]" = queue.Queue()
        self._stop_event = threading.Event()
        self._enabled = True
        self._worker = threading.Thread(target=self._run_loop, daemon=True)
        self._worker.start()

    @property
    def enabled(self) -> bool:
        return self._enabled

    @enabled.setter
    def enabled(self, value: bool) -> None:
        self._enabled = bool(value)

    def _ensure_dud_chime(self) -> None:
        if os.path.exists(self.chime_path):
            return
        sample_rate = 22050
        duration_sec = 0.16
        freq_hz = 740.0
        n_samples = int(sample_rate * duration_sec)
        with wave.open(self.chime_path, "w") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(sample_rate)
            frames = bytearray()
            for i in range(n_samples):
                t = i / sample_rate
                envelope = math.sin(math.pi * (i / n_samples))
                val = int(18000 * envelope * math.sin(2.0 * math.pi * freq_hz * t))
                frames.extend(struct.pack("<h", val))
            wf.writeframes(bytes(frames))

    def play_dud_chime(self) -> None:
        try:
            winsound.PlaySound(self.chime_path, winsound.SND_FILENAME | winsound.SND_NODEFAULT)
        except Exception:
            try:
                winsound.Beep(740, 150)
            except Exception:
                pass

    def speak(self, text: str, with_chime: bool = True) -> None:
        if not self._enabled or not text:
            return
        self._queue.put((text, with_chime))

    def stop(self) -> None:
        self._stop_event.set()
        self._queue.put(("", False))

    def _run_loop(self) -> None:
        while not self._stop_event.is_set():
            try:
                text, with_chime = self._queue.get(timeout=0.5)
            except queue.Empty:
                continue
            if self._stop_event.is_set() or not text:
                continue
            try:
                if with_chime:
                    self.play_dud_chime()
                mp3_path = self._get_or_synthesize_mp3(text)
                if mp3_path and os.path.exists(mp3_path):
                    self._play_mp3_blocking(mp3_path)
                else:
                    self._speak_sapi_offline(text)
            except Exception:
                self._speak_sapi_offline(text)

    def _get_or_synthesize_mp3(self, text: str) -> str | None:
        digest = hashlib.sha256(f"{self.voice}:{text}".encode("utf-8")).hexdigest()[:20]
        target = os.path.join(self.cache_dir, f"tts_{digest}.mp3")
        if os.path.exists(target) and os.path.getsize(target) > 512:
            return target
        try:
            loop = asyncio.new_event_loop()
            asyncio.set_event_loop(loop)
            try:
                comm = edge_tts.Communicate(text, self.voice)
                loop.run_until_complete(comm.save(target))
            finally:
                loop.close()
            if os.path.exists(target) and os.path.getsize(target) > 512:
                return target
        except Exception:
            if os.path.exists(target):
                try:
                    os.remove(target)
                except OSError:
                    pass
        return None

    def _play_mp3_blocking(self, mp3_path: str) -> None:
        alias = "usb_mgr_tts"
        try:
            _mci_send(f"close {alias}")
        except Exception:
            pass
        _mci_send(f'open "{mp3_path}" type mpegvideo alias {alias}')
        _mci_send(f"play {alias} wait")
        _mci_send(f"close {alias}")

    def _speak_sapi_offline(self, text: str) -> None:
        try:
            engine = pyttsx3.init()
            engine.setProperty("rate", 160)
            engine.say(text)
            engine.runAndWait()
            engine.stop()
        except Exception:
            pass
