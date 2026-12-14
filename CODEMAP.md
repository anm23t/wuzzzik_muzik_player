# Карта кода

Указатель для агентов и новых участников: где что лежит. Не пересказ архитектуры, подробности в [ARCHITECTURE.md](ARCHITECTURE.md), [DATABASE.md](DATABASE.md) и [DESIGN.md](DESIGN.md). Смотри сюда до поиска по коду. Новый модуль, экран или крупный класс дописывается в том же коммите.

Имя класса в таблицах это имя файла `Имя.kt` в названном модуле.

## Модули и пакеты

| Модуль | Исходники | Что внутри |
|---|---|---|
| `app` | `app/src/main/kotlin/org/muzzzlo/player` | точка входа, навигация, плеер поверх экранов, акцент и фон |
| `core:model` | `core/model/src/main/kotlin/org/muzzzlo/player/core/model` | чистый Kotlin: модели, интерфейсы репозиториев, правила и расчёты |
| `core:database` | `core/database/src/main/kotlin/org/muzzzlo/player/core/database` | Room, миграции, резервная копия, дубли |
| `core:library` | `core/library/src/main/kotlin/org/muzzzlo/player/core/library` | сканер, репозитории, обложки, тексты, плейлисты |
| `core:tags` | `core/tags/src/main/kotlin/org/muzzzlo/player/core/tags` | чтение и безопасная запись тегов, TagLib через JNI (`core/tags/src/main/cpp`) |
| `core:playback` | `core/playback/src/main/kotlin/org/muzzzlo/player/core/playback` | сервис, деки, очередь, обработка звука, ALAC (`core/playback/src/main/cpp`) |
| `core:stats` | `core/stats/src/main/kotlin/org/muzzzlo/player/core/stats` | прослушивания, топы, итоги |
| `core:network` | `core/network/src/main/kotlin/org/muzzzlo/player/core/network` | HTTPS-клиент, частота запросов, источники в сети (GitHub, MusicBrainz, lrclib.net) |
| `core:designsystem` | `core/designsystem/src/main/kotlin/org/muzzzlo/player/core/designsystem` | `theme`, `component`, `gesture` |
| `feature:library` | `feature/library/src/main/kotlin/org/muzzzlo/player/feature/library` | главный экран, альбомы, исполнители, треки, поиск, дубли |
| `feature:player` | `feature/player/src/main/kotlin/org/muzzzlo/player/feature/player` | плеер, очередь, тексты, таймер сна, звук |
| `feature:playlists` | `feature/playlists/src/main/kotlin/org/muzzzlo/player/feature/playlists` | обычные, умные, авто и сгенерированные плейлисты |
| `feature:settings` | `feature/settings/src/main/kotlin/org/muzzzlo/player/feature/settings` | настройки, DataStore, автокопия, эквалайзер, обновления |
| `feature:stats` | `feature/stats/src/main/kotlin/org/muzzzlo/player/feature/stats` | статистика и слайды итогов |
| `feature:tag-editor` | `feature/tag-editor/src/main/kotlin/org/muzzzlo/player/feature/tageditor` | редактор тегов, пакетная правка, переименование, синхронизация текста |

## Вид задачи → где смотреть

| Задача | Ключевые классы | Тесты | Что читать |
|---|---|---|---|
| Сканирование, индексация, папки | library: `MediaStoreSource`, `LibraryIndexer`, `ScanFilter`, `FileFilters`, `FileTagLoader`; model: `FolderSelection` | `core:library`, model | ARCHITECTURE 3 |
| Исполнители: разбиение, алиасы, составные имена, проверка | model: `ArtistSplitter`, `NameNormalizer`, `CompoundRules`, `ArtistCheck`; library: `ArtistNames`, `CompoundRecalculation`, `DefaultArtistProfileRepository` | model, `core:library` | ARCHITECTURE 4; DATABASE: artist, artist_compound |
| Списки и карточки альбомов и исполнителей | feature:library: `AlbumListScreen`, `AlbumScreen`, `ArtistScreens`, `LibraryViewModels`, `AlbumSort`, `ArtistSort`, `SortableListScreen`; library: `DefaultLibraryRepository`, `ArtistAlbums`; database: `LibraryDao` | `feature:library`, `core:database` | ARCHITECTURE 9; DESIGN 3 |
| Главный экран, поиск, дубли | feature:library: `HomeScreen`, `HomeRows`, `SearchViewModel`, `DuplicatesScreen`; model: `Search`, `ContinueListening`, `Duplicates`; database: `DuplicateDao` | `feature:library`, model | ARCHITECTURE 9 |
| Теги: чтение и запись | tags: `TagLibTagReader`, `SafeTagWriter`, `PropertyEditor`; model: `TrackTags`; library: `DefaultTrackTagRepository` | `core:tags` (юнит и `androidTest`) | ARCHITECTURE 5; decisions 001, 005 |
| Редактор тегов, пакет, переименование | tag-editor: `TagEditorViewModel`, `BatchTagEditorViewModel`, `AlbumWriter`, `RenameViewModel`, `TagDraft`; model: `TagWriter`, `FileRename` | `feature:tag-editor` | ARCHITECTURE 9 |
| Теги из MusicBrainz | model: `MusicBrainz` (`MusicBrainzJson`, `MbMatching`, `MusicBrainzSource`, `OnlineLookup`); network: `MusicBrainzClient`; tag-editor: `TrackMusicBrainz`, `MusicBrainzFill`, `MusicBrainzDialogs`; образцы `core/model/src/test/resources/musicbrainz` | model, `core:network`, `feature:tag-editor` | decisions 019 |
| Теги альбома из MusicBrainz | model: `MusicBrainzAlbum` (`MusicBrainzReleaseJson`, `AlbumMatching`, `AlbumTagEdits`, `MusicBrainzReleases`); network: `MusicBrainzClient`; tag-editor: `AlbumMusicBrainzViewModel`, `AlbumMusicBrainzScreen`, `AlbumWriter` (общий цикл записи с пакетным редактором) | model, `core:network`, `feature:tag-editor` | decisions 019 |
| Тексты из lrclib.net | model: `Lrclib` (`LrclibJson`, `LyricsChoice`, `OnlineLyricsSource`); network: `LrclibClient`; tag-editor: `LyricsLookup`, `LyricsOnlineViews`, `LyricsFindScreen`, `LyricsBatchScreen` (с их ViewModel); designsystem: `LyricsBatchEntry`, `PickedTracksBar`; player: `EmptyLyrics` | model, `core:network`, `feature:tag-editor`, `feature:player` | decisions 019 |
| Удаление и переименование файлов | library: `DefaultTrackFileDeletion`, `DefaultTrackFileRenamer`; app: `TrackDeletionViewModel`; model: `TrackDeletion` | `core:library`, app | ARCHITECTURE 5 |
| Тексты: LRC, TTML, подсветка, синхронизация | model: `LrcParser`, `TtmlParser`, `TtmlWriter`, `Lyrics`; library: `DefaultLyricsRepository`, `DefaultLyricsFileStore`; player: `LyricsViews`; tag-editor: `LyricsSyncScreen` | model, `feature:player` | decisions 016 |
| Воспроизведение и очередь | playback: `PlaybackService`, `CrossfadePlayer`, `MediaControllerPlayer`, `QueueShuffle`, `ListOrderTimeline`, `PlaybackStateStore`; model: `PlayerController` | `core:playback` | ARCHITECTURE 6; decisions 011 |
| Звук: ReplayGain, тишина, эквалайзер, строй и скорость | playback: `AudioRenderersFactory`, `ReplayGainAudioProcessor`, `EqualizerAudioProcessor`, `SilenceTrimAudioProcessor`, `SoundParameters`; громкость трека: model `TrackVolume`, library `DefaultTrackVolumeRepository`, player `SoundViewModel`; измерение громкости (EBU R128): model `Loudness` (`LoudnessHistogram`, `TrackLoudness`), `LoudnessMeter`, `LoudnessRepository`; library `DefaultLoudnessRepository`; database `LoudnessDao`; playback `AudioDecoder`, `PcmReader`, `DecodeLock`; фоновый прогон: model `LoudnessScheduler`, playback `LoudnessSteps`, `LoudnessWorker`, `WorkManagerLoudnessScheduler`, `LoudnessDriver`, settings `LoudnessViewModel`, `ReplayGainRows` | `core:playback`, model | decisions 014, 015, 020 |
| Виджет на рабочий стол | model: `NowPlayingWidget` (`WidgetState`, `WidgetStates`, `WidgetLayouts`); playback: `WidgetDriver`, `ResumedQueue`; app: `widget/WidgetViews`, `AppNowPlayingWidget`, `NowPlayingWidgetProvider`; `app/src/main/res/layout/widget_*.xml` | model, `core:playback` | decisions 018 |
| Экран плеера, жесты, волна | player: `PlayerScreen`, `QueueScreen`, `CoverSwipe`; app: `PlayerSheetState`; designsystem: `WaveformBar`; playback: `AudioDecoder`, `DefaultWaveformRepository` | `feature:player` | DESIGN 3; decisions 013 |
| Non-stop: подстановка треков в конце очереди | model: `NonStop` (`NonStopInput`, `NonStopSource`); library: `DefaultNonStopSource`, `DefaultNonStopBans`; playback: `NonStopDriver`; player: `NonStopViewModel`, `NonStopViews`, `QueueScreen`; settings: `NonStopBanRows`, `NonStopBansViewModel` | model, `feature:player` | ROADMAP 2.9.5 |
| Плейлисты и M3U | model: `Playlist`, `M3u`, `PlaylistTransfer`; library: `DefaultPlaylistRepository`; database: `PlaylistDao`; playlists: `PlaylistViewModels` | `feature:playlists`, `core:library` | ARCHITECTURE 9 |
| Сгенерированные плейлисты и микс дня | model: `GeneratedPlaylists`, `DailyMix`, `GeneratedCovers`, `CalendarPeriod`; library: `GeneratedSetBuilder`, `DefaultGeneratedPlaylistRepository`, `SetCoverCopier` | model, `core:library` | ARCHITECTURE 9; DATABASE: generated_playlist |
| Умные плейлисты | model: `SmartRules`, `RuleEvaluation`; library: `DefaultSmartPlaylistRepository`, `DefaultTrackFactsSource`; playlists: `SmartEditorScreen`, `SmartDraft` | model, `feature:playlists` | DATABASE: smart_playlist |
| Оценки и избранное | model: `TrackMarks`, `AlbumRating`; library: `DefaultTrackMarksRepository`; designsystem: `RatingDialog`, `RatingPill` | model, `core:library` | decisions 008 |
| Статистика и порог прослушивания | playback: `ListenTracker`; stats: `ListenWriter`, `DefaultStatsRepository`; model: `ListenSession`, `ListenCsv`; database: `ListenEventDao` | `core:stats`, model | ARCHITECTURE 7; DATABASE: listen_event |
| Итоги за период и года | model: `PeriodSummary`, `StatsPeriod`; stats: `SummaryCalculator`, `YearHighlightsCalculator`; feature:stats: `SummaryScreen`, `SummarySlides` | `core:stats`, `feature:stats` | ARCHITECTURE 9 |
| Обложки, акцент, живой фон | library: `DefaultCoverRepository`, `CoverDiskCache`, `AccentPicker`, `BackgroundPalette`, `FolderCovers`; app: `AccentViewModel`, `AppBackground` | `core:library` | DESIGN 4; decisions 010 |
| Шрифты и пары шрифтов | designsystem: `Type` (`TypefacePair`, `muzzzloTypography`), `Theme`; model: `FontPair`; settings: `FontPairRows` | `core:designsystem`, `feature:settings` | DESIGN 2; decisions 017 |
| Проверка обновлений | network: `GithubReleaseSource`; settings: `UpdateViewModel`; model: `UpdateCheck` | `feature:settings`, `core:network`, model | ARCHITECTURE 9 |
| Сеть: клиент, выключатели, согласие | network: `HttpsClient`, `RateLimiter`, `UserAgent`, `NetworkModule`; model: `OnlineSources` (`OnlineSource`, `OnlineSourceSwitches`, `ConsentGate`); settings: `DataStoreOnlineSourceSwitches`, `NetworkRows`, `NetworkSettingsEditor`; designsystem: `NetworkConsentDialog` | `core:network`, model, `feature:settings` | decisions 019 |

## Точки входа

| Что | Где |
|---|---|
| Приложение и Activity | app: `MuzzzloApp`, `MainActivity` |
| Навигация и маршруты | app: `MuzzzloNavHost`; анимации переходов `ScreenTransitions` |
| DI (Hilt) | `di/` или `*Module.kt` в своём модуле: `AppModule`, `WidgetModule`, `NetworkModule`, `DatabaseModule`, `BackupModule`, `LibraryModule`, `PlaybackModule`, `StatsModule`, `TagsModule`, `TagEditorModule`, `SettingsModule` |
| Сервис воспроизведения | playback: `PlaybackService` (виджет через `WidgetDriver`, восстановление очереди `onPlaybackResumption`) |
| Сканер | library: `DefaultLibraryRepository` (`scan`), `LibraryIndexer` |
| Безопасная запись в файл | tags: `SafeTagWriter`, `WriteJournal`, `OriginalFiles`, `TagFileRecovery` |
| Настройки | model: `AppSettings`; settings: `DataStoreSettingsRepository`, `SettingsScreen`, `SettingsViewModel` |
| Резервная копия | model: `Backup`, `BackupReading`; database: `DefaultBackupRepository` (`backup/`), `BackupDao`; settings: `BackupViewModel`, `AutoBackupWorker` |
| Схема и миграции БД | database: `MuzzzloDatabase`, `Entities`, `Migrations`; `core/database/schemas` |

## Интерфейс

| Что | Где |
|---|---|
| Строки (en и ru рядом) | `src/main/res/values/strings.xml` и `src/main/res/values-ru/strings.xml` своего модуля; общие в `core/designsystem/src/main/res/values` |
| Иконки | `core/designsystem/src/main/res/drawable` (`ic_*.xml`) |
| Шрифты | `core/designsystem/src/main/res/font`, лицензии и источники в `core/designsystem/fonts` |
| Токены | `core/designsystem/src/main/kotlin/org/muzzzlo/player/core/designsystem/theme`: `Theme`, `Type`, `MuzzzloDimens`, `AccentColors`, `FrameStyle`, `MuzzzloMotion` |
| Компоненты | `core/designsystem/src/main/kotlin/org/muzzzlo/player/core/designsystem/component`: каркас `ScreenFrame`, строки `LibraryRows` и `TrackRow`, меню трека `TrackActionsMenu`, окно `MuzzzloDialog`, кнопки `PillButton` и `RoundIconButton` |
| Экран без макета | DESIGN, разделы 5 и 7 |

## Тесты и команды

- Юнит-тесты лежат в `src/test` своего модуля, на устройстве только `core/tags/src/androidTest`.
- Один модуль: `./gradlew :core:model:test`, для Android-модулей `./gradlew :core:library:testDebugUnitTest`.
- Эталонные аудиофайлы: `core/tags/src/test/resources`.
- Перед коммитом: `./gradlew test ktlintCheck detekt assembleDebug`.

## Прочее

- Решения: `docs/decisions` (номер в таблицах выше это номер файла). Релиз: `docs/RELEASING.md`. Задачи: `ROADMAP.md`.
- `spikes/` — черновые пробы, в сборку не входят.
