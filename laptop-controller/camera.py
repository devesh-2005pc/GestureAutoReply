"""Webcam capture wrapper for GestureReply AI laptop controller."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional, Tuple

import cv2
import numpy as np


@dataclass
class FrameSample:
    rgb_frame: np.ndarray
    bgr_frame: np.ndarray
    low_light: bool


class WebcamCapture:
    """Manages OpenCV webcam initialization, mirroring, brightness check, and cleanup."""

    def __init__(self, camera_index: int = 0, low_light_threshold: float = 42.0) -> None:
        self.camera_index = camera_index
        self.low_light_threshold = low_light_threshold
        self._cap: Optional[cv2.VideoCapture] = None

    @property
    def is_open(self) -> bool:
        return self._cap is not None and self._cap.isOpened()

    def start(self) -> Tuple[bool, Optional[str]]:
        if self.is_open:
            return True, None
        cap = cv2.VideoCapture(self.camera_index)
        if not cap.isOpened():
            cap.release()
            return False, f"Could not open webcam at index {self.camera_index}."
        cap.set(cv2.CAP_PROP_FRAME_WIDTH, 640)
        cap.set(cv2.CAP_PROP_FRAME_HEIGHT, 480)
        self._cap = cap
        return True, None

    def read_frame(self) -> Optional[FrameSample]:
        if not self.is_open or self._cap is None:
            return None
        ok, frame = self._cap.read()
        if not ok or frame is None:
            return None

        # Mirror horizontally to match front-facing natural perspective
        mirrored_bgr = cv2.flip(frame, 1)
        rgb = cv2.cvtColor(mirrored_bgr, cv2.COLOR_BGR2RGB)
        gray = cv2.cvtColor(mirrored_bgr, cv2.COLOR_BGR2GRAY)
        low_light = float(np.mean(gray)) < self.low_light_threshold

        return FrameSample(rgb_frame=rgb, bgr_frame=mirrored_bgr, low_light=low_light)

    def stop(self) -> None:
        if self._cap is not None:
            self._cap.release()
            self._cap = None
