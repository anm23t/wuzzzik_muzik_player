# 020. ReplayGain without tags: the app measures loudness itself

Status: proposed (2026-12-14), version 2.10 of `ROADMAP.md` (tasks 2.10.1–2.10.4). Written as an implementation
guide: every task below can be done on its own, in order, by reading only this file, `CLAUDE.md` and the files it
names.

## Problem

Most of the owner's files have no ReplayGain tags. Today `ReplayGain.factor` (`core:model`) gives such a file only
the fixed "Files without tags" gain (`ReplayGainSettings.untaggedGainDb`, −6 dB by default), so loud and quiet
untagged tracks stay uneven. The app must measure the loudness of a file itself and use it like a tag.

## Decision in short

- Loudness is measured by **ITU-R BS.1770-4 / EBU R128** (the basis of ReplayGain 2.0): K-weighting, 400 ms blocks
  with 75 % overlap, absolute gate −70 LUFS, relative gate −10 LU. Gain = **−18 LUFS − integrated loudness**. Peak =
  highest absolute sample (sample peak, not true peak).
- Pure Kotlin in `core:model` (`LoudnessMeter`), tested on synthetic signals with the EBU Tech 3341 expected values.
- The decoding pass is the one of the waveform (`WaveformDecoder`), turned into a general PCM pass that feeds any
  number of consumers. No new library.
- Results live in a new table `track_loudness` (a cache, like the waveform: not in the backup, never written into the
  file, invalid when the file changes). Album gain is computed from per-track **block histograms**, so it is the
  real gated loudness of the whole album, not an average of track values.
- Source of the gain, per track: **tags → measured → "Files without tags"**. The track volume of 2.9.4 stays on top.
- Measured values reach the audio processor as a live map, like `volumeOffsets` today, so a track measured while the
  queue plays is levelled the next time it starts, without rebuilding the queue.
- Measuring: a track without tags and without a valid measurement is measured after it starts playing (one-time
  work, no constraints); "Measure library loudness" in the settings runs a WorkManager job only while charging, one
  track at a time, with progress and cancel. WorkManager is already in the catalog (`androidx-work-runtime-ktx`,
  used by `feature:settings`): adding it to `core:playback` is not a new dependency of the APK.

Rejected: writing the measured values into the file tags (key decision 2 allows it, but the owner did not ask for it,
and a scan of a whole library would then write into every file); `libebur128` through JNI (new native code to build
and license-check for about 300 lines of Kotlin); measuring the played PCM in the audio sink (holes after a seek,
two decks, crossfade).

## Constants (put them in one place, `Loudness` object in `core:model`)

| Name | Value | Meaning |
|---|---|---|
| `REFERENCE_LUFS` | −18.0 | ReplayGain 2.0 reference |
| `BLOCK_MS` | 400 | gating block |
| `STEP_MS` | 100 | block step (75 % overlap) |
| `ABSOLUTE_GATE_LUFS` | −70.0 | |
| `RELATIVE_GATE_LU` | −10.0 | |
| `HISTOGRAM_MIN_LUFS` | −70.0 | lowest bin (blocks under it are gated anyway) |
| `HISTOGRAM_MAX_LUFS` | +5.0 | blocks above go into the last bin |
| `HISTOGRAM_STEP_LU` | 0.1 | bin width; 751 bins |
| `MIN_GAIN_DB` / `MAX_GAIN_DB` | −30.0 / +20.0 | a measured gain is clamped to this |
| `ANALYZER_VERSION` | 1 | bump when the algorithm changes; older rows count as not measured |

## Algorithm (task 2.10.1)

### K-weighting for any sample rate

Two biquads per channel, in `Double`, coefficients from the analog prototype by the bilinear transform (the same
formulas as libebur128; do not hard-code the 48 kHz table):

```
Stage 1, high shelf:  f0 = 1681.974450955533, G = 3.999843853973347 dB, Q = 0.7071752369554196
  K  = tan(PI * f0 / fs)
  Vh = 10^(G / 20)
  Vb = Vh^0.4996667741545416
  a0 = 1 + K/Q + K*K
  b0 = (Vh + Vb*K/Q + K*K) / a0
  b1 = 2 * (K*K - Vh) / a0
  b2 = (Vh - Vb*K/Q + K*K) / a0
  a1 = 2 * (K*K - 1) / a0
  a2 = (1 - K/Q + K*K) / a0

Stage 2, high pass:   f0 = 38.13547087602444, Q = 0.5003270373238773
  K  = tan(PI * f0 / fs)
  b0 = 1, b1 = -2, b2 = 1
  a1 = 2 * (K*K - 1) / (1 + K/Q + K*K)
  a2 = (1 - K/Q + K*K) / (1 + K/Q + K*K)
```

Direct form II transposed, `y = b0*x + s1; s1 = b1*x - a1*y + s2; s2 = b2*x - a2*y`. Check: at 48 000 Hz stage 1
must give b0 = 1.53512485958697, b1 = −2.69169618940638, b2 = 1.19839281085285, a1 = −1.69065929318241,
a2 = 0.73248077421585; stage 2 a1 = −1.99004745483398, a2 = 0.99007225036621 (BS.1770 table, tolerance 1e-8).

### Blocks

- Input: interleaved float samples in −1..1, `channelCount` ≥ 1, `sampleRate` > 0.
- Per channel keep the running sum of squares of the filtered signal over each 100 ms **step** (`stepFrames =
  round(sampleRate * 0.1)`). A block is the last 4 steps; the first block is complete after 4 steps. Keep a ring of
  4 step sums per channel; a trailing partial step is dropped (as BS.1770 does).
- Channel weights: 1.0 for channels 0, 1, 2; for exactly 6 channels (5.1, order L R C LFE Ls Rs) channel 3 has
  weight 0 and channels 4, 5 have 1.41; any other layout: all 1.0.
- Block energy `E = Σ w_c * (sum of squares of c over the block) / blockFrames`. Block loudness
  `L = -0.691 + 10 * log10(E)`; `E == 0` is −∞ (always gated).

### Histogram and integrated loudness

- Every block with `L >= HISTOGRAM_MIN_LUFS` adds 1 to bin `floor((min(L, MAX) - MIN) / STEP)` (clamp the index to
  0..750). Blocks under −70 are not kept: they never pass the absolute gate.
- The bin stands for the energy of its centre: `E_bin = 10^((MIN + (i + 0.5) * STEP + 0.691) / 10)`.
- Integrated loudness from a histogram (`Loudness.integrated(histogram): Double?`):
  1. `n = Σ count`; if `n == 0` → null (silence or shorter than 400 ms).
  2. `relativeGate = -0.691 + 10*log10(Σ count_i * E_i / n) + RELATIVE_GATE_LU`.
  3. Over the bins whose centre `>= relativeGate`: `-0.691 + 10*log10(Σ count_i * E_i / Σ count_i)`; none → null.
- The error of 0.1 LU bins is under ±0.05 LU, far below what can be heard.
- Album: add the histograms of the tracks bin by bin, then the same `integrated`. This is why histograms are stored.

### Result

```kotlin
/** What one measurement of a file gives (task 2.10.1). */
data class TrackLoudness(
    val integratedLufs: Double,
    val samplePeak: Float,          // max |sample| over all channels, 1.0 = full scale
    val histogram: LoudnessHistogram,
)
fun TrackLoudness.gainDb(): Float = (REFERENCE_LUFS - integratedLufs).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB).toFloat()
```

`LoudnessHistogram` wraps an `IntArray(751)` and has `plus(other)`, `encode(): ByteArray`, `decode(bytes)`.
Encoding: the byte `1` (format version), then for every non-zero bin a pair of unsigned LEB128 varints
`(index - previousIndex, count)`, `previousIndex` starting at −1. A typical track is 100–300 bytes. A broken blob
decodes as null (the row then counts as not measured).

### API of the meter

```kotlin
class LoudnessMeter(sampleRate: Int, channelCount: Int) {
    fun add(samples: FloatArray, frames: Int)   // interleaved, frames * channelCount values
    fun result(): TrackLoudness?                // null when nothing passed the gates
}
```

No Android types, no allocation per sample. `add` may be called with any chunk size; results must not depend on how
the PCM is cut into chunks (there is a test for it).

### Tests of 2.10.1 (`core/model/src/test/.../LoudnessMeterTest.kt`, JUnit 5, table where it fits)

Signals are generated in the test (no files). "Sine at X dBFS" = amplitude `10^(X/20)`, 1000 Hz, same signal in
every channel. Tolerance ±0.1 LU unless written otherwise.

| Case | Signal | Expected integrated |
|---|---|---|
| 3341 #1 | stereo sine −23 dBFS, 20 s, 48 kHz | −23.0 |
| 3341 #2 | stereo sine −33 dBFS, 20 s, 48 kHz | −33.0 |
| 3341 #3 | stereo −36 dBFS 10 s, −23 dBFS 60 s, −36 dBFS 10 s | −23.0 |
| 3341 #4 | stereo −72 10 s, −36 10 s, −23 60 s, −36 10 s, −72 10 s | −23.0 |
| 3341 #5 | stereo −26 dBFS 20 s, −20 dBFS 20.1 s, −26 dBFS 20 s | −23.0 |
| mono | mono sine −23 dBFS, 20 s | −26.0 (one channel: 3 dB less) |
| rates | stereo sine −23 dBFS at 44 100, 88 200, 96 000, 192 000 Hz | −23.0 |
| silence | 10 s of zeros | `result() == null` |
| too short | 300 ms sine | `result() == null` |
| chunking | the #3 signal fed in chunks of 1, 7, 4096 frames and at once | the same value, ±1e-9 |
| peak | stereo sine −6 dBFS | `samplePeak` = 0.501 ± 0.001 |
| gain | integrated −23 → `gainDb()` 5.0; −5 → −13.0; −60 → clamped 20.0 | exact |
| album | histogram of #1 plus histogram of #2 (same length) | −25.6 ± 0.1 (gated mean of both) |
| codec | `decode(encode(h)) == h` for empty, one bin, all bins; garbage → null | |
| filters | coefficients at 48 kHz (see above) | 1e-8 |

Commit: `feat(model): measure loudness by EBU R128`.

## Storage and use (task 2.10.2)

### Database, schema 23 → 24

```sql
CREATE TABLE track_loudness (
  track_id INTEGER NOT NULL PRIMARY KEY REFERENCES track(id) ON DELETE CASCADE,
  integrated_lufs REAL NOT NULL,
  sample_peak REAL NOT NULL,
  histogram BLOB NOT NULL,
  file_size INTEGER,          -- track.file_size when measured
  date_modified INTEGER,      -- track.date_modified when measured
  analyzer_version INTEGER NOT NULL,
  measured_at INTEGER NOT NULL
);
CREATE TABLE track_loudness_failed (  -- files the decoder could not read; not retried until the file changes
  track_id INTEGER NOT NULL PRIMARY KEY REFERENCES track(id) ON DELETE CASCADE,
  file_size INTEGER, date_modified INTEGER, analyzer_version INTEGER NOT NULL
);
```

- A separate table, not columns of `track`: the scan upserts `track` through its own projection (see the
  `rg_track_gain` block in `Entities.kt`) and must not have to know about measurements.
- **Valid row** = `file_size` and `date_modified` equal those of the `track` row and `analyzer_version ==
  ANALYZER_VERSION`. Invalid rows are ignored by reads and overwritten by the next measurement; no cleanup job.
- Migration in `Migrations.kt` (`MIGRATION_23_24`), a `MigrationTest` case that opens 23 with a track and checks the
  empty tables in 24, as the other migrations do. Bump `version = 24` in `MuzzzloDatabase`.
- Not in the backup (`BackupDao`, `DefaultBackupRepository` stay as they are). Add one line to `DATABASE.md`.

### DAO (`LoudnessDao` in `core:database`)

- `upsert(row)`, `markFailed(row)`.
- `observeValid(): Flow<List<ValidLoudnessRow>>` — join with `track`, valid rows only, columns
  `track_id, album_id, integrated_lufs, sample_peak` (no blob: this flow feeds playback).
- `histogramsOfAlbum(albumId): List<ByteArray>` and `presentTrackCountOfAlbum(albumId): Int`.
- `unmeasuredTrackIds(limit): List<Long>` — present tracks (`is_missing = 0`) with no ReplayGain tag
  (`rg_track_gain IS NULL AND rg_album_gain IS NULL`), without a valid row and without a valid failed row, ordered
  by `id`.
- DAO tests on the in-memory database (as `LibraryDao` tests do): validity by size, by date, by version; cascade on
  track delete; `unmeasuredTrackIds` skips tagged, measured, failed, missing tracks.

### Album gain

`album_loudness` is **not** stored. The repository computes the album values when a track of the album is saved and
keeps them in memory (`MutableStateFlow<Map<Long, AlbumLoudness>>`), and computes all albums once lazily on the
first subscription (histograms are read album by album, never all at once). An album gets a value only when every
present track of it has a valid row; otherwise its tracks play by track gain, as the roadmap asks. Album peak = max
of the track peaks.

### Model and repository

In `core:model`:

```kotlin
/** Measured loudness of the library (decision 020). Implemented in `core:library`. */
interface LoudnessRepository {
    /** ReplayGain values from the measurements, by track id: track gain/peak, album gain/peak when the album is whole. */
    fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>>
    suspend fun unmeasuredTrackIds(limit: Int): List<Long>
    suspend fun save(trackId: Long, loudness: TrackLoudness)
    suspend fun markFailed(trackId: Long)
}
```

`ReplayGainInfo` gets one function: `fun orMeasured(measured: ReplayGainInfo?): ReplayGainInfo = if (hasGain ||
measured == null) this else measured`. `ReplayGain.factor` itself does **not** change: the preamp and clip
protection apply to measured values exactly as to tags, and a measured value is never "untagged". Add rows to
`ReplayGainTest` for the choice of source (table: tags only / measured only / both → tags win / neither → untagged
gain / measured track only with mode ALBUM → track gain / measured with mode OFF → 1.0).

### Playback

- `ReplayGainAudioProcessor` gets `@Volatile var measuredGains: Map<Long, ReplayGainInfo>` next to `volumeOffsets`
  (same setter pattern, calls `updateTarget()`), and `factorOf` uses
  `stream.info.orMeasured(stream.trackId?.let(measuredGains::get))`.
- `PlaybackService` collects `loudness.observeMeasured().distinctUntilChanged()` and sets it on every renderer,
  exactly like the `trackVolumes.observeOffsets()` block. Nothing changes in `TrackMediaItems`.
- Processor test: a stream without tags and with a measured entry uses the measured gain; with tags it ignores it;
  a change of the map moves the target (as the `volumeOffsets` tests do).

### One decoding pass

- Split `PcmPeaks` into `PcmReader` (reads 16/24/32-bit and float PCM into a reused `FloatArray` of interleaved
  samples, −1..1) and consumers: `fun interface PcmConsumer { fun add(samples: FloatArray, frames: Int) }`.
  `PeakCollector` gets an adapter that takes the max over channels per frame (the current behaviour, keep
  `PcmPeaksTest` green by moving it onto the adapter). `LoudnessMeter` is the second consumer.
- `WaveformDecoder` becomes `AudioDecoder.decode(uri, onFormat: (sampleRate, channels) -> List<PcmConsumer>)`: the
  consumers are created when the real output format is known (`INFO_OUTPUT_FORMAT_CHANGED` for `MediaCodec`,
  `AlacConfig` for ALAC). If the format changes a second time in one file, the pass fails (returns false).
- `DefaultWaveformRepository` passes both consumers when the track has no tags and no valid measurement, and saves
  the loudness through `LoudnessRepository` after a complete pass. A cancelled pass saves nothing.

Commits: `feat(database): store measured loudness`, `feat(playback): level untagged tracks by measured loudness`.

## Measuring the library (task 2.10.3)

- `LoudnessWorker` (`CoroutineWorker`, `core:playback`, dependencies through an `@EntryPoint`, the same pattern as
  `AutoBackupWorker` in `feature:settings`). Loop: `unmeasuredTrackIds(limit = 1)`, decode with only the
  `LoudnessMeter` consumer (no waveform: the waveform cache is LRU 8 MB and would be flushed), `save` or
  `markFailed`, `setProgress(done, total)`, repeat until the list is empty or `isStopped`. `total` is counted once
  at the start. Decoding runs on `Dispatchers.IO`, one file at a time, through the same `Mutex` as the waveform so
  the big player never waits for two decoders.
- Two kinds of runs, one worker class, input `MODE`:
  - `LIBRARY`: unique work `loudness-library`, `ExistingWorkPolicy.KEEP`, constraints `setRequiresCharging(true)`,
    `setRequiresBatteryNotLow(true)`. Started by the settings button.
  - `TRACK`: unique work `loudness-track`, `ExistingWorkPolicy.APPEND_OR_REPLACE`, input `TRACK_ID`, no
    constraints. Enqueued by a small `LoudnessDriver` in `PlaybackService` on `onMediaItemTransition` when the item
    has no tags, ReplayGain mode is not OFF, and the id is not in the last `observeMeasured()` map. The driver
    keeps a set of ids already enqueued in this service life, so a repeat of the same track does not enqueue it
    twice.
- `LoudnessScheduler` interface in `core:model` (`startLibrary()`, `cancelLibrary()`, `measureTrack(id)`,
  `observeLibraryRun(): Flow<LoudnessRun>` with `Idle`, `WaitingForCharging`, `Running(done, total)`, `Done`),
  implementation over `WorkManager.getWorkInfosForUniqueWorkFlow`. `WaitingForCharging` = state ENQUEUED with the
  charging constraint not met.
- Settings, ReplayGain group (`ReplayGainRows.kt`): a row "Measure library loudness" with the counter "N of M" while
  running, "Waiting for charging", or the number of measured / untagged tracks when idle; tapping it while running
  asks to cancel. Strings in `values/strings.xml` and `values-ru/strings.xml`, the hint of "Files without tags" is
  rewritten: it now applies only to files that could not be measured yet. No mockup for the row: follow
  `DESIGN.md` section 7 and mark it "without mockup, agent's version".
- Tests: worker logic is extracted into `LoudnessRun` steps that take the repository and the analyzer as interfaces
  (pure, JUnit 5 with fakes): skips measured, marks failed, stops on cancel, reports progress; `LoudnessDriver`
  decides to enqueue (table: tags / measured / mode OFF / already enqueued); settings ViewModel maps `LoudnessRun` to
  the row state.

Commit: `feat(settings): measure the loudness of the library while charging`.

## Phone check (task 2.10.4)

Debug build only (`org.muzzzlo.player.debug`), fixtures generated with ffmpeg as the memory note on device testing
says: two untagged sine tracks 10 dB apart must sound equal after the first play; an untagged album played in order
in mode Auto keeps its difference once all its tracks are measured; track volume still moves on top; the library
run waits without a charger and runs with one; cancel stops it. Release `v2.10`.

## Pitfalls (read before coding)

1. Never call `random` or any I/O inside a comparator, and never hold `Mutex` across `withContext(Main)`.
2. `MediaCodec` may change the output format after the first buffer (`INFO_OUTPUT_FORMAT_CHANGED`): create the meter
   only then, never from the extractor format (sample rate of HE-AAC doubles there).
3. 24-bit PCM is packed little-endian, 3 bytes; 32-bit integer PCM is `Int / 2^31`. Reuse the scaling of `PcmPeaks`.
4. Filters and sums in `Double`; `Float` drifts by more than 0.1 LU on a 10-minute track.
5. Keep the per-channel filter state across `add` calls; reset it only in a new meter.
6. A gain is in dB, a peak is linear; do not store the peak in dBFS.
7. Measured values never go into the file, never into `track.rg_*` columns and never into the backup JSON.
8. Do not touch `ReplayGain.factor`'s formula; the merge is only `orMeasured`.
9. All database and file work off the main thread, dispatchers from `DispatcherProvider`.
10. New public classes get KDoc; update `CODEMAP.md` (row "Звук") and `ARCHITECTURE.md` if the module graph changes.
