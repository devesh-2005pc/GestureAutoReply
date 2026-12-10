"""MediaPipe FaceLandmarker gesture recognition & stabilization for laptop webcam."""

from __future__ import annotations

import math
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

import mediapipe as mp
import numpy as np
from mediapipe.tasks import python as mp_python
from mediapipe.tasks.python import vision as mp_vision


@dataclass
class GestureConfig:
    pitch_threshold_deg: float = 14.0
    yaw_threshold_deg: float = 18.0
    smile_threshold: float = 0.55
    confirm_hold_ms: int = 900
    cooldown_ms: int = 750


@dataclass
class DetectionStatus:
    face_detected: bool = False
    is_calibrated: bool = False
    active_gesture: Optional[str] = None
    confirm_hold_progress: float = 0.0
    low_light_warning: bool = False
    pitch_delta_deg: float = 0.0
    yaw_delta_deg: float = 0.0
    smile_score: float = 0.0


def extract_euler_angles(matrix4x4: Sequence[float]) -> Optional[Tuple[float, float, float]]:
    """
    Extracts (pitch_deg, yaw_deg, roll_deg) from a 4x4 matrix.
    Supports both flat 16-element sequences (row-major or numpy 4x4 from Python MediaPipe).
    """
    arr = np.asarray(matrix4x4, dtype=np.float64)
    if arr.shape == (4, 4):
        rot = arr[:3, :3]
    elif arr.size >= 16:
        # Python MediaPipe facial_transformation_matrixes returns 4x4 row-major ndarray
        rot = arr.reshape(4, 4)[:3, :3]
    else:
        return None

    r00, r10, r20 = float(rot[0, 0]), float(rot[1, 0]), float(rot[2, 0])
    r12, r21, r22 = float(rot[1, 2]), float(rot[2, 1]), float(rot[2, 2])

    sy = math.hypot(r00, r10)
    if sy >= 1e-6:
        pitch_rad = math.atan2(r21, r22)
        yaw_rad = math.atan2(-r20, sy)
        roll_rad = math.atan2(r10, r00)
    else:
        pitch_rad = math.atan2(-r12, max(r12, 1e-6))
        yaw_rad = math.atan2(-r20, sy)
        roll_rad = 0.0

    return (
        math.degrees(pitch_rad),
        math.degrees(yaw_rad),
        math.degrees(roll_rad),
    )


def extract_smile_score(blendshapes: Dict[str, float]) -> float:
    left = float(blendshapes.get("mouthSmileLeft", 0.0))
    right = float(blendshapes.get("mouthSmileRight", 0.0))
    return max(0.0, min(1.0, (left + right) * 0.5))


class GestureStabilizer:
    """
    Parity implementation of Android's GestureStabilizer:
    - Neutral pose calibration
    - EMA smoothing
    - Hysteresis + latch
    - Cooldown + sustained smile-and-hold confirmation
    - Face-loss reset
    """

    EMA_ALPHA = 0.35
    SMILE_EMA_ALPHA = 0.45
    HYSTERESIS_RATIO = 0.55
    SMILE_EXIT_RATIO = 0.80
    CALIBRATION_FRAMES = 5
    FACE_LOSS_RESET_MS = 450

    def __init__(self, config: Optional[GestureConfig] = None) -> None:
        self.config = config or GestureConfig()
        self._has_smoothed = False
        self._smoothed_pitch = 0.0
        self._smoothed_yaw = 0.0
        self._smoothed_smile = 0.0

        self._neutral_pitch = 0.0
        self._neutral_yaw = 0.0
        self._is_calibrated = False
        self._calibration_buf: List[Tuple[float, float]] = []

        self._last_command_ms = 0
        self._latched_head: Optional[str] = None
        self._smile_hold_start_ms: Optional[int] = None
        self._smile_latched = False
        self._last_face_ms = 0

    def request_recalibration(self) -> None:
        self._is_calibrated = False
        self._calibration_buf.clear()
        self._latched_head = None
        self._smile_hold_start_ms = None
        self._smile_latched = False

    def reset(self) -> None:
        self._has_smoothed = False
        self._smoothed_pitch = 0.0
        self._smoothed_yaw = 0.0
        self._smoothed_smile = 0.0
        self.request_recalibration()
        self._last_command_ms = 0
        self._last_face_ms = 0

    def on_face_lost(self, timestamp_ms: int, low_light: bool = False) -> Tuple[DetectionStatus, None]:
        elapsed = timestamp_ms - self._last_face_ms if self._last_face_ms > 0 else 10**9
        if elapsed >= self.FACE_LOSS_RESET_MS:
            self._smile_hold_start_ms = None
            self._smile_latched = False
            self._latched_head = None
        return (
            DetectionStatus(
                face_detected=False,
                is_calibrated=self._is_calibrated,
                low_light_warning=low_light,
            ),
            None,
        )

    def on_frame(
        self,
        timestamp_ms: int,
        raw_pitch_deg: float,
        raw_yaw_deg: float,
        raw_smile_score: float,
        low_light: bool = False,
    ) -> Tuple[DetectionStatus, Optional[str]]:
        self._last_face_ms = timestamp_ms

        if not self._has_smoothed:
            self._smoothed_pitch = raw_pitch_deg
            self._smoothed_yaw = raw_yaw_deg
            self._smoothed_smile = raw_smile_score
            self._has_smoothed = True
        else:
            self._smoothed_pitch = self.EMA_ALPHA * raw_pitch_deg + (1.0 - self.EMA_ALPHA) * self._smoothed_pitch
            self._smoothed_yaw = self.EMA_ALPHA * raw_yaw_deg + (1.0 - self.EMA_ALPHA) * self._smoothed_yaw
            self._smoothed_smile = self.SMILE_EMA_ALPHA * raw_smile_score + (1.0 - self.SMILE_EMA_ALPHA) * self._smoothed_smile

        if not self._is_calibrated:
            self._calibration_buf.append((self._smoothed_pitch, self._smoothed_yaw))
            if len(self._calibration_buf) >= self.CALIBRATION_FRAMES:
                self._neutral_pitch = sum(p for p, _ in self._calibration_buf) / len(self._calibration_buf)
                self._neutral_yaw = sum(y for _, y in self._calibration_buf) / len(self._calibration_buf)
                self._is_calibrated = True
                self._calibration_buf.clear()
            return (
                DetectionStatus(
                    face_detected=True,
                    is_calibrated=self._is_calibrated,
                    low_light_warning=low_light,
                    smile_score=self._smoothed_smile,
                ),
                None,
            )

        delta_pitch = self._smoothed_pitch - self._neutral_pitch
        delta_yaw = self._smoothed_yaw - self._neutral_yaw

        pitch_enter = self.config.pitch_threshold_deg
        pitch_exit = pitch_enter * self.HYSTERESIS_RATIO
        yaw_enter = self.config.yaw_threshold_deg
        yaw_exit = yaw_enter * self.HYSTERESIS_RATIO

        if self._latched_head == "PREVIOUS" and delta_pitch < pitch_exit:
            self._latched_head = None
        elif self._latched_head == "NEXT" and delta_pitch > -pitch_exit:
            self._latched_head = None
        elif self._latched_head == "CANCEL" and delta_yaw > -yaw_exit:
            self._latched_head = None

        cooldown_ok = (timestamp_ms - self._last_command_ms) >= self.config.cooldown_ms
        emitted: Optional[str] = None
        active_visual: Optional[str] = self._latched_head

        if self._latched_head is None and cooldown_ok:
            candidate: Optional[str] = None
            if delta_pitch >= pitch_enter:
                candidate = "PREVIOUS"
            elif delta_pitch <= -pitch_enter:
                candidate = "NEXT"
            elif delta_yaw <= -yaw_enter:
                candidate = "CANCEL"

            if candidate is not None:
                emitted = candidate
                self._latched_head = candidate
                active_visual = candidate
                self._last_command_ms = timestamp_ms
                self._smile_hold_start_ms = None
                self._smile_latched = False

        hold_progress = 0.0
        if emitted is None and self._latched_head is None:
            if self._smoothed_smile >= self.config.smile_threshold:
                if not self._smile_latched and cooldown_ok:
                    if self._smile_hold_start_ms is None:
                        self._smile_hold_start_ms = timestamp_ms
                    elapsed = max(0, timestamp_ms - self._smile_hold_start_ms)
                    target = max(250, self.config.confirm_hold_ms)
                    hold_progress = min(1.0, elapsed / float(target))
                    active_visual = "CONFIRM"
                    if elapsed >= target:
                        emitted = "CONFIRM"
                        self._smile_latched = True
                        self._last_command_ms = timestamp_ms
                elif self._smile_latched:
                    hold_progress = 1.0
                    active_visual = "CONFIRM"
            elif self._smoothed_smile < self.config.smile_threshold * self.SMILE_EXIT_RATIO:
                self._smile_hold_start_ms = None
                self._smile_latched = False
                hold_progress = 0.0

        return (
            DetectionStatus(
                face_detected=True,
                is_calibrated=True,
                active_gesture=active_visual,
                confirm_hold_progress=hold_progress,
                low_light_warning=low_light,
                pitch_delta_deg=delta_pitch,
                yaw_delta_deg=delta_yaw,
                smile_score=self._smoothed_smile,
            ),
            emitted,
        )


def resolve_default_model_path() -> Path:
    here = Path(__file__).resolve().parent
    candidates = [
        here / "face_landmarker.task",
        here.parent / "app" / "src" / "main" / "assets" / "face_landmarker.task",
    ]
    for path in candidates:
        if path.exists():
            return path
    return candidates[0]


class MediaPipeLaptopGestureDetector:
    """Runs MediaPipe FaceLandmarker on webcam RGB frames and emits stabilized commands."""

    def __init__(
        self,
        model_path: Optional[Path] = None,
        config: Optional[GestureConfig] = None,
    ) -> None:
        self.model_path = Path(model_path) if model_path else resolve_default_model_path()
        self.stabilizer = GestureStabilizer(config=config)
        self._landmarker: Optional[mp_vision.FaceLandmarker] = None
        self._last_ts_ms = 0

    def start(self) -> None:
        if not self.model_path.exists():
            raise FileNotFoundError(
                f"face_landmarker.task not found at {self.model_path}. "
                "Place face_landmarker.task inside laptop-controller/ or app/src/main/assets/."
            )
        base_options = mp_python.BaseOptions(model_asset_path=str(self.model_path))
        options = mp_vision.FaceLandmarkerOptions(
            base_options=base_options,
            running_mode=mp_vision.RunningMode.VIDEO,
            num_faces=1,
            min_face_detection_confidence=0.5,
            min_face_presence_confidence=0.5,
            min_tracking_confidence=0.5,
            output_face_blendshapes=True,
            output_facial_transformation_matrixes=True,
        )
        self._landmarker = mp_vision.FaceLandmarker.create_from_options(options)

    def process_frame(
        self,
        rgb_frame: np.ndarray,
        timestamp_ms: int,
        low_light: bool = False,
    ) -> Tuple[DetectionStatus, Optional[str]]:
        if self._landmarker is None:
            raise RuntimeError("Detector not started.")

        if timestamp_ms <= self._last_ts_ms:
            timestamp_ms = self._last_ts_ms + 1
        self._last_ts_ms = timestamp_ms

        mp_image = mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb_frame)
        result = self._landmarker.detect_for_video(mp_image, timestamp_ms)

        if not result.face_landmarks or not result.facial_transformation_matrixes:
            return self.stabilizer.on_face_lost(timestamp_ms, low_light=low_light)

        angles = extract_euler_angles(result.facial_transformation_matrixes[0])
        if angles is None:
            return self.stabilizer.on_face_lost(timestamp_ms, low_light=low_light)

        blendshape_map: Dict[str, float] = {}
        if result.face_blendshapes:
            for category in result.face_blendshapes[0]:
                blendshape_map[category.category_name] = float(category.score)

        smile = extract_smile_score(blendshape_map)
        return self.stabilizer.on_frame(
            timestamp_ms=timestamp_ms,
            raw_pitch_deg=angles[0],
            raw_yaw_deg=angles[1],
            raw_smile_score=smile,
            low_light=low_light,
        )

    def recalibrate(self) -> None:
        self.stabilizer.request_recalibration()

    def close(self) -> None:
        if self._landmarker is not None:
            self._landmarker.close()
            self._landmarker = None
        self.stabilizer.reset()
