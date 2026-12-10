"""Authenticated local Wi-Fi WebSocket client for GestureReply AI."""

from __future__ import annotations

import asyncio
import json
import queue
import socket
import threading
import time
from typing import Callable, Optional

import websockets


def build_auth_payload(token: str, device_name: Optional[str] = None) -> str:
    return json.dumps(
        {
            "type": "AUTH",
            "token": token.strip(),
            "device": device_name or socket.gethostname(),
        }
    )


def build_command_payload(command: str) -> str:
    return json.dumps(
        {
            "type": "COMMAND",
            "command": command.upper(),
            "ts": int(time.time() * 1000),
        }
    )


class GestureWebSocketClient:
    """
    Runs an asyncio WebSocket client on a background daemon thread,
    authenticates with the Android app's pairing token, sends commands,
    and reconnects cleanly after Wi-Fi interruptions.
    """

    VALID_COMMANDS = {"NEXT", "PREVIOUS", "CONFIRM", "CANCEL"}

    def __init__(
        self,
        on_status_change: Optional[Callable[[str, Optional[str]], None]] = None,
    ) -> None:
        self._on_status_change = on_status_change
        self._status = "DISCONNECTED"
        self._last_error: Optional[str] = None
        self._stop_event = threading.Event()
        self._thread: Optional[threading.Thread] = None
        self._cmd_queue: "queue.Queue[str]" = queue.Queue(maxsize=32)

    @property
    def status(self) -> str:
        return self._status

    @property
    def last_error(self) -> Optional[str]:
        return self._last_error

    def _set_status(self, status: str, error: Optional[str] = None) -> None:
        self._status = status
        self._last_error = error
        if self._on_status_change is not None:
            self._on_status_change(status, error)

    def start(self, host: str, port: int, token: str) -> None:
        self.stop()
        self._stop_event.clear()
        while not self._cmd_queue.empty():
            try:
                self._cmd_queue.get_nowait()
            except queue.Empty:
                break

        uri = f"ws://{host.strip()}:{int(port)}"
        self._thread = threading.Thread(
            target=self._run_loop,
            args=(uri, token.strip()),
            daemon=True,
            name="GestureReplyWsClient",
        )
        self._thread.start()

    def send_command(self, command: str) -> bool:
        normalized = command.strip().upper()
        if normalized not in self.VALID_COMMANDS:
            return False
        if self._status != "CONNECTED":
            return False
        try:
            self._cmd_queue.put_nowait(normalized)
            return True
        except queue.Full:
            return False

    def stop(self) -> None:
        self._stop_event.set()
        if self._thread is not None and self._thread.is_alive():
            self._thread.join(timeout=2.0)
        self._thread = None
        self._set_status("DISCONNECTED", None)

    def _run_loop(self, uri: str, token: str) -> None:
        asyncio.run(self._async_session(uri, token))

    async def _async_session(self, uri: str, token: str) -> None:
        while not self._stop_event.is_set():
            self._set_status("CONNECTING", None)
            try:
                async with websockets.connect(uri, ping_interval=10, ping_timeout=5) as ws:
                    await ws.send(build_auth_payload(token))
                    raw_reply = await asyncio.wait_for(ws.recv(), timeout=5.0)
                    reply = json.loads(raw_reply)
                    if reply.get("type") != "AUTH_OK":
                        msg = reply.get("message", "Pairing token rejected by phone")
                        self._set_status("AUTH_FAILED", msg)
                        return

                    self._set_status("CONNECTED", None)
                    last_ping = time.monotonic()

                    while not self._stop_event.is_set():
                        # Drain queued gesture commands
                        try:
                            cmd = self._cmd_queue.get_nowait()
                            await ws.send(build_command_payload(cmd))
                        except queue.Empty:
                            pass

                        # Check incoming ACK/PONG messages without blocking loop
                        try:
                            incoming = await asyncio.wait_for(ws.recv(), timeout=0.05)
                            _ = incoming
                        except asyncio.TimeoutError:
                            pass

                        if time.monotonic() - last_ping >= 8.0:
                            await ws.send(json.dumps({"type": "PING"}))
                            last_ping = time.monotonic()

            except asyncio.CancelledError:
                break
            except Exception as exc:
                if self._stop_event.is_set():
                    break
                self._set_status("RECONNECTING", str(exc))
                await asyncio.sleep(2.0)

        self._set_status("DISCONNECTED", None)
