# H8 IrDA Service — 0.6 test

Native Android Java, Android 8+. Navy/turquoise interface with Read, Write, Files and Settings. No embedded organization names, private endpoints, network defaults or credentials. All seven network settings begin empty. Password is held only in memory. Use a trusted existing VPN or LAN and a restricted Windows share account. The operator list API is HTTP; it must be protected by the existing private network. SMB requires signing and SMB2/3. No SQL writes or automatic registration.

## Deploy
Extract this ZIP into the root of an empty GitHub repository, including the hidden `.github` directory. Push to `main` or `master` with Git. The Actions workflow runs JUnit and builds a debug APK on JDK 17 / Gradle 8.9 / Android API 35. The APK is published as an artifact and test release. GitHub-generated debug signatures may differ between builds. Keep audit copies before uninstalling an earlier APK.

## Read / Save / Files
Connect USB OTG and optical adapter; Read executes DDCMP non-resetting list 2. Gembird ARK3116 vendor bulk transport is reconstructed from the earlier design; other supported serial devices use usb-serial-for-android. Fixed baud is selectable in Settings (default 2400). The previous negotiated-speed source was not recovered and is not included. Diagnostic and raw capture remain available in Settings.

After reading, the configured API is queried for operator names and matching payment-system registration number. Only actual existing numbered share directories matching named operators are shown, including those without pending audits if the API returns their names. A unique client is required for upload. The current API is an audit-inventory endpoint, so a machine not represented in that inventory may not resolve; a dedicated current-device lookup endpoint is a future integration. No guessed client names. Select an operator and press Save once. An app-private durable audit entry and a verified phone copy are created before attempting upload. Android 10+ public copies are in Downloads/H8 IrDA; Android 8/9 use app-specific external storage. Local filenames include client/operator names when known. Server filename is eight uppercase hash hex characters plus EVA. Original bytes are unchanged. Temporary upload is read back, then renamed without overwrite. Identical existing files are recognized. Failed/pending entries can be opened and resent in Files. Offline unknown-client copies retain their original name; metadata is updated on retry.

## Write
JSON import validates READY rows, integer cash selection 1–100, paired key selection cash+100, nonnegative prices, and duplicate selection rejection. It previews exact values; no currency conversion. The physical C2 configuration write remains disabled until the model-specific protocol, permissions, record layout and read-back behavior are verified. No configuration writes or counter resets are sent by this build.

## Validation
Original DDCMP unit tests are retained. Full Android compilation and real USB/VPN/SMB tests are required. No internal network connection has been attempted by the author. This is an experimental test package, not a production-certified tool.
