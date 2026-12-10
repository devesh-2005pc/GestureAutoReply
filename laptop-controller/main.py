"""Entry point and control interface for GestureReply AI Laptop Webcam Controller."""

from __future__ import annotations

import argparse
import threading
import time
import tkinter as tk
from tkinter import ttk
from typing import Optional

import cv2

from camera import WebcamCapture
from gesture_detector import DetectionStatus, MediaPipeLaptopGestureDetector
from websocket_client import GestureWebSocketClient


class LaptopControllerRunner:
    """Coordinates webcam capture, MediaPipe gesture detection, and WebSocket command dispatch."""

    def __init__(self, camera_index: int = 0, show_preview: bool = True) -> None:
        self.camera = WebcamCapture(camera_index=camera_index)
        self.detector = MediaPipeLaptopGestureDetector()
        self.ws_client = GestureWebSocketClient(on_status_change=self._on_ws_status)
        self.show_preview = show_preview

        self._running = False
        self._thread: Optional[threading.Thread] = None
        self._ws_status = "DISCONNECTED"
        self._ws_error: Optional[str] = None
        self._latest_status = DetectionStatus()
        self._last_sent_command: Optional[str] = None

    def _on_ws_status(self, status: str, error: Optional[str]) -> None:
        self._ws_status = status
        self._ws_error = error

    @property
    def is_running(self) -> bool:
        return self._running

    @property
    def snapshot(self) -> dict:
        return {
            "running": self._running,
            "ws_status": self._ws_status,
            "ws_error": self._ws_error,
            "detection": self._latest_status,
            "last_sent_command": self._last_sent_command,
        }

    def start(self, host: str, port: int, token: str) -> Optional[str]:
        if self._running:
            return None

        if not token.strip():
            return "Pairing token is required. Enter the token shown on your Android phone."
        ok, cam_err = self.camera.start()
        if not ok:
            return cam_err

        try:
            self.detector.start()
        except Exception as exc:
            self.camera.stop()
            return str(exc)

        self.ws_client.start(host=host, port=port, token=token)
        self._running = True
        self._thread = threading.Thread(target=self._loop, daemon=True, name="LaptopGestureLoop")
        self._thread.start()
        return None

    def recalibrate(self) -> None:
        self.detector.recalibrate()

    def stop(self) -> None:
        self._running = False
        if self._thread is not None and self._thread.is_alive():
            self._thread.join(timeout=2.0)
        self._thread = None
        self.ws_client.stop()
        self.detector.close()
        self.camera.stop()
        if self.show_preview:
            try:
                cv2.destroyAllWindows()
            except Exception:
                pass

    def _loop(self) -> None:
        while self._running:
            sample = self.camera.read_frame()
            if sample is None:
                time.sleep(0.02)
                continue

            ts_ms = int(time.monotonic() * 1000)
            status, command = self.detector.process_frame(
                rgb_frame=sample.rgb_frame,
                timestamp_ms=ts_ms,
                low_light=sample.low_light,
            )
            self._latest_status = status

            if command is not None:
                if self.ws_client.send_command(command):
                    self._last_sent_command = command

            if self.show_preview:
                annotated = sample.bgr_frame.copy()
                face_label = "Face: OK" if status.face_detected else "Face: Searching"
                calib_label = "Calibrated" if status.is_calibrated else "Calibrating..."
                gesture_label = status.active_gesture or "Neutral"
                cv2.putText(
                    annotated,
                    f"{face_label} | {calib_label} | WS: {self._ws_status}",
                    (12, 28),
                    cv2.FONT_HERSHEY_SIMPLEX,
                    0.55,
                    (34, 211, 238),
                    2,
                )
                cv2.putText(
                    annotated,
                    f"Gesture: {gesture_label} | Smile: {status.smile_score:.2f}",
                    (12, 56),
                    cv2.FONT_HERSHEY_SIMPLEX,
                    0.55,
                    (16, 185, 129),
                    2,
                )
                if status.low_light_warning:
                    cv2.putText(
                        annotated,
                        "Low lighting detected",
                        (12, 84),
                        cv2.FONT_HERSHEY_SIMPLEX,
                        0.55,
                        (0, 180, 255),
                        2,
                    )
                cv2.imshow("GestureReply AI - Laptop Webcam", annotated)
                key = cv2.waitKey(1) & 0xFF
                if key == ord("q"):
                    self._running = False
                    break
                if key == ord("c"):
                    self.recalibrate()

            time.sleep(0.03)


def launch_gui(args: argparse.Namespace) -> None:
    runner = LaptopControllerRunner(camera_index=args.camera, show_preview=not args.no_preview)

    root = tk.Tk()
    root.title("GestureReply AI — Laptop Controller")
    root.geometry("430x380")
    root.configure(bg="#0B1220")

    style = ttk.Style()
    style.theme_use("clam")

    host_var = tk.StringVar(value=args.ip)
    port_var = tk.StringVar(value=str(args.port))
    token_var = tk.StringVar(value=args.token)
    status_var = tk.StringVar(value="Idle — Enter phone Wi-Fi IP & pairing token")
    gesture_var = tk.StringVar(value="Face: -- | Gesture: --")

    container = tk.Frame(root, bg="#0B1220", padx=18, pady=16)
    container.pack(fill="both", expand=True)

    tk.Label(
        container,
        text="GestureReply AI Laptop Controller",
        fg="#F8FAFC",
        bg="#0B1220",
        font=("Segoe UI", 14, "bold"),
    ).pack(anchor="w")

    tk.Label(
        container,
        text="Sends NEXT / PREVIOUS / CONFIRM / CANCEL over local Wi-Fi.\nWebcam frames stay on your laptop.",
        fg="#94A3B8",
        bg="#0B1220",
        justify="left",
        font=("Segoe UI", 9),
    ).pack(anchor="w", pady=(4, 12))

    def add_field(label: str, var: tk.StringVar) -> None:
        tk.Label(container, text=label, fg="#CBD5E1", bg="#0B1220", font=("Segoe UI", 9)).pack(anchor="w")
        tk.Entry(
            container,
            textvariable=var,
            bg="#131D33",
            fg="#F8FAFC",
            insertbackground="#22D3EE",
            relief="flat",
        ).pack(fill="x", pady=(2, 8), ipady=5)

    add_field("Android Phone Wi-Fi IP", host_var)
    add_field("WebSocket Port", port_var)
    add_field("Pairing Token", token_var)

    tk.Label(container, textvariable=status_var, fg="#22D3EE", bg="#0B1220", font=("Segoe UI", 9, "bold")).pack(
        anchor="w", pady=(6, 2)
    )
    tk.Label(container, textvariable=gesture_var, fg="#10B981", bg="#0B1220", font=("Segoe UI", 9)).pack(
        anchor="w", pady=(0, 12)
    )

    btn_row = tk.Frame(container, bg="#0B1220")
    btn_row.pack(fill="x")

    def on_start() -> None:
        try:
            port_num = int(port_var.get().strip())
        except ValueError:
            status_var.set("Error: Invalid port number")
            return
        err = runner.start(host_var.get(), port_num, token_var.get())
        if err:
            status_var.set(f"Error: {err}")
        else:
            status_var.set("Running — Connecting to phone...")

    def on_stop() -> None:
        runner.stop()
        status_var.set("Stopped")

    tk.Button(
        btn_row,
        text="Start",
        command=on_start,
        bg="#22D3EE",
        fg="#070B14",
        font=("Segoe UI", 10, "bold"),
        relief="flat",
        padx=14,
        pady=6,
    ).pack(side="left", padx=(0, 8))

    tk.Button(
        btn_row,
        text="Stop",
        command=on_stop,
        bg="#F43F5E",
        fg="#F8FAFC",
        font=("Segoe UI", 10, "bold"),
        relief="flat",
        padx=14,
        pady=6,
    ).pack(side="left", padx=(0, 8))

    tk.Button(
        btn_row,
        text="Recalibrate",
        command=runner.recalibrate,
        bg="#1E293B",
        fg="#F8FAFC",
        font=("Segoe UI", 10),
        relief="flat",
        padx=12,
        pady=6,
    ).pack(side="left")

    def poll_ui() -> None:
        snap = runner.snapshot
        if snap["running"]:
            ws_msg = snap["ws_status"]
            if snap["ws_error"]:
                ws_msg = f"{ws_msg} ({snap['ws_error'][:48]})"
            status_var.set(f"Connection: {ws_msg}")
            det: DetectionStatus = snap["detection"]
            face_txt = "Detected" if det.face_detected else "Searching"
            gest_txt = det.active_gesture or "Neutral"
            last_cmd = snap["last_sent_command"] or "--"
            gesture_var.set(f"Face: {face_txt} | Active: {gest_txt} | Last Cmd: {last_cmd}")
        root.after(150, poll_ui)

    def on_close() -> None:
        runner.stop()
        root.destroy()

    root.protocol("WM_DELETE_WINDOW", on_close)
    root.after(150, poll_ui)
    root.mainloop()


def main() -> None:
    parser = argparse.ArgumentParser(description="GestureReply AI Laptop Webcam Controller")
    parser.add_argument("--ip", default="192.168.1.100", help="Phone local Wi-Fi IP address")
    parser.add_argument("--port", type=int, default=8765, help="Android WebSocket server port")
    parser.add_argument("--token", default="", help="Pairing token shown on Android")
    parser.add_argument("--camera", type=int, default=0, help="OpenCV webcam device index")
    parser.add_argument("--no-preview", action="store_true", help="Disable OpenCV preview window")
    parser.add_argument("--headless", action="store_true", help="Run without Tkinter GUI")
    args = parser.parse_args()

    if args.headless:
        runner = LaptopControllerRunner(camera_index=args.camera, show_preview=not args.no_preview)
        err = runner.start(args.ip, args.port, args.token)
        if err:
            raise SystemExit(f"Failed to start: {err}")
        try:
            while runner.is_running:
                time.sleep(0.25)
        except KeyboardInterrupt:
            pass
        finally:
            runner.stop()
    else:
        launch_gui(args)


if __name__ == "__main__":
    main()
