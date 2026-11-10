---
name: adb-wireless-deployer
description: >-
  Accelerates Android wireless debugging operations, device pairing, TLS port discovery,
  APK streaming installation, and real-time logcat inspection for Samsung tablet (SM_T976B).
---

# Android Wireless ADB Deployment Skill

Use this skill when deploying APKs, pairing wireless debugging, or debugging crashes on the tablet.

## Target Hardware Context
- **Device**: Samsung Galaxy Tab S7+ 5G (`SM_T976B`)
- **ADB Path**: `/Users/shahar/Library/Android/sdk/platform-tools/adb`

## Core Workflows

### 1. Check Connected Devices
```bash
/Users/shahar/Library/Android/sdk/platform-tools/adb devices -l
```

### 2. Pair Device (When Prompted for Pair Code)
Android 11+ uses separate ephemeral ports for Pairing vs Connection:
```bash
/Users/shahar/Library/Android/sdk/platform-tools/adb pair <device_ip>:<pair_port> <pair_code>
```

### 3. Stream Install APK to Tablet
Install built debug APK directly to the connected device:
```bash
TARGET_DEVICE=$(/Users/shahar/Library/Android/sdk/platform-tools/adb devices | grep -E 'gts7|SM_T976B|_adb-tls-connect' | awk '{print $1}' | head -n 1)
/Users/shahar/Library/Android/sdk/platform-tools/adb -s "${TARGET_DEVICE}" install -r pocket-assistant/app/build/outputs/apk/debug/app-debug.apk
```

### 4. Launch & Verify App Process
```bash
/Users/shahar/Library/Android/sdk/platform-tools/adb -s "${TARGET_DEVICE}" shell am start -n com.example.pocketassistant/.MainActivity
/Users/shahar/Library/Android/sdk/platform-tools/adb -s "${TARGET_DEVICE}" shell pidof com.example.pocketassistant
```

### 5. Inspect Crash Logs & Real-Time Output
```bash
/Users/shahar/Library/Android/sdk/platform-tools/adb -s "${TARGET_DEVICE}" logcat -d -s AndroidRuntime,PocketAssistant,ClaudeRelay
```

