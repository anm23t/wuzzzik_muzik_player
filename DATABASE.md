# DATABASE

Схема БД (Room/SQLite). Версия схемы: 24. Любое изменение сопровождается миграцией и тестом миграции.

Соглашения: `id` это автоинкрементный `INTEGER PRIMARY KEY`, время хранится как миллисекунды Unix (UTC), строки поиска хранятся в нормализованном виде (без регистра, лишних пробелов).

## Таблицы

### artist
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| name | TEXT NOT NULL | Основное отображаемое имя |
| name_key | TEXT NOT NULL UNIQUE | Нормализованное имя для сравнения |
| sort_name | TEXT | Имя для сортировки (необязательно) |
| photo_uri | TEXT | Путь к фото исполнителя, добавленному пользователем вручную: уменьшенная копия в личной папке приложения (необязательно). Сканирование это поле не трогает |

Индекс: уникальный по `name_key`.

### artist_alias
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| alias_key | TEXT NOT NULL UNIQUE | Нормализованный вариант написания |
| alias_display | TEXT NOT NULL | Как вариант выглядел в тегах |
| artist_id | INTEGER NOT NULL | FK -> artist.id, ON DELETE CASCADE |

Сюда пишутся решения кнопки "Проверка" и старые написания после переименования или объединения исполнителя в профиле (задача 0.4.4, схема версии 4). При сканировании ключ имени сначала ищется здесь. Удаление исполнителя удаляет его алиасы.

### album
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| title | TEXT NOT NULL | |
| title_key | TEXT NOT NULL | |
| year | INTEGER | |
| cover_hash | TEXT | Не используется: ключ кэша обложек считается из `uri`, размера, `date_modified` трека и размера миниатюры (`ARCHITECTURE.md`, раздел 3) |
| folder_cover_uri | TEXT | URI картинки в `MediaStore.Images`, которая служит обложкой альбома без обложки в тегах (задача 2.0.5, схема 13); `NULL`, если обложка из папки не используется |
| folder_cover_modified | INTEGER | `DATE_MODIFIED` этой картинки: заменённый файл получает новую миниатюру и сбрасывает `accent_color` |
| accent_color | INTEGER | Вычисленный акцентный цвет по обложке (ARGB). `NULL`: ещё не посчитан или сброшен после смены файла; `0`: посчитан, обложки нет, используется красный по умолчанию; у бесцветной обложки хранится нейтральный серый (с версии схемы 11, `docs/decisions/010-accent-extraction.md`) |

Индекс по `title_key`. Альбом определяется тройкой (`title_key`, `year`, набор исполнителей альбома). Исполнители альбома берутся из тега «Исполнитель альбома» (`ALBUMARTIST`, `TPE2`, `aART`), а если его нет, из исполнителей трека. Версия 3 схемы ничего не меняет в таблицах, она обнуляет `track.date_modified`, чтобы все файлы перечитались с новым правилом (задача 0.3.5a). Версия 6 добавляет `track.track_total` и `track.disc_total` и так же обнуляет `track.date_modified`, чтобы они заполнились (задача 0.4.11). Версия 7 добавляет столбцы ReplayGain (`track.rg_*`) и тоже обнуляет `track.date_modified` (задача 0.5.3). Версия 11 ничего не меняет в таблицах, она сбрасывает `album.accent_color` в `NULL`, чтобы акценты пересчитались по новым правилам для бесцветных обложек (задача 1.2.2). Версия 13 добавляет `album.folder_cover_uri` и `folder_cover_modified` (пустые; заполняет сканирование, когда пользователь включит обложки из папок, задача 2.0.5).

### album_artist
| Поле | Тип | Описание |
|---|---|---|
| album_id | INTEGER NOT NULL | FK -> album.id, ON DELETE CASCADE |
| artist_id | INTEGER NOT NULL | FK -> artist.id, ON DELETE CASCADE |
| position | INTEGER NOT NULL | Порядок исполнителей альбома |

PK: (`album_id`, `artist_id`).

### track
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| media_store_id | INTEGER | Идентификатор в MediaStore |
| uri | TEXT NOT NULL UNIQUE | URI файла |
| relative_path | TEXT | Путь относительно хранилища |
| title | TEXT NOT NULL | |
| title_key | TEXT NOT NULL | Нормализованное название для поиска |
| artist_tag_values | TEXT NOT NULL | Значения тега «Исполнитель» как прочитано из файла (JSON-массив строк), нужно для пересчёта разбиения без чтения файлов |
| album_id | INTEGER | FK -> album.id, ON DELETE SET NULL |
| track_number | INTEGER | |
| disc_number | INTEGER | |
| track_total | INTEGER | Всего треков на диске (тег `TRACKTOTAL`, `TRCK` «3/10», `trkn`), нужно для раздела «Singles» (версия схемы 6, задача 0.4.11) |
| disc_total | INTEGER | Всего дисков (версия схемы 6) |
| year | INTEGER | |
| duration_ms | INTEGER NOT NULL | |
| format | TEXT | mp3, flac, m4a, ogg и т.д. |
| bitrate | INTEGER | |
| file_size | INTEGER | |
| date_added | INTEGER | |
| date_modified | INTEGER | Для инкрементального сканирования |
| has_cover | INTEGER NOT NULL | 0/1 |
| has_lyrics | INTEGER NOT NULL | 0/1 |
| is_missing | INTEGER NOT NULL DEFAULT 0 | Файл пропал из MediaStore |
| deleted_at | INTEGER | Когда пользователь удалил файл в приложении (мс, задача 2.0.6, схема 14); NULL в остальных случаях. Через 30 дней строка забывается, если файл не вернулся из корзины; сканирование вернувшегося файла сбрасывает поле |
| is_damaged | INTEGER NOT NULL DEFAULT 0 | Файл уронил нативное чтение тегов и в карантине (`NativeCallGuard`): теги взяты из MediaStore. Версия схемы 2 |
| rating_tenths | INTEGER | Оценка 0-100 (шкала 0.0-10.0 с шагом 0.1, например 67 = 6.7), NULL = не оценён. Только в БД, в файлы не пишется |
| is_favorite | INTEGER NOT NULL DEFAULT 0 | Избранное. Только в БД |
| favorited_at | INTEGER | Когда трек добавлен в избранное (мс), порядок «Favorites» от последних добавленных. NULL, если не в избранном; 0, если момент неизвестен (избранное из старой резервной копии, идёт в конце). Версия схемы 10, задача 1.1.6 |
| volume_offset_tenths | INTEGER NOT NULL DEFAULT 0 | Громкость трека, заданная пользователем, в десятых дБ, от −120 до +120 с шагом 5 (`TrackVolume`); прибавляется к ReplayGain и действует и при выключенном ReplayGain, защита от клиппинга не даёт поднять пик выше полной шкалы. Сканирование её не трогает. Попадает в резервную копию (поле `volumeOffset` отметки трека) и заполняет только трек без своей громкости. Версия схемы 22, задача 2.9.4 |
| non_stop_banned_at | INTEGER | Когда пользователь нажал крестик «не предлагать» на треке из Non-stop (мс); NULL: трек может попасть в Non-stop. Список в настройках, оттуда трек возвращается (NULL). Сканирование не трогает. Попадает в резервную копию (поле `nonStopBannedAt` отметки трека), при импорте добавляется и не снимается. Версия схемы 23, задача 2.9.6 |
| rg_track_gain | REAL | ReplayGain трека в дБ (`REPLAYGAIN_TRACK_GAIN`, в Opus `R128_TRACK_GAIN` + 5 дБ), NULL = нет тега. Версия схемы 7, задача 0.5.3 |
| rg_track_peak | REAL | Пик трека (`REPLAYGAIN_TRACK_PEAK`, 1.0 = полная шкала) |
| rg_album_gain | REAL | ReplayGain альбома в дБ (`REPLAYGAIN_ALBUM_GAIN`, в Opus `R128_ALBUM_GAIN` + 5 дБ) |
| rg_album_peak | REAL | Пик альбома (`REPLAYGAIN_ALBUM_PEAK`) |

Индексы: по `album_id`, `title_key`, `date_modified`.

### track_artist
| Поле | Тип | Описание |
|---|---|---|
| track_id | INTEGER NOT NULL | FK -> track.id, ON DELETE CASCADE |
| artist_id | INTEGER NOT NULL | FK -> artist.id, ON DELETE CASCADE |
| position | INTEGER NOT NULL | Порядок исполнителей в теге |

PK: (`track_id`, `artist_id`). Индекс по `artist_id` для страницы исполнителя и статистики.

### genre и track_genre
`genre(id, name, name_key UNIQUE)` и `track_genre(track_id, genre_id, position)` с PK (`track_id`, `genre_id`), FK с `ON DELETE CASCADE` и индексом по `genre_id`. Схема версии 15 (задача 2.5.4, миграция 14→15). Жанры берутся из тегов, как исполнители: значение тега режется только по `;` (`GenreSplitter`, запятая не режет), имя сравнивается по `NameNormalizer.key`, первое встреченное написание даёт имя. Сканер и сохранение тегов заменяют связи трека; жанр без треков удаляется (пропавший трек свои жанры держит). Миграция 14→15 очищает `track.date_modified`, поэтому первый скан после обновления один раз перечитывает теги всех файлов. В резервную копию жанры не входят: их можно собрать сканированием.

### listen_event
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| track_id | INTEGER | FK -> track.id, ON DELETE SET NULL |
| started_at | INTEGER NOT NULL | Время начала, мс |
| played_ms | INTEGER NOT NULL | Сколько реально проиграно |
| duration_ms | INTEGER NOT NULL | Длительность трека на момент прослушивания |
| counted | INTEGER NOT NULL | 1, если прослушивание засчитано по порогу |
| skipped | INTEGER NOT NULL | 1, если пропущен |
| title_snapshot | TEXT NOT NULL | Снимок названия |
| artists_snapshot | TEXT NOT NULL | Снимок исполнителей (JSON-массив имён) |
| playlist_id | INTEGER | FK -> playlist.id, ON DELETE SET NULL. Плейлист, из которого запущена очередь (`PlayerController.play(..., playlistId)`); NULL для остальных. Версия схемы 9, задача 1.1.5 |
| source_kind | TEXT | Вид сгенерированного плейлиста, из которого запущена очередь (`GeneratedKind.key`, `PlayerController.play(..., generatedKind)`); NULL для остальных. Такие прослушивания не поднимают альбом в «Continue listening», показывают в нём сам сгенерированный плейлист и слабо весят в миксе дня. Попадает в резервную копию. Версия схемы 17, задача 2.5.7 |

Индексы: по `started_at`, по `track_id`, по `playlist_id`.

Схема версии 8 (задача 0.6.1, миграция 7→8). `artists_snapshot` кодируется так же, как `track.artist_tag_values`. Сканер обновляет строки `track` на месте, поэтому `track_id` обнуляется только при настоящем удалении трека из БД. Пропавший файл (`is_missing = 1`) связь сохраняет.

### playlist
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| name | TEXT NOT NULL | Имя (`PlaylistNames.clean`: без краевых пробелов, пробелы схлопнуты, до 100 символов); может повторяться |
| created_at | INTEGER NOT NULL | Момент создания, мс; вместе с именем узнаёт плейлист при импорте копии |
| last_played_at | INTEGER | Когда последний раз запущен с карточки плейлиста, мс; NULL до первого запуска. Место в «Continue listening» |
| cover_path | TEXT | Картинка, выбранная пользователем (файл в `playlist_covers` личной папки приложения, 512 px); NULL: обложка первого трека. Файл удаляется вместе с плейлистом, в резервную копию не входит. Версия схемы 12, задача 2.0.4 |
| cover_gradient | INTEGER | Градиентная обложка плейлиста, сохранённого кнопкой «Add» из сгенерированного (номер пары `CoverGradients`); видна, пока не выбрана своя картинка, «Reset cover» возвращает её. Попадает в резервную копию. Версия схемы 17, задача 2.5.7 |

### playlist_track
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | Своя запись: трек может стоять в плейлисте несколько раз |
| playlist_id | INTEGER NOT NULL | FK -> playlist.id, ON DELETE CASCADE |
| track_id | INTEGER NOT NULL | FK -> track.id, ON DELETE CASCADE |
| position | INTEGER NOT NULL | Порядок, 0 первый; добавление в конец, перестановка нумерует заново |

Индексы: по (`playlist_id`, `position`), по `track_id`.

Схема версии 9 (задача 1.1.5, миграция 8→9, вместе с `listen_event.playlist_id`). Записи пропавших файлов (`track.is_missing = 1`) остаются, но не показываются и не считаются; при возвращении файла они снова видны. Перестановка видимых записей не трогает места скрытых (`PlaylistOrder.reorder`).

### generated_playlist и generated_playlist_track
`generated_playlist(id, kind UNIQUE, day, gradient, created_at)`: сегодняшний набор одного вида (`GeneratedKind.key`), `day` это местный день (`LocalDate.toEpochDay`), `gradient` номер градиента. `generated_playlist_track(generated_id, track_id, position)` с PK (`generated_id`, `position`), FK с `ON DELETE CASCADE` на обе таблицы, индекс по `track_id`. Схема версии 17 (задача 2.5.7, миграция 16→17). Набор пересобирается при первом запуске в новый день (после сканирования): строка вида заменяется вместе с треками. Пустой набор сегодняшнего дня собирается снова. В резервную копию наборы не входят: их можно собрать заново. Колонка `period` (TEXT, NULL для обычных наборов, версия схемы 18, задача 2.5.9, миграция 17→18): `CalendarPeriod.key` сезонного набора («Most played» сезона или года, например `season:2026-autumn`, `year:2026`). Сезонный набор собирается каждый день, пока период идёт и виден на главной, ещё раз после конца периода, затем замораживается; набор другого периода того же вида заменяется. Колонки `cover_artist_id` и `cover_album_id` (INTEGER, NULL, без FK; версия схемы 20, задача 2.7.11, миграция 19→20): исполнитель, чьё фото, или альбом, чья обложка стоит на наборе (`GeneratedCovers` в `core:model`); считаются при сборке и держатся до следующей пересборки, оба NULL значит градиент (сезонные наборы всегда с градиентом). Фото читается из `artist.photo_uri` при показе, пропавшее фото возвращает градиент. Миграция ставит `day = 0` несезонным наборам, чтобы они пересобрались при первом запуске и сразу получили обложки. Колонка `saved_playlist_id` (INTEGER, NULL, без FK; версия схемы 21, задача 2.9.1, миграция 20→21): плейлист, сохранённый из набора кнопкой «Add». Запрос отдаёт его, только пока такой плейлист есть (id плейлистов не переиспользуются, `AUTOINCREMENT`); тогда кнопка показывает «Added», а повторное «Add» возвращает этот плейлист. Новый набор вида начинается без отметки.

### smart_playlist
| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| name | TEXT NOT NULL | Название |
| rules_json | TEXT NOT NULL | Правила (`SmartRulesJson`, версия формата `v`: группы условий с «all» / «any», сортировка, лимит) |
| created_at | INTEGER NOT NULL | |

Схема версии 16 (задача 2.5.6, миграция 15→16). Треки не хранятся: правила применяются при каждом показе к списку `TrackFacts` (присутствующие треки, исполнители, альбом, жанры, засчитанные прослушивания из `listen_event`). Нечитаемые правила дают пустой список. Таблица попадает в резервную копию (решение 4); при восстановлении плейлист с тем же названием и временем создания не добавляется второй раз.

### dismissed_duplicate
`dismissed_duplicate(group_key PK, dismissed_at)`: группа, которую пользователь назвал «Not duplicates» (задача 2.7.10, схема 19, миграция 18→19). `group_key` это отсортированные id треков группы через запятую; группа с другим составом снова показывается. Входит в резервную копию (формат 4, `dismissedDuplicates`): треки группы опознаются по названию, тегам исполнителя и длине, каждый берёт ближайший по длине незанятый трек; группа восстанавливается, только если нашлись все её треки. При удалении копии с экрана дубликатов её прослушивания и места в плейлистах переходят к оставшейся копии с наибольшим числом прослушиваний, избранное переходит, оценка переходит, если у оставшейся её нет.

### track_loudness и track_loudness_failed
Громкость, измеренная приложением по EBU R128 (версия схемы 24, миграция 23→24, задача 2.10.2, `docs/decisions/020-measured-replaygain.md`). Кэш, как волна: в резервную копию не входит, в файл и в `track.rg_*` не пишется.
`track_loudness(track_id PK, integrated_lufs REAL, sample_peak REAL, histogram BLOB, file_size, date_modified, analyzer_version, measured_at)`, FK на `track` с `ON DELETE CASCADE`; `histogram` это гистограмма громкости блоков (`LoudnessHistogram.encode`), из неё считается альбомная громкость, отдельно не хранится. `track_loudness_failed(track_id PK, file_size, date_modified, analyzer_version)`: файл не декодировался или не дал громкости (тишина, короче 400 мс). Строка действует, пока `file_size` и `date_modified` равны значениям в `track`, а `analyzer_version` равна текущей (`Loudness.ANALYZER_VERSION`); устаревшие строки не читаются и переписываются следующим измерением.

### artist_compound
Составные имена: исполнители, в псевдониме которых есть запятая («Tyler, The Creator»). Используются при разборе тега (раздел 4 в `ARCHITECTURE.md`).

| Поле | Тип | Описание |
|---|---|---|
| id | INTEGER PK | |
| display_name | TEXT NOT NULL | Как имя должно читаться, например `Tyler, The Creator` |
| match_key | TEXT NOT NULL UNIQUE | Нормализованные фрагменты по порядку, соединённые `|`, например `tyler|the creator` |
| builtin_id | TEXT UNIQUE | Стабильный идентификатор записи встроенного списка, NULL у пользовательских |
| enabled | INTEGER NOT NULL DEFAULT 1 | Для встроенных вместо удаления: 0 = пользователь отключил |
| created_at | INTEGER NOT NULL | |

Схема версии 5 (задача 0.4.6, миграция 4→5). Пользовательские записи удаляются физически, встроенные отключаются. При обновлении приложения встроенные записи добавляются по `builtin_id`, существующие строки и их `enabled` не трогаются.

Разделители не настраиваются: фиксированы `;` и `,`.

### Заготовки на следующие версии
- `playback_queue_item(position, track_id)` и таблица состояния позиции (версия 0.2, либо DataStore).

## Основные запросы (ориентиры для DAO)

- Все треки исполнителя: `track_artist` JOIN `track` по `artist_id`.
- Топ исполнителей за период: `listen_event` (counted = 1) JOIN `track_artist` по `track_id`, группировка по `artist_id`. Для событий без `track_id` используется `artists_snapshot`.
- Карта активности по часам и дням недели: группировка `started_at` с учётом часового пояса пользователя.
- Дубликаты (2.7.10): кандидаты это присутствующие треки с общим `title_key` (`DuplicateDao`), группировка по (`title_key`, набор `artist_id`) и длительности в пределах 2 с от самой короткой в группе (`Duplicates` в `core:model`; допуск вместо округления, решение ассистента); отклонённые группы исключаются по ключу.
- Последние альбомы для «Continue listening» (0.6.5, с 1.1.5 со временем): `listen_event` JOIN `track` по `track_id`, `album_id IS NOT NULL`, `playlist_id IS NULL` (прослушивания из плейлиста альбом не поднимают), группировка по `album_id`, `MAX(started_at)`, сортировка по нему по убыванию, `LIMIT 5`.
- Плейлисты со счётчиком и первым треком (1.1.5): подзапросы к `playlist_track` JOIN `track` с `is_missing = 0`, порядок по `position`, затем `id`.
- Разделы карточки исполнителя (0.4.11): альбомы исполнителя из `album_artist` и `track_artist`, `LEFT JOIN track` по `album_id` (только `is_missing = 0`, все треки альбома, не только его), `MAX(track_total)`, `MAX(disc_total)`, `MAX(disc_number)`, группировка по `album.id`.
- Поиск (1.2.4): все старые написания исполнителей `artist_alias` (`LibraryDao.observeAliases`); остальное поиск берёт из тех же списков, что экраны, и сравнивает в памяти (`ARCHITECTURE.md`, раздел 9).
- Фото исполнителей альбома (0.4.8): `album_artist` JOIN `artist` по `artist_id`, порядок по `position`, поле `artist.photo_uri`.

## Правила миграций

1. Каждая новая версия схемы это новый номер и файл миграции.
2. Для каждой миграции есть тест на `MigrationTestHelper`.
3. Таблицы, которые невозможно восстановить сканированием (`artist_alias`, `artist_compound`, `listen_event`, `playlist*`), не пересоздаются при деструктивных миграциях.
4. Кэш-таблицы (`track`, `album`, `artist` без алиасов) допустимо пересоздавать, но только с последующим повторным сканированием и сохранением пользовательских данных.
