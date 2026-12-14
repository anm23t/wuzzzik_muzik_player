# WUZZZIK 2.10

**English** | [Русский](#wuzzzik-210-на-русском)

ReplayGain without tags: the app measures the loudness of your files itself. Plus five new font pairs and three
fixes. One file: the APK to install (Android 8.0 or newer).

**New**
- **Loudness without tags.** A file without ReplayGain tags is measured by the app (EBU R128, the basis of
  ReplayGain 2.0) and levelled like a tagged one. A track is measured the first time it plays and levelled from its
  next start, so the volume never jumps in the middle of a song. Albums get an album gain once all their tracks are
  measured; in Auto mode an album played in order keeps its own loud and quiet tracks.
- **Measure library loudness.** Settings → ReplayGain measures every file without tags at once, only while the
  phone is charging, with a notification while it runs. Tap the row again to stop; the tracks measured so far stay
  measured. The values stay in the app's database and are never written into your files.
- **Five font pairs:** Neo (Onest), Elegant (Cormorant Garamond and Literata), Poster (Oswald and Onest), Heavy (Dela
  Gothic One and Golos Text) and Soft (Comfortaa). Settings → Fonts.

**Fixed**
- Non-stop added nothing when it was turned on during the last track of a long queue, such as the daily mix.
- Tags and lyrics could not be saved into some MP3 files (ID3v2.3) with a date like 2023/11/10. The date is now
  kept as 2023-11-10, the form that format can hold.
- The "Tags not saved" dialog no longer runs under the system bars, and it names only the field that failed
  instead of listing every tag of the file.

## WUZZZIK 2.10 на русском

ReplayGain без тегов: приложение само измеряет громкость ваших файлов. А ещё пять новых пар шрифтов и три
исправления. Один файл: APK для установки (Android 8.0 и новее).

**Новое**
- **Громкость без тегов.** Файл без тегов ReplayGain приложение измеряет само (EBU R128, основа ReplayGain 2.0) и
  выравнивает так же, как файл с тегами. Трек измеряется при первом прослушивании и выравнивается со следующего
  запуска, поэтому громкость не прыгает посреди песни. Альбом получает общую громкость, когда измерены все его
  треки; в режиме «Авто» альбом, играющий по порядку, сохраняет свои громкие и тихие треки.
- **Измерить громкость библиотеки.** В Настройки → ReplayGain можно измерить все файлы без тегов сразу: только на
  зарядке, с уведомлением на время работы. Повторное нажатие на строку останавливает измерение, уже измеренное
  остаётся. Значения хранятся в базе приложения и никогда не записываются в ваши файлы.
- **Пять пар шрифтов:** Neo (Onest), Elegant (Cormorant Garamond и Literata), Poster (Oswald и Onest), Heavy (Dela
  Gothic One и Golos Text) и Soft (Comfortaa). Настройки → Шрифты.

**Исправлено**
- Non-stop ничего не добавлял, если его включали во время последнего трека длинной очереди, например микса дня.
- В некоторые MP3 (ID3v2.3) с датой вида 2023/11/10 не сохранялись теги и тексты. Теперь дата сохраняется как
  2023-11-10, в том виде, который этот формат умеет хранить.
- Окно «Теги не сохранены» больше не уходит под системные панели и называет только поле, которое не сохранилось,
  а не все теги файла.
