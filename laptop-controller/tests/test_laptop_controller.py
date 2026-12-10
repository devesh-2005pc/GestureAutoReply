"""Unit & integration tests for GestureReply AI laptop-controller."""

from __future__ import annotations

import asyncio
import json
import sys
import time
from pathlib import Path

import numpy as np
import websockets

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from gesture_detector import (  # noqa: E402
    GestureConfig,
    GestureStabilizer,
    extract_euler_angles,
    extract_smile_score,
)
from websocket_client import (  # noqa: E402
    GestureWebSocketClient,
    build_auth_payload,
    build_command_payload,
)


def test_extract_euler_angles_identity() -> None:
    angles = extract_euler_angles(np.eye(4))
    assert angles is not None
    pitch, yaw, roll = angles
    assert abs(pitch) < 1e-4
    assert abs(yaw) < 1e-4
    assert abs(roll) < 1e-4


def test_extract_smile_score() -> None:
    assert abs(extract_smile_score({"mouthSmileLeft": 0.8, "mouthSmileRight": 0.4}) - 0.6) < 1e-6


def test_stabilizer_calibration_navigation_and_confirm() -> None:
    cfg = GestureConfig(
        pitch_threshold_deg=12.0,
        yaw_threshold_deg=15.0,
        smile_threshold=0.55,
        confirm_hold_ms=500,
        cooldown_ms=400,
    )
    stab = GestureStabilizer(cfg)

    for i in range(1, 6):
        status, cmd = stab.on_frame(i * 50, 0.0, 0.0, 0.05)
        assert cmd is None
        assert status.is_calibrated == (i == 5)

    # Head up -> PREVIOUS (single latched trigger)
    stab.on_frame(1000, 24.0, 0.0, 0.05)
    _, cmd = stab.on_frame(1050, 24.0, 0.0, 0.05)
    assert cmd == "PREVIOUS"

    _, repeat_cmd = stab.on_frame(1800, 24.0, 0.0, 0.05)
    assert repeat_cmd is None

    # Return to neutral
    for t in range(1900, 2300, 50):
        stab.on_frame(t, 0.0, 0.0, 0.05)

    # Head left -> CANCEL
    stab.on_frame(2600, 0.0, -30.0, 0.05)
    _, cancel_cmd = stab.on_frame(2650, 0.0, -30.0, 0.05)
    assert cancel_cmd == "CANCEL"

    # Return neutral & pass cooldown, then smile-and-hold -> CONFIRM
    for t in range(2700, 3200, 50):
        stab.on_frame(t, 0.0, 0.0, 0.05)

    stab.on_frame(3300, 0.0, 0.0, 0.9)
    stab.on_frame(3400, 0.0, 0.0, 0.9)
    status_mid, mid_cmd = stab.on_frame(3600, 0.0, 0.0, 0.9)
    assert mid_cmd is None
    assert status_mid.confirm_hold_progress > 0.0

    status_done, confirm_cmd = stab.on_frame(3950, 0.0, 0.0, 0.9)
    assert confirm_cmd == "CONFIRM"
    assert status_done.confirm_hold_progress == 1.0


def test_payload_builders() -> None:
    auth = json.loads(build_auth_payload("GR-1234", device_name="test-pc"))
    assert auth == {"type": "AUTH", "token": "GR-1234", "device": "test-pc"}

    cmd = json.loads(build_command_payload("next"))
    assert cmd["type"] == "COMMAND"
    assert cmd["command"] == "NEXT"
    assert isinstance(cmd["ts"], int)


def test_websocket_client_auth_and_command_roundtrip() -> None:
    received_commands = []

    async def run_server_test() -> None:
        async def handler(ws):
            raw_auth = await ws.recv()
            auth = json.loads(raw_auth)
            if auth.get("token") != "SECRET-99":
                await ws.send(json.dumps({"type": "AUTH_ERROR", "message": "Bad token"}))
                await ws.close()
                return
            await ws.send(json.dumps({"type": "AUTH_OK"}))
            while True:
                try:
                    msg = json.loads(await ws.recv())
                    if msg.get("type") == "COMMAND":
                        received_commands.append(msg["command"])
                        await ws.send(json.dumps({"type": "ACK", "command": msg["command"]}))
                    elif msg.get("type") == "PING":
                        await ws.send(json.dumps({"type": "PONG"}))
                except websockets.ConnectionClosed:
                    break

        async with websockets.serve(handler, "127.0.0.1", 0) as server:
            port = server.sockets[0].getsockname()[1]

            client = GestureWebSocketClient()
            client.start("127.0.0.1", port, "SECRET-99")

            deadline = time.monotonic() + 3.0
            while client.status != "CONNECTED" and time.monotonic() < deadline:
                await asyncio.sleep(0.05)
            assert client.status == "CONNECTED"

            assert client.send_command("NEXT")
            assert client.send_command("CONFIRM")

            deadline = time.monotonic() + 2.0
            while len(received_commands) < 2 and time.monotonic() < deadline:
                await asyncio.sleep(0.05)

            client.stop()
            assert received_commands == ["NEXT", "CONFIRM"]

    asyncio.run(run_server_test())
