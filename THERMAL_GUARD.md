# NEXOS Thermal Safety Guard

## Purpose
Thermal Guard is a device-safety feature for users who continue demanding gaming after warnings. It observes Android thermal status and, on supported Android versions, thermal headroom.

## Protection levels
- Normal: monitor.
- Warning: notify and keep NEXOS workload light.
- Severe: require sustained severe status for 10 seconds before emergency action.
- Critical/Emergency/Shutdown: trigger protection immediately.

## Emergency sequence
1. Stop NEXOS AURA FLOAT/other non-essential NEXOS overlay work.
2. Attempt to leave the foreground game through the explicitly enabled NEXOS Accessibility service.
3. If Accessibility is unavailable, attempt a Shizuku force-stop only when the real Shizuku API is connected and permission is granted.
4. Otherwise request Android Home as a safe fallback.

NEXOS does not claim to control CPU/GPU frequencies. Android's thermal framework remains the final hardware authority.

## Why headroom is used
Android's PowerManager thermal-headroom API estimates distance to severe throttling and can provide a short forecast. It should not be polled excessively; NEXOS samples every two seconds.

## Accessibility scope
The service does not retrieve window content. It only uses the global HOME action for emergency exit when the user has explicitly enabled the service.

## Shizuku scope
Shizuku is optional. NEXOS checks that the Shizuku package, binder and NEXOS permission are actually available before attempting any privileged operation.

## Limitations
A normal Android app cannot universally force CPU/GPU clocks. Some OEMs expose additional controls, while others do not. NEXOS therefore hides unsupported actions instead of presenting non-functional controls.
