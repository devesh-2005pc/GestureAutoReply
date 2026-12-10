# GestureReply AI — Laptop Webcam Controller

Lightweight Python alternative input controller for **GestureReply AI**.
It captures your laptop webcam locally via OpenCV + MediaPipe Face Landmarker and transmits only normalized gesture commands (`NEXT`, `PREVIOUS`, `CONFIRM`, `CANCEL`) to the Android app over your local Wi-Fi network.

**Privacy:** No video frames or biometric data are ever sent over the network.

---

## Setup

```bash
cd laptop-controller
pip install -r requirements.txt
```

Make sure `face_landmarker.task` is present in either `laptop-controller/face_landmarker.task` or `../app/src/main/assets/face_landmarker.task` (already included in the repository).

---

## Usage

1. On your Android phone, open **GestureReply AI → Laptop** tab and tap **Start Listening**.
2. Note the **Wi-Fi IP**, **Port**, and **Pairing Token** displayed on the phone.
3. Run the laptop controller:

```bash
python main.py --ip 192.168.1.X --port 8765 --token <PAIRING_TOKEN>
```

4. Click **Start**, keep a neutral head pose for ~1 second to calibrate, then use the same gestures:
   - **Head Up** → `PREVIOUS`
   - **Head Down** → `NEXT`
   - **Smile and Hold** → `CONFIRM`
   - **Head Left** → `CANCEL`

Press `q` in the OpenCV preview window (or click **Stop**) to exit cleanly, or `c` to recalibrate.
