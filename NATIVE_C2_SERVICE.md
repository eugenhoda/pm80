# Native C2 service development (not an IrDA release)
Native HENRI feature reports decoded from the original 2026-10-17 capture.
460 CC requests and 460 CA responses matched the checksum and length rules independently.
Captured plain changer address 0C; block 02/part 0 has 46 bytes. Limits 19–24, float 25–30, security 13–18. Block 01 cassette and block 03 raw operating fields are read only.
The writer performs a fresh baseline read, modifies only the 12 decoded limit/float fields, writes EC 02 and verifies the complete block. Hardware session setup/commit and cross-reconnect persistence still need testing. No arbitrary-block write or optical fallback is exposed.
The native wired transport requires original HENRI USB VID/PID 155D:0005 and Android permission. This is NOT the ARK optical adapter, and the service protocol has not been established over optical.
No modifications to existing price/audit/UI or flash routines. No release APK. The selling-mode flag bits, acceptance mask channel assignment, cassette writes and firmware flashing remain to be decoded and tested. Do not deploy this branch to production without a hardware test.
