# Study Saathi × Family Hub — Phase 7 verification

**निर्णय** — Production activation रोकें। दोनों extended gates बंद हैं। 9 में से कोई भी भाग सभी acceptance checks पार नहीं कर पाया। Verified completion 0/9 (0%) है। यह अनुपात पूरे हुए engineering कार्य की मात्रा नहीं मापता।

## Phase 5 और 6

| भाग | उपलब्ध implementation | खुला verification |
|---|---|---|
| 5.1, 5.2 | Curriculum, subjects, books और explicit deletion journal | Restore और multi-device reconciliation |
| 5.3, 5.4 | Hierarchical receipts और dependency scheduling | SQLite migration और crash recovery |
| 5.5 | Chapters, OCR, pages और approved summary capture | समान bilingual pages, tables और figures का device comparison |
| 5.6, 5.7 | Smart Exam provenance, content deletion और Quiz identity | पुराने records और दूसरे device पर identity |
| 5.8, 5.9 | Outbox bridge, consent, bounded WorkManager capture | Offline, reconnect, process kill और cursor recovery |
| 6.1, 6.2 | Server pagination और structured native rendering | वास्तविक multi-page navigation और visual parity |
| 6.3A–E | A directory, B pilot, C reader, D listeners, E gated dashboard और approval | Live student switching और approved Summary display |
| 6.3F–J | F publication worker, G revision recovery, H approval withdrawal, I provenance, J local consent | Grant revocation और reapproval races |
| 6.3K–M | K Smart Exam preflight और validation, M bounded chunk reads | L का स्वतंत्र acceptance record नहीं मिला। Exact source का service test बाकी है। |
| 6.4 | Recipient read-only है | Reverse commands की अनुमत सूची v1 contract में नहीं मिली। |

## Phase 7

| भाग | बदलाव और सीमा |
|---|---|
| 7.1 | Smart Exam selection अब अलग local consent और server quiz grant माँगता है। Activation बंद है। |
| 7.2 | Viewer बंद होने पर पुराने Summary और chapter callbacks invalidate होते हैं। Live cross-app delivery बाकी है। Parent approval सिद्ध होने तक Summary rendering बंद है। |
| 7.3 | अलग history deferrals और checkpoint retry जोड़े। Process restart पर durability जाँचें। |
| 7.4 | अमान्य identity components reject होते हैं। एक account के दो devices पर duplicate और conflict tests बाकी हैं। |
| 7.5 | Extended transaction पुरानी version के chunks हटाता है। Tombstone restore conflict है। Reapproval के लिए explicit reconciliation चाहिए। |
| 7.6 | दोनों apps में embedded private paths की जाँच और candidate rules में 26 manifest तथा 17 chunk query caps जोड़े। Production App Check, authentication और consent जाँचें। |
| 7.7 | Pilot payload compatibility tests जोड़े। मौजूदा installations पर upgrade और existing connections की पुष्टि बाकी है। |
| 7.8 | CI में SQLite selector test और Family Hub instrumentation build तथा debug artifact retention जोड़े। |
| 7.9 | इस report में सत्यापित परिणाम और release blockers दर्ज हैं। |

## जाँच

- 53 चुने हुए JVM tests पास हुए। SQLite selector ने 16 consent combinations और दूसरे student की isolation जाँची। Family Hub के 5 local Python tests पास हुए।
- Firestore Emulator पर pairing, permissions, revocation, query bounds, atomic replacement और tombstones suite पास हुई। Family Hub Realtime Database Emulator के 100 tests पास हुए। ये दोनों Android apps के बीच live sync का प्रमाण नहीं हैं।
- AAPT2 से दोनों apps के main resources compile हुए। GitHub Actions API ने 7.8 commits पर runs नहीं लौटाए। किसी physical device या Android Emulator पर UI या sync नहीं जाँचा गया।
- Baseline Study Saathi c65b3d4 और Family Hub 7c4d45d2 के विरुद्ध diff में Firebase projects, legacy account setup, database schemas और UI resources नहीं बदले। दोनों apps की shared export policy अब कुछ अतिरिक्त private paths अस्वीकार करती है। सामान्य profile और progress fixtures पास हुए।
- कोई production deploy, plan change या user data operation नहीं किया गया। Release से पहले Android 15/16 पर compact headers, theme, dropdown centering, font scaling, account switch, revoke, reconnect, interrupted delete और exact student binding जाँचें।

## GitHub changes through 7.8

### Study_Saathi

- [db62626](https://github.com/tridevmaurya3/Study_Saathi/commit/db6262676fbee924ff302486ed02711cfab59f78) Phase 7.1 audit coverage and connect consent-bound Smart Exam selection
- [496d762](https://github.com/tridevmaurya3/Study_Saathi/commit/496d762b0d2495b9706aad8b5ccb15ba12c15514) Phase 7.3 isolate deferred histories and retry failed cursor checkpoints
- [7bbd3bf](https://github.com/tridevmaurya3/Study_Saathi/commit/7bbd3bf7722feee1942a1dbef811b6c644d0d88f) Phase 7.4 reject invalid matching account and student path components
- [5d7d8b6](https://github.com/tridevmaurya3/Study_Saathi/commit/5d7d8b6910f39a27fc02cfb07e6700cf548b1c54) Phase 7.5 retire exact prior chunks atomically and fence tombstone resurrection
- [1208af3](https://github.com/tridevmaurya3/Study_Saathi/commit/1208af3bb792e223d985beb9ed2afffd85751b9f) Phase 7.6 enforce bounded Firestore queries and reject embedded private paths
- [00a77a7](https://github.com/tridevmaurya3/Study_Saathi/commit/00a77a78dcb434f177bdcfdce8b6305b727e2d35) Phase 7.7 pin profile and progress pilot compatibility against extended fields
- [98d9596](https://github.com/tridevmaurya3/Study_Saathi/commit/98d9596637fbe447c5572aeae4744d9c7c51e203) Phase 7.8 exercise the Android outbox predicate across all consent combinations in CI

### Family_Hub

- [6f075185](https://github.com/tridevmaurya3/Family_Hub/commit/6f075185360256af127c4339460344e6b33f1604) Phase 7.2 invalidate pending summary and chapter loads on viewer shutdown
- [71472e9c](https://github.com/tridevmaurya3/Family_Hub/commit/71472e9c4b23dfaf0a61f2ea1bb874196b0b7771) Phase 7.6 reject embedded and encoded private paths on receipt
- [9590376a](https://github.com/tridevmaurya3/Family_Hub/commit/9590376af5fa2d78684c39e671814a49338f3a5a) Phase 7.7 pin profile and progress pilot compatibility against extended fields
- [97a357a7](https://github.com/tridevmaurya3/Family_Hub/commit/97a357a7e06e21e55dc405b181b78ae99cea40ae) Phase 7.8 compile instrumentation tests and retain the CI debug APK

## Android build और उपलब्ध artifacts

दोनों repos में JDK 21 और Android SDK 36 के साथ `testDebugUnitTest assembleDebug assembleDebugAndroidTest` सफल रहे। 53 standalone tests नीचे के Gradle totals में शामिल हैं।

| App | Gradle tests | Debug APK SHA-256 |
|---|---:|---|
| Study Saathi | 273/273 | `203a74d0ef44cc962afd1ff3ff4a515561d9c814adc8d0675541ba13cca3cc35` |
| Family Hub | 312/312 | `b80ebdb031c77385cd67228865f36c6ee19f51d5b88c624a214a6b87d73d797b` |

दोनों workspace checkouts में `app/build/outputs/apk/debug/app-debug.apk` और `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` बने। चारों पर apksigner v2 verification पास हुआ। Family Hub build ने workflow के temporary dummy Firebase और Maps values इस्तेमाल किए। यह live service test के लिए उपयुक्त नहीं है। Debug APKs Git में शामिल नहीं हैं। Study Saathi की कुछ native libraries बिना symbol stripping के package हुईं। Family Hub में Gradle deprecation warnings हैं।

Production rollout के लिए अलग approval और deployed configuration verification शेष हैं। किसी पुराने install का data हटाकर test न करें। Dedicated test accounts और isolated projects इस्तेमाल करें।

## अतिरिक्त verification

- [7.2 Firestore Emulator](https://github.com/tridevmaurya3/Study_Saathi/commit/240ad74) में दस record types के synthetic fixtures पास हुए। इसमें exact student pointer, scope pagination, UTF-8 checksum, server-confirmed progress listener और revocation के बाद manifest तथा chunk access denial शामिल हैं। Summary का fixture Android parent approval जाँच नहीं चलाता।
- [7.3 WorkManager recovery](https://github.com/tridevmaurya3/Study_Saathi/commit/d26e3d3) के बाद Study Saathi के 273 Gradle tests पास हुए। अधूरी history का local journal उसी work ID और consent generation के लिए मान्य है। शून्य cursor और missing journal के regression tests पास हुए। बदले हुए debug और instrumentation APK की signatures सत्यापित हैं।
- वास्तविक Android process termination, दो devices पर sync और revoked consent के साथ restart की जाँच अभी बाकी है। Family Hub के 312 tests का परिणाम पिछले अपरिवर्तित app build से है। Extended gates बंद हैं।
