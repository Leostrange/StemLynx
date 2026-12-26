# Development verification — StemLynx 0.5.0-beta01-rc2 (build 33)

- Visual audit of 32 user-provided screenshots. Common UI components now use per-Activity appearance settings, separate palette/font/text-scale/layout-scale/density/accent/corners/popup-opacity/animation preferences, pinned header and compact cards.
- 196 JVM tests (187 previous + 9 new). New checks cover system vs explicit theme, invalid values, minimum 48 dp touch height, independent layout/text scaling, exact 4–12% popup transparency, independent corner overrides, text/primary/selected palette contrast across six explicit palettes and five accents, and explicit above-anchor popup offset. The updated selected-state contrast assertion passes in the separate 9-test suite.
- No changes to separation math, model weights, job persistence, or DSP. Model library action callbacks retain their existing restrictions; mixer controls and exports are reorganized, not replaced.
- Android SDK 35 direct compile; APK signing uses the original certificate. Physical Android rendering, OEM fonts, popup behavior on device, configuration change and service/UI interactions still need testing. Numeric unit tests are not screenshot/instrumentation tests. The external white overlay on the supplied screenshots cannot reliably be attributed to StemLynx.

# Development verification — StemLynx 0.5.0-beta01-rc1 (build 32)

- 187 JVM tests passed (12 new). Exact canonical PCM16 WAV header/length, zero placeholder, corrupt history/reference, decoder frame cap, periodic budget, nonfinite PCM, timeout boundary, recovery-state predicates, completed batch checkpoints, protected recovery models and low-memory guards.
- Desktop ORT 1.20: SHA-256 verified real UVR Main, synthetic 88,200 frames, BALANCED+ADAPTIVE with 2 CPU threads: max reconstruction error 1 PCM16 LSB, voice projection 0.99863, background relative RMS error 0.45812 (same metrics as the earlier reference). Synthetic custom ONNX identity probe and pipeline: 8192 frames, max reconstruction error 1 LSB; incorrect channels and nonfinite graph rejected.
- APK verified v2/v3 with original SHA-256 signing certificate 82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa; 16 KiB alignment verified. APK SHA-256: 65ab7c1f356415841878b6c7e4f6cfce4ef55661ba356667f218ad0789569130.
- Real Android MediaCodec, SharedPreferences failure/recovery, SAF, UI, notification lifecycle, native memory/CPU/thermal behavior and subjective quality still require handset testing. Canonical WAV header validation is not a full audio-data checksum. Candidate only, no public release replacement.

# Development verification — StemLynx 0.5.0-alpha01 (build 31)

- 175 JVM tests passed (12 new). Fake HTTP connections exercise the production transfer loop: existing prefix, full-body fallback, shortened and interrupted bodies, cancellation, incorrect Content-Range/length, oversize response rollback, corrupted checksum, mirror-missing fallback, verified file reuse. Storage tests cover old staging names, recent files, active imports, symlinks, installed models, update files and exact hash-name matching.
- No changes to separation math, model weights, user-config or saved results. APK v2/v3 original signing certificate and 16 KiB alignment verified. Build 31 remains unreleased. Android device download/cleanup UI not tested.

- Real HTTPS smoke via scripts/ResumableDownloadSmoke.java: pinned HTDemucs Lite part7, existing 131,072-byte prefix; first body offset 131,072; final size 552,133 and expected SHA-256 verified. Desktop test environment used its provided proxy CA in a temporary external truststore; production TLS verification unchanged.

# Development verification — StemLynx 0.5.0-alpha01 (build 30)

- 163 JVM tests passed (6 new): fixed F/T with dynamic batch, wrong rank/dynamic or mismatched spectral dimensions, huge/impossible shapes, explicit compatible FFT and stem, compensation bounds, serialized config, memory preflight.
- Desktop ORT 1.20: scripts/CustomModelProbeSmoke.java constructs three tiny ONNX graphs directly. Identity [dynamic batch,4,1025,32] passed finite-output pinned-tensor probe and complete Separator pipeline (8192 synthetic PCM frames, max mixture reconstruction error 1 PCM16 LSB); wrong channels and Div NaN rejected; pre-cancelled probe rejected.
- This is not a real trained third-party model or Android device benchmark. Shape/finite probe cannot establish semantic STFT layout, sample rate, model stem, quality, peak native memory or safety of arbitrary ONNX. Known catalog imports preserved; custom files have 256 MiB cap, 2 GiB available-RAM preflight and full SHA-256 check when processing.
- APK v2/v3 original signing certificate and 16 KiB alignment verified. Build 30 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 29)

- 157 JVM tests passed (7 new): auto cold start, timing threshold and slow backend rejection, memory/thermal/power/duration gates, pending native attempt, manual override/provider gating, profile separation and V3/V2 journal compatibility, automatic-only thermal thread limits.
- Desktop ORT 1.20 exposed [CPU] only. Android ARM64 library contains XNNPACK provider strings; actual backend availability, graph partition and speed on a handset were not measured. No claim of hardware NPU/GPU acceleration.
- UVR Main, same SHA-256 verified model and synthetic 88,200-frame PCM as Build 28, BALANCED+ADAPTIVE, CPU 2 threads: both WAVs byte-identical to Build 28; mixture reconstruction max 1 PCM16 LSB.
- APK v2/v3 original signing certificate and 16 KiB alignment verified. Build 29 unreleased; no physical Android test.

# Development verification — StemLynx 0.5.0-alpha01 (build 28)

- 150 JVM tests passed (6 new). Continuous gain at internal block boundaries, low-level aligned leakage and short tail, silence/padding, linked peak scaling, invalid stereo pair, synthetic orthogonal background preservation.
- Synthetic controlled test: residual component energy after adaptive correction <25% of original; orthogonal stereo background error energy <1e-12. This measures a supplied idealized secondary estimate, not model accuracy.
- Adaptive mode only. No additional inference, full-track arrays, model changes, or overlap algorithm changes. APK v2/v3 and 16 KiB alignment verified with original certificate. Android device quality and performance unmeasured.

- Real UVR Main (catalog SHA-256 verified), desktop ORT 1.20, 2 CPU threads, BALANCED + ADAPTIVE, 88,200 synthetic frames, via scripts/ResidualCleanupSmoke.java: old/new residual voice projection 0.99864/0.99863, background relative RMS error 0.45812/0.45812, max mixture reconstruction error 1 PCM16 LSB in both. No meaningful improvement in model separation on this short input; tests establish smoother control, not real-song quality.

# Development verification — StemLynx 0.5.0-alpha01 (build 27)

- Real Kuielab B desktop ORT 1.20 comparison: all three model SHA-256 verified, synthetic 22050-frame PCM, HIGH, 2 threads. All four WAVs byte-identical to Build 26 (88,244 bytes each). Reproducible harness: scripts/MdxWorkspaceCompare.java.

- 144 JVM tests passed (7 new): exact direct views, independent input/output, no phase buffer when disabled, max kit capacity, bit-exact compact overlap against legacy shift/accumulate across all qualities, bounded PCM read/padding, cancellation, radix-2 allocation.
- MDX overlap weights/sample operations preserve float order. Reader uses 64 KiB, irrespective of window length. Sequential Kuielab B models share max-shape spectral workspace (exact logical views) and optional phase array. HIGH kit spectral allocation volume 62,914,560 → 25,165,824 bytes (60% fewer bytes allocated across stages; not total RSS or peak memory). No changes to models/compensation/quality.
- APK signed with previous certificate, v2/v3 and 16 KiB alignment verified. No physical Android performance tests. Build 27 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 26)

- 137 JVM tests passed (8 new): arena slot reuse/live isolation, stable assignment, limit/size/alias checks, aligned correction, opposite-phase/energy bound, instrumental mode/nonfinite, resource policy, v2 request and legacy migration.
- Real desktop ORT 1.20 model comparison, nine pinned parts verified by SHA-256, synthetic PCM, one thread: two consecutive windows bit-exact against Build 25, arena capacity unchanged between windows. Direct buffer capacity 129,014,984 to 100,117,640 bytes (22.4% lower); peak live slot capacity 72,592,520 bytes. Not process RSS/PSS and not an Android benchmark.
- Economy profile explicitly overrides CPU thread count only, retaining chosen model and quality. Lite automatic 1 thread below 3.5 GiB, manual selection unchanged in auto. Additional adaptive MDX cleanup bounds local correction; real-world listening/quality not tested.
- Models-v1 mirror requests returned HTTP 404 in this environment; pinned source fallback provided files matching expected checksums. No model/release changes.
- APK signed with previous certificate, v2/v3 and 16 KiB alignment verified. Build 26 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 25)

- 129 JVM tests passed (9 new): single/batch frozen request round trips, validation/truncated/trailing data, sequential checkpoints, resume skips confirmed files, failure not confirmed, low-memory auto CPU policy, interrupted lifecycle.
- Persistent retry plan and checkpoint committed in local preferences. Single retry restarts inference; a completed valid manifest can restore the result pointer. Batch skips confirmed external exports, but a crash during or immediately after a provider write can leave partial/duplicate files; user warned. No automatic background restart, no claim of model window checkpoints.
- Batch grants owned by the request remain until success/cancel/discard; prior grants are not deliberately released. SAF access may be revoked or unavailable after restart. Legacy jobs without journal retain old failure behavior. A system interruption is recorded before stopping worker; active worker blocks overlapping retry.
- Auto CPU threads evaluated again after decode; lowMemory selects one thread only in auto. Process CPU time, heap metrics and free space recorded in local diagnostic log. No physical Android/process-kill/SAF or resource benchmark. Signed with previous certificate, v2/v3 and 16 KiB alignment verified. Build 25 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 24)

- 120 JVM tests passed (7 new): correct tone/log band and calibrated amplitude, antiphase stereo and single-channel power, silence/reset, newest ring-buffer window, inactive/wrong owner/revision, partial writes and seek reset, immutable playback DSP cache invalidation.
- Spectrum uses 4096-frame Hann-window stereo FFT with 32 log bands; amplitude-bin peak, not acoustic or true-peak measurement. PCM tap captures accepted AudioTrack samples only, not hardware-played position; short buffering delay is possible.
- UI controller captures only when resumed, expanded, sufficiently visible, and playing. FFT background worker has at most one task in flight. Normal polling interval 83 ms; constrained 167 ms. Device lifecycle/CPU/RAM/power effects not physically benchmarked.
- Cached DSP configuration reused across transport-only updates. Previous playback, export and model separation tests remain passing. Signed with previous certificate, v2/v3 and 16 KiB alignment verified. Build 24 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 23)

- 113 JVM tests passed (8 new): neutral parametric bypass, bell frequency/Q gain and cut, exact crop with filter history, invalid frequency/Q, v4/v3 migration, library round trip and layout matching plus unchanged transport/gain/mute, duplicate/corrupt handling. Earlier legacy preset tests adapted to the v4 record.
- Two additional independently adjustable bell filters per stereo stem. Frequencies 80–12,500 Hz (12 discrete choices), Q 0.5–8 (6 choices), gain ±12 dB. Original three bands unchanged.
- Named, local effect-only library (24 entries total), filtered by exact stem names/order; separate from per-result settings. No effect on original reference or separate stem export.
- No physical Android testing or device CPU/RAM benchmark. Signed with previous certificate, v2/v3 and 16 KiB alignment verified. Build 23 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 22)

- 105 JVM tests passed (8 new): instantaneous stereo-linked limiting, compressor attack/steady/release, reconfiguration, block continuity, exact cropped export with dynamics history and normalized ceiling, v3/v2 preset compatibility, per-result state/reset, invalid mode.
- Shared DSP, optional compressor/limiter default off. Normalization after master dynamics; sample peak, not true peak. One reusable master preset stored in app preferences.
- Playback seeks/loops warm up stateful effects using at most 250 ms previous PCM; no gapless claim. Full export retains entire filter/dynamics history. Android UI/AudioTrack and runtime CPU/RAM not tested.
- SDK 35 package signed with previous certificate and v2/v3 signature; 16 KiB alignment verified. Build 22 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 21)

- 97 JVM tests passed (7 new): exact neutral/effected crop, pre-clamp normalization, selected-range peak, boost cap/silence, invalid range, analysis cancellation, meter decay/latch.
- All mix formats share frame-exact PCM range and optional two-pass sample-peak normalization. Original fade timeline and EQ history maintained; no changes to separate stems or original A/B.
- Meter reports prepared PCM block peaks before saturation (not physical output/true peak). Normalization targets −1 dBFS with max +12 dB gain, not loudness normalization.
- No physical Android testing; no device-specific timing, RAM or UI measurements. Build 21 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 20)

- 90 JVM tests passed (10 new): neutral PCM exact match, stereo balance, fade edges, mid EQ boost/cut, filter state across blocks, processed WAV parity, new/legacy preset, loop state and clipping without wrap.
- Shared bounded-block DSP used for mix preview and WAV/FLAC/MP3 export. Left/right balance attenuates the opposite stereo channel; three RBJ biquads per channel, flat bypass, ±12 dB; linear full-track fades. Original A/B and separate-stem export bypass effects.
- Optional repeat range >=0.25 s; transport restarts at range start. No claim of gapless playback. Filter history resets on seek / loop restart; first transient may differ from full offline render. Loop not included in exported mix.
- Saved preset version 2 extends legacy version 1. Effects are frozen at export initiation. No physical Android testing or CPU benchmark, no measured transition duration.
- SDK 35 package signed with previous certificate; v2/v3 and 16 KiB alignment verified. Build 20 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 19)

- 80 JVM tests passed (9 new): per-result mixer preset round-trip, bad metadata/gain rejection, per-result isolation and source-switch revision/position, exact synthetic original PCM16 conversion, cancellation/length validation, history search and sort.
- Optional reference WAV aligned to decoded 44.1 kHz stereo float PCM, quantized to PCM16 with existing WAV writer. Low space or non-cancellation reference write errors do not invalidate separation. A/B uses one AudioTrack and flushes on revision change; actual switch gap/position on a phone not measured.
- Mixer settings and last saved position stored beside each result; settings saved on debounce, activity stop, source change and playback pause/destroy. No automatic replay. Export always uses mix settings, not the A/B monitor selection.
- History search and stable ordering, denser sampled waveforms and tap seek. Existing results without retained decoded original cannot compare until reprocessed.
- No physical Android UI/playback/storage integration or performance test. SDK 35 package signed with previous certificate; v2/v3 and 16 KiB alignment verified. Build 19 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 18)

- 71 JVM tests passed (8 new): metadata round-trip, date ordering, ignoring uncommitted folders, incomplete WAV detection, refusal to commit incomplete results, malformed metadata handling, batch directory rename, deletion isolation/size accounting and ID/frame validation.
- Result metadata stored beside source WAVs via atomic same-directory rename; old current result migrated from existing preferences if files are intact. Completed single results are no longer deleted when a new one finishes.
- History page lists local results, duration/date/size and local storage use; select current for existing mixer/export flow; confirmed deletion only of local result. Prior mixer stopped when changing the selected result; no per-result persisted mixer settings.
- Optional per-batch history retains WAVs by renaming the completed temporary directory after SAF export; disabled by default to avoid duplicate storage. No automatic history eviction.
- JVM storage checks on synthetic fixtures only. No physical Android UI, upgrade/migration, playback switch, SAF or full batch-history integration test. Already-deleted old results cannot be restored.
- SDK 35 package signed with previous certificate; v2/v3 and 16 KiB alignment verified. Build 18 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 17)

- 63 JVM tests passed (7 new): sequential item order and completed count, stop on failure, cancellation between items, queue size limit, weighted progress, safe distinct names and Demucs thread mapping.
- Settings now display the CPU-only backend for Demucs/Lite, with XNNPACK availability explanation; thread list 1/2/4/auto, effective value shown. Existing MDX preference retained.
- Batch execution reuses the inference routine sequentially; 2–20 distinct user-selected inputs, all stems encoded to a fresh per-input directory using WAV/FLAC/MP3, one input's temporary PCM/WAV at a time. Previous single result retained. Stop on first failure; completed outputs are not deleted. Incomplete folder cleanup is best-effort.
- Android integration is compiled, not device-tested. SAF persistent grants, multi-picker, folder creation, cancellation while exporting, notification behavior and process death require device verification. No automatic resume. No new Android RAM or inference benchmark.
- SDK 35 package signed with previous certificate; v2/v3 and 16 KiB alignment verified. Build 17 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 16)

- 56 JVM tests passed (7 new): provider eligibility, single retry on linkage failure, no retry after success, disk failure, cancellation, CPU/second failure or OOM.
- Compiled against actual ONNX Runtime Android 1.20.0 Java API; XNNPACK provider symbols present in packaged ARM64 native library. This does not demonstrate node assignment, throughput or target-phone support.
- Experimental XNNPACK for MDX/Kuielab only, default CPU unchanged. CPU fallback handles session/run ORT exceptions or linkage failures by restarting from the beginning with fresh output streams; no concurrent model sessions. Demucs unaffected.
- Diagnostics include requested/completed backend, fallback, inference elapsed time (including retry), audio duration and real-time factor; existing memory sampling retained. No target-device inference or benchmark performed.
- SDK 35 package signed with previous certificate; v2/v3 and 16 KiB alignment verified. Build 16 remains unreleased.

# Development verification — StemLynx 0.5.0-alpha01 (build 15)

- 49 JVM tests passed (5 added): format metadata, unchanged single-stem WAV, FLAC framing/CRC, both MP3 bitrate headers and cancellation.
- Independent FFmpeg/ffprobe verification on 15.000839 s synthetic stereo PCM16, 44.1 kHz, JVM heap capped at 64 MiB. WAV 2,646,192 bytes; FLAC 895,666 bytes, decoded PCM byte-identical; MP3 192 kb/s 361,116 bytes, MP3 320 kb/s 601,861 bytes. Both MP3 outputs decoded, 44.1 kHz stereo; reported duration 15.0465 s due to encoder padding/delay. No gapless metadata.
- Shared foreground export service for single mixed output and selected original stems. Sequential encoding, bounded blocks, progress/cancellation, best-effort removal of incomplete output; already completed files stay intact.
- MP3 software encoder jump3r 1.0.6, LGPL 2.1 notices and corresponding source JAR packaged in APK. Dependency and source pinned by SHA-256 in direct build.
- SoC and available ORT provider diagnostics; CPU inference unchanged. No Android device test of encoders, SAF, background service or hardware acceleration. Desktop results are not Android RAM measurements.
- SDK 35 package signed with previous certificate; v2/v3 and alignment verified.

# Development verification — StemLynx 0.5.0-alpha01 (build 14)

- 44 JVM tests passed (6 new): residual cleanup support/strength/padding/compensation/finite guards, and independent Lite RAM preflight.
- Real MDX models UVR Main and Inst HQ 3 verified by SHA-256. Synthetic speech-like test signal, 88,200 stereo frames, FAST off/strong and UVR Main HIGH gentle; output length exact, pair reconstruction max 1 PCM LSB. FAST peak RSS UVR Main off 1,336,152 KiB, strong 1,433,448 KiB; Inst HQ 3 off 1,337,204 KiB, strong 1,439,520 KiB. HIGH gentle 1,452,844 KiB. Synthetic voice projection changed only slightly (UVR Main 0.99894→0.99819; Inst HQ 3 1.00554→1.00944). These tests do not establish perceptual improvement. Cleanup remains off by default.
- Full HTDemucs one CPU thread BASIC_OPT, verified original model: 4,787,312 KiB peak RSS, no meaningful reduction.
- Nine-part HTDemucs export all SHA-256 hashes matched the pinned upstream. One-window research probe: 786,676 KiB peak RSS, 10.2 s, finite nonzero output. Compared to monolithic export on the same synthetic full-length input: per-stem SNR 26.75, 27.35, 68.06, 38.15 dB; maximum absolute sample error <0.000080. Quiet stems have low reference energy; not a listening-quality measure or bit-identical output.
- Actual Lite engine (reusable crossing buffers, one session at a time), HIGH, 2 threads, 529,200 input frames, 3 windows: four nonzero WAVs exact length, 34.6 s, peak RSS 940,588 KiB (~0.90 GiB). Native cancellation in initial stage returned OrtException.
- Desktop Linux x86_64 ONNX Runtime 1.20.0; data is synthetic, not a minimum Android requirement. New experimental preflight is 2 GiB available for Lite, full model stays 4 GiB. Download/FP16 CPU compatibility, background operation and musical quality must be verified on a physical Android device.
- SDK 35 package, unchanged application ID and previous signing certificate, v2/v3 and 16 KiB alignment verified.

# Development verification — StemLynx 0.5.0-alpha01 (build 13)

- 38 JVM tests passed (7 new): exact PCM16 mix across block boundaries, 4 tracks with mute/solo, saturation and silence, cancellation before and during rendering, invalid WAV header, export ownership and stale cancellation.
- Synthetic stereo fixtures only. Two-minute four-track export completed with JVM heap capped at 32 MiB; output 21,168,044 bytes, expected header/length, sampled PCM values verified. This is a desktop heap test, not Android RSS.
- Render writes canonical WAV header and exactly the same PCM16 summation as the player in bounded blocks; does not alter source files. Foreground export service uses user-selected SAF folder and attempts deletion on cancellation/error.
- No physical Android testing; foreground service, permission grants, SAF provider deletion, background navigation and UI need device testing. Forced process death may leave an incomplete file. No change to model engine or HTDemucs memory requirement.
- Android SDK 35 package signed with existing certificate; v2/v3 and 16 KiB alignment verified.

# Development verification — StemLynx 0.5.0-alpha01 (build 12)

- 31 JVM tests passed, including centered-window geometry, exact single emission of all frames and auto CPU policy.
- All ten MDX weights tested again with real ONNX Runtime 1.20.0 pinned tensors, CPU, FAST, 2 threads, 22,050 synthetic stereo frames. Both WAVs had correct length. Observed peak RSS KiB: UVR Main 1341592, Inst HQ 3 1340228, Inst HQ 5 1133296, Voc FT 1342268, Kim Vocal 2 1337660, Karaoke 2 930800, Kuielab B Vocals 657052, Kuielab B Bass 656704, Kuielab B Drums 365072, Kuielab B Other 655056.
- UVR Main HIGH: 44,100 frames, one window / two phase passes; primary + residual reconstruction within 1 PCM LSB; peak RSS 1,468,432 KiB. FAST peak 1,341,592 KiB compared with build 11's 1,344,432 KiB (essentially unchanged).
- Kuielab B kit FAST: four tracks, 22,050 frames each, reconstruction within 2 PCM LSB. Observed peak 725,288 KiB (0.69 GiB), versus build 11 758,932 KiB (0.72 GiB).
- Kuielab B Drums FAST, five-second 220,500-frame synthetic input: multiple windows, exact WAV length, reconstruction within 1 PCM LSB. Native cancellation in initial inference returned OrtException, no samples committed.
- All results desktop Linux x86_64; model-inference peak measurements are observations, not Android minimums. No perceptual listening evaluation or Android device test. HTDemucs 4 GiB available-memory gate retained.
- Android SDK 35 package signed with existing certificate; v2/v3 and 16 KiB alignment verified.

# Development verification — StemLynx 0.5.0-alpha01 (build 11)

- All ten MDX weights verified by SHA-256 and UVR tail hash; real inference on 22,050 synthetic stereo frames, two output WAVs the expected length; ORT 1.20.0, CPU fast quality, two threads. Peak RSS (desktop Linux x86_64, not Android minimum):
- Inst HQ 5: 1134640 KiB (1.08 GiB)
- Kim Vocal 2: 1342848 KiB (1.28 GiB)
- Kuielab B Vocals: 662448 KiB (0.63 GiB)
- Kuielab B Bass: 663848 KiB (0.63 GiB)
- Kuielab B Drums: 373760 KiB (0.36 GiB)
- Inst HQ 3: 1350960 KiB (1.29 GiB)
- Voc FT: 1347280 KiB (1.28 GiB)
- UVR Main: 1344432 KiB (1.28 GiB)
- Kuielab B Other: 656004 KiB (0.63 GiB)
- Karaoke 2: 932156 KiB (0.89 GiB)
- Full Kuielab B kit: 758,932 KiB; four correct WAVs, reconstruction max 2 PCM LSB.
- HTDemucs: BASIC_OPT 4,782,640 KiB; ALL_OPT 4,782,144 KiB; ALL_OPT with prepacking disabled 5,121,960 KiB. No meaningful peak reduction; retained 4 GiB preflight floor, not a guarantee.
- 28 JVM tests; SDK35 APK signed and aligned. No emulator/device UI or Android inference verification.
- Catalog displays observations as measured desktop peak, not requirements; only HTDemucs has a hard RAM gate.

# Development verification — StemLynx 0.5.0-alpha01 (build 10)

- APK built with SDK 35, v2/v3 signature and 16 KiB alignment passed. Same application ID and signing certificate.
- 25 JVM tests passed.
- Real HTDemucs ONNX model SHA-256 verified (d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a).
- Desktop ONNX Runtime Java 1.20.0, HIGH mode, 352,800 stereo frames (8 seconds) of synthetic tone: two windows, four WAV files each 1,411,244 bytes, 44.1 kHz, finite nonzero PCM.
- Native cancellation triggered during first inference; OrtException returned and no PCM was committed in smoke test. App service cleans incomplete job directories.
- No physical Android testing; no peak RAM reduction measurement or musical separation quality claim. Build 9 release remains untouched.

# Verification — StemLynx 0.5.0-alpha01 (build 9)

- APK built with SDK 35, signature v2/v3 and 16 KiB alignment verified.
- 23 JVM tests passed including numeric version comparison and release-note cleanup.
- Reference developer bio, support text and payment-method identifiers matched in both languages; no keys included.
- No physical Android device/emulator available; UI, clipboard, live download and system installation not exercised on Android. Stable-only checks intentionally ignore current alpha releases.

# Verification — StemLynx 0.5.0-alpha01 (build 8)

- Android SDK 35 build, v2/v3 signature and 16 KiB alignment passed.
- Real HTDemucs FP16 weights SHA-256 verified: d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a.
- Desktop ONNX Runtime Java 1.20.0: 44,100-frame synthetic stereo test signal, all 4 WAV files 176,444 bytes each, each with nonzero PCM output and valid headers.
- 19 JVM unit tests passed (including overlap geometry and crossfade).
- No Android device inference or listening-quality validation; RAM gate is preliminary.
- Model is not bundled and is downloaded from pinned upstream if mirror is absent.

# Verification — StemLynx 0.4.1-alpha, build 7

- Launcher icon replaced with original 200 × 200 PNG; packaged Android icon verified.
- Package io.leostrange.uvr, versionCode 7, versionName unchanged.
- APK signature and alignment verified, same signer as build 6.
- 17 JVM tests passed. No device test for launcher appearance.

## Previous verification from build 6

# Verification — StemLynx 0.4.1-alpha

- Android SDK 35 package, APK v2/v3 signature and 16 KiB alignment passed.
- Package io.leostrange.uvr, versionCode 6, min SDK 26, target SDK 34.
- Android launcher label verified: StemLynx.
- Signing certificate SHA-256 identical to 0.4.0:
  82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa.
- All 17 JVM tests passed.
- Mirror-first model download with upstream fallback on 404/410. Actual mirror
  model weights not published because redistribution rights are unverified.
- No physical Android device test for this build.

## Previous verification from 0.4.0


- Java compile, Android SDK 35 package, APK v2/v3 signature and 16 KiB
  ZIP alignment passed; package io.leostrange.uvr, versionCode 5, min 26, target 34.
- Signing certificate SHA-256 identical to 0.3.0:
  82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa.
- All 17 JVM unit tests passed (12 previous + aligned stereo sum, mute/solo
  and gain, saturating sum, seek bounds, real WAV peak extraction).
- Mixer streams local WAVs using one stereo AudioTrack and shared frame
  position; separate mediaPlayback service and MediaSession. Original
  separation service and models unchanged.
- JVM tests do not exercise Android AudioTrack scheduling, MediaSession,
  UI or background execution. No physical device or emulator in this build.
- Export selection exports original WAV stems, not a rendered mixer.
- Six compiler warnings involve deprecated Android APIs, no compile errors.

## Previous verification from 0.3.0


- Java compile, Android SDK 35 package, APK v2/v3 signature and 16 KiB
  ZIP alignment passed; package io.leostrange.uvr, versionCode 4, min 26, target 34.
- Signing certificate SHA-256 identical to 0.2.1:
  82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa.
- All 12 JVM unit tests passed (8 prior tests plus 4 job lifecycle tests).
- Separation moved to a started foreground service independent of Activity;
  settings moved to SettingsActivity. Persistent job status and completed
  result metadata implemented. DSP and model configurations unchanged.
- JVM tests cover state guards, not Android service runtime. No physical
  Android device/emulator test performed. Background execution, notification
  permission, OEM power management, and UI must be tested on a phone.
- Two compiler warnings concern deprecated status/navigation bar color APIs.

## Previous verification from 0.2.1


- Analyzed supplied 46.44 s screen recording visually, including model picker,
  catalog, separation mode and quality dropdown. No audio analysis required.
- Replaced all four platform Spinner views and all three AlertDialog call paths
  with DropdownField/UiMenus. Checked source for remaining default constructors:
  none.
- Java compile, Android SDK 35 package, v2/v3 signature and 16 KiB alignment passed.
  Package ID io.leostrange.uvr, versionCode 3, min SDK 26, target 34.
- Signing certificate SHA-256 matches 0.2.0:
  82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa.
- Eight unit tests passed (six existing DSP/wave/edge tests + two new
  popup-height and placement geometry tests).
- No neural model/processing modifications in this build. Actual screen rendering,
  font scaling and interactions must still be checked on the user's phone;
  no Android emulator or physical device was available for this build.

## Previous verification from 0.2.0


- APK assembled using Android SDK 35.0.0, ECJ 3.38.0; arm64-v8a.
- Package ID io.leostrange.uvr, versionCode 2, min SDK 26, target 34.
- APK signature v2/v3 and 16 KiB ZIP alignment verified. Certificate identical to 0.1.0.
  SHA-256 certificate: 82580a09cb48a57c45606b2ca77ce1b0b7a4dc8437da40f8e41f3b14abb668aa.
- All ten catalog models downloaded on build host from UVR's model release. File sizes
  and UVR tail-MD5 values verified against catalog metadata; full SHA-256 values
  recorded in ModelCatalog.java for download validation. No weights in the archive/APK.
- Six unit tests passed (FFT vs DFT, FFT round-trip, STFT/ISTFT, reflection, WAV,
  edge coverage for each quality mode).
- Actual UVR_MDXNET_Main.onnx desktop CPU, ONNX Runtime 1.20.0, HIGH mode
  (50% overlap + phase-inversion denoise); synthetic stereo, 44100 frames.
  Two WAVs each exactly 44100 frames, mix reconstructed within 1 PCM16 LSB.
- Actual Kuielab B vocals, bass, drums models, FAST mode, sequential CPU inference;
  synthetic stereo 22050 frames. Four WAVs each 22050 frames; sum reconstructed
  within 2 PCM16 LSB. All four outputs nonzero. Other is residual, not an
  independent model prediction.
- Smoke tests verify numerical pipeline, not perceptual quality or speed on phones.
- Android UI, download over device network, migration, MediaCodec behavior, thermal
  limits and performance on device have not been tested for 0.2.0.
- The previous version 0.1.0 was reported by the user to separate the audio with a
  slight audible vocal residue near the beginning.
