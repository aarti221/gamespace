# NEXOS AURA FLOAT — honest capability matrix

| Feature | Status | Notes |
|---|---|---|
| Game library | Working | Uses Android package discovery and existing NEXOS library persistence. |
| Game launch | Working | Uses normal Android launch intents. |
| Gaming sessions | Working | Existing NEXOS session persistence remains. |
| Floating overlay | Working | Requires user-granted overlay permission. |
| Multiple floating windows | Working in implementation | Windows are independent and movable. |
| Calculator | Working | Local parser; no arbitrary code execution. |
| Quick Notes | Working | Local autosave. |
| Timer | Working | Pause/start/reset; uses elapsed time rather than UI frame count. |
| Device information | Working | Android APIs only. |
| Battery temperature | Working when exposed | Android may omit or restrict some telemetry. |
| Refresh-rate display | Working when exposed | Reports current display information; does not claim to force game FPS. |
| System CPU estimate | Limited | Reads a Linux system CPU sample when available; not game-process CPU usage. |
| Exact game FPS | Not implemented | No universal public third-party API. |
| GPU utilization | Not implemented | No universal public third-party API. |
| CPU/GPU overclock | Not implemented | Requires device/OEM/privileged controls and is not safe to fake. |
| Kill other apps for RAM boost | Not implemented | Android 14+ restricts third-party `killBackgroundProcesses()` to the app's own processes. |
| Universal OEM Game Mode switching | Not implemented | Android's GameManager controls are not a general third-party control surface for arbitrary apps. |
| Screen recording | Not in current AURA UI | Needs a complete MediaProjection lifecycle and explicit user consent; omitted rather than shown as a fake control. |
| Screenshot | Not in current AURA UI | Omitted until a complete supported capture flow is integrated. |
| Media player | Not in current AURA UI | Cross-app active-session control requires the supported media-session access path; omitted rather than pretending universal access. |
| Shizuku | Existing disclosure only | No privileged operation is claimed. |
