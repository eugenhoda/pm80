# Native C2 service development (not an IrDA release)
Native HENRI feature reports decoded from the original 2026-10-17 capture.
460 CC requests and 460 CA responses matched the checksum and length rules independently.
Captured plain changer address 0C; block 02/part 0 has 46 bytes. Limits 19–24, float 25–30, security 13–18. Block 01 cassette and block 03 raw operating fields are read only.
The writer performs a fresh baseline read, modifies only the 12 decoded limit/float fields, writes EC 02 and verifies the complete block. Hardware session setup/commit and cross-reconnect persistence still need testing. No arbitrary-block write or optical fallback is exposed.
The native wired transport requires original HENRI USB VID/PID 155D:0005 and Android permission. This is NOT the ARK optical adapter, and the service protocol has not been established over optical.
No modifications to existing price/audit/UI or flash routines. No release APK. The selling-mode flag bits, acceptance mask channel assignment, cassette writes and firmware flashing remain to be decoded and tested. Do not deploy this branch to production without a hardware test.

## v0.40 mapping evidence
Manufacturer DEV-CX2-MM.dll at 10010bd4–10010cb1 and 100117c4–10011873: operating block 03 byte 1 bits 0x20 committed, 0x10 erase credit, 0x08 price holding, 0x02 show selected price, 0x01 second price list. Coin mask read 1001356d–100135c4, write 10021467–1002152d: offsets 8 (high) and 9 (low), set = inhibit. Block 10: header + sixteen five-byte types, based on capture 1592/1598 and 10013412–10013683. ALL 100 tuple 85 8C 08 01 02. Cassette block 01 contains six tuples; live preset table block 0B contains eight 30-byte combinations (captured 1428–1458). Only full ALL presets offered, user must confirm physical match and empty tubes. Multi-block writer verifies each changed block and after reconnect. Does not touch price blocks or audit. Wired HENRI only, hardware persistence not tested. Flash not implemented.
