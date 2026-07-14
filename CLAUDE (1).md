# CLAUDE.md — Rodzinny Inbox (Android)

Ten plik jest przewodnikiem dla agenta kodującego (Claude Code). Specyfikacja produktowa i fazowanie: `rodzinny-inbox-architektura-i-instrukcja.md` (w tym samym repo). Ten dokument opisuje **jak** budować, znane pułapki platformy Android i decyzje, których nie wolno po cichu zmieniać.

---

## 0. Zasady pracy agenta

1. **Buduj fazami (1→4) zgodnie ze specyfikacją.** Nie implementuj niczego z przyszłych faz "przy okazji". Każda faza kończy się kompilującym się, instalowalnym APK i przejściem checklisty z sekcji 10.
2. **Nie over-engineeruj.** Jeden moduł Gradle. Manualne DI (obiekt `AppContainer` w klasie `Application`) zamiast Hilt/Koin — mniej problemów z KSP/wersjami, a aplikacja jest mała. Bez Clean Architecture w pełnym wydaniu: UI (Compose + ViewModel) → Repository → Room/API wystarczy.
3. **Wersje zależności bierz z aktualnych stabilnych** (szablon Android Studio / Maven Central), nie z pamięci treningowej. Użyj Gradle version catalog (`libs.versions.toml`). Kotlin 2.x, Compose BOM, `minSdk = 26`, `targetSdk` = najnowsze stabilne API.
4. **Użytkownik jest nietechniczny** (product owner, nie programista). Komunikuj się opisując zachowanie, nie implementację. Gdy potrzebujesz decyzji — dawaj opcje A/B z konsekwencjami po polsku.
5. **Język UI: polski.** Wszystkie stringi w `strings.xml` od pierwszego commita (żadnych hardcodów w composables).
6. **Po każdej fazie:** `./gradlew assembleDebug` musi przejść bez błędów; uruchom też `lint` i napraw errory (warningi mogą zostać).
7. **Commituj małymi krokami** z opisowymi komunikatami — użytkownik będzie się cofał po historii, gdy coś się zepsuje.

---

## 1. Stack — decyzje zamknięte

| Obszar | Decyzja | Nie zmieniaj na |
|---|---|---|
| Język / UI | Kotlin + Jetpack Compose (Material 3) | XML views, Flutter, RN |
| Architektura | MVVM, `StateFlow`, jednomodułowa | multi-module, Clean full |
| Baza | Room | Realm, SQLDelight, raw SQLite |
| Nawigacja | Navigation Compose | fragmenty |
| Zadania w tle | WorkManager (zwykłe powiadomienia), AlarmManager (alarmy nadrzędne) | Firebase, JobScheduler wprost |
| HTTP | OkHttp + kotlinx.serialization (bez Retrofita — jeden endpoint) | — |
| OCR | ML Kit Text Recognition v2 (on-device, `latin`) | Cloud Vision |
| STT | Android `SpeechRecognizer` | biblioteki chmurowe |
| DI | manualne (`AppContainer`) | Hilt/Koin |
| Klucz API | Android Keystore + DataStore (patrz Challenge #5) | plaintext SharedPreferences |

Struktura pakietów:

```
pl.rodzinnyinbox/
├── data/          # Room: entities, DAO, database, migrations; ApiKeyStore
├── domain/        # modele domenowe, IngestionPipeline, ReminderScheduler
├── llm/           # ClaudeClient, prompt, parser JSON, model odpowiedzi
├── ingestion/     # ShareReceiverActivity, OcrProcessor, SpeechCapture
├── notifications/ # kanały, WorkManager workers, AlarmReceiver, BootReceiver
├── ui/            # ekrany Compose + ViewModels (inbox, confirm, notes, settings)
└── App.kt         # Application + AppContainer
```

---

## 2. Challenge #1 — Alarmy nadrzędne (najtrudniejsza część projektu)

To jest funkcja, dla której aplikacja w ogóle powstaje. Musi działać, gdy: ekran zgaszony, Doze mode, aplikacja ubita, po restarcie telefonu. Pułapki:

**a) Macierz uprawnień zależna od wersji Androida — obsłuż wszystkie:**
- API 31–32 (Android 12): exact alarmy wymagają `SCHEDULE_EXACT_ALARM` w manifeście; sprawdzaj `alarmManager.canScheduleExactAlarms()` w runtime; gdy false — kieruj usera intentem `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` do ustawień.
- API 33+ (Android 13): dodatkowo runtime permission `POST_NOTIFICATIONS` — bez niej ŻADNE powiadomienie się nie pokaże. Poproś przy pierwszym uruchomieniu z wyjaśnieniem po polsku.
- API 34+ (Android 14): `USE_FULL_SCREEN_INTENT` nie jest już domyślnie przyznawane wszystkim aplikacjom. Sprawdzaj `notificationManager.canUseFullScreenIntent()`; gdy false — kieruj do `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`. Fallback gdy user odmówi: powiadomienie heads-up z max priority + dźwięk alarmowy w pętli.
- **Zweryfikuj powyższe z aktualną dokumentacją** (developer.android.com, "Schedule exact alarms" + "Full-screen intents") — restrykcje zaostrzają się co wersję i szczegóły mogły się zmienić od treningu.
- Używaj `AlarmManager.setAlarmClock()` (nie `setExact`) — jest traktowany jako alarm widoczny dla użytkownika i ma najsilniejsze gwarancje w Doze.

**b) Zbuduj ekran "Diagnostyka alarmów" w Ustawieniach** (to wymaganie, nie sugestia): lista checków z ikonami ✓/✗ — POST_NOTIFICATIONS, exact alarms, full-screen intent, optymalizacja baterii (`isIgnoringBatteryOptimizations`), każdy z przyciskiem prowadzącym do właściwego ekranu ustawień systemowych + przycisk "Alarm testowy za 1 minutę". Bez tego nietechniczny użytkownik nie zdiagnozuje, czemu alarm nie przyszedł.

**c) Alarmy nie przeżywają rebootu.** `BootReceiver` na `ACTION_BOOT_COMPLETED` (+ `ACTION_MY_PACKAGE_REPLACED` po aktualizacji aplikacji) → przeczytaj z Room wszystkie otwarte zadania z `reminderLevel != BRAK` i `dueAt` w przyszłości → zarejestruj ponownie. Pamiętaj o `RECEIVE_BOOT_COMPLETED` w manifeście.

**d) Pełnoekranowy alarm:** notyfikacja z `fullScreenIntent` → dedykowana Activity (`showWhenLocked`, `turnScreenOn`), dźwięk przez `MediaPlayer` ze strumienia `STREAM_ALARM` (nie notification stream — ten bywa wyciszony), wibracja w pętli, dwa duże przyciski: **Zrobione** / **Drzemka** (30 min / 2 h / jutro 9:00). Drzemka = przelicz i zarejestruj nowy alarm. Kanał notyfikacji: `IMPORTANCE_HIGH`, osobny od standardowych przypomnień, z własnym dźwiękiem.

**e) PendingIntent:** unikalny `requestCode` per zadanie (hash UUID), flagi `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE` (immutable jest wymagane od API 31 — częsty crash u agentów).

**f) Nie testuj alarmów na emulatorze jako źródle prawdy** — emulator nie odtwarza polityk Doze i OEM. Ostateczny test: fizyczny telefon, ekran zgaszony, 10+ minut oczekiwania.

---

## 3. Challenge #2 — Share Sheet (przyjmowanie treści z innych aplikacji)

- Osobna, lekka `ShareReceiverActivity` z `intent-filter` na `ACTION_SEND` (`text/plain`, `image/*`) i `ACTION_SEND_MULTIPLE` (`image/*`). Theme przezroczysty lub od razu ekran przetwarzania.
- Obrazy przychodzą jako `content://` URI. Czytaj **natychmiast** w `onCreate` (uprawnienie do URI jest ulotne — nie przekazuj URI do workerów w tle, tylko skopiuj bitmapę/plik do cache aplikacji od razu).
- `EXTRA_TEXT` bywa null przy `ACTION_SEND` typu image — a screenshot z Messengera to najczęstszy przypadek użycia. Obsłuż: sam obraz, sam tekst, obraz+tekst.
- `launchMode="singleTask"` może zjadać intenty przy ponownym udostępnieniu — obsłuż `onNewIntent` albo daj `ShareReceiverActivity` własne, domyślne launchMode i zamykaj ją po przekazaniu danych do pipeline'u.
- Duże bitmapy (screenshoty z telefonów 3–4K): przeskaluj do maks. ~2048 px dłuższego boku przed ML Kit — inaczej OOM na słabszych urządzeniach.

---

## 4. Challenge #3 — SpeechRecognizer (głos, Faza 3)

Największa pułapka: **`SpeechRecognizer` nie ma prawdziwego trybu ciągłego.** Kończy sesję po ~kilku sekundach ciszy i tego zachowania nie da się wiarygodnie wydłużyć parametrami (`EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS` jest ignorowany przez większość implementacji).

Strategia: **pętla restartów.** UI trzyma stan "nagrywanie aktywne"; po `onResults` doklejasz tekst do bufora transkrypcji i natychmiast startujesz nową sesję rozpoznawania, aż user kliknie Stop. Pokazuj `EXTRA_PARTIAL_RESULTS` na żywo — user musi widzieć, że aplikacja słyszy.

Pozostałe pułapki:
- `ERROR_NO_MATCH` i `ERROR_SPEECH_TIMEOUT` to normalne zdarzenia w pętli (chwila ciszy), nie błędy — restartuj sesję cicho, nie pokazuj toastów.
- Język: `EXTRA_LANGUAGE = "pl-PL"` + `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`. Sprawdź `SpeechRecognizer.isRecognitionAvailable()`; na urządzeniach bez usług Google pokaż komunikat i fallback: pole tekstowe.
- `RECORD_AUDIO` — runtime permission z obsługą trwałej odmowy (kieruj do ustawień).
- Restart pętli tworzy krótkie martwe okna (~0,5 s) — zaakceptowane; ekran potwierdzenia i tak jest human-in-the-loop.
- Nie zapisuj audio. Tylko transkrypcja (do `rawSource`).

---

## 5. Challenge #4 — Claude API z urządzenia

**a) Klucz API.** `androidx.security.security-crypto` (EncryptedSharedPreferences) jest **deprecated** — nie używaj. Zaimplementuj mały `ApiKeyStore`: klucz AES w Android Keystore, szyfrogram w DataStore Preferences. Klucz wpisywany przez usera w Ustawieniach (pole z maskowaniem + przycisk "Testuj połączenie" wykonujący tanie wywołanie). Nigdy nie loguj klucza ani pełnych response'ów w release.

**b) Endpoint.** `POST https://api.anthropic.com/v1/messages`, nagłówki `x-api-key`, `anthropic-version`, `content-type: application/json`. Model: najtańszy aktualny Haiku — **sprawdź aktualny identyfikator modelu w docs.anthropic.com** zamiast brać z pamięci; trzymaj go w jednej stałej + pozwól nadpisać w Ustawieniach (pole "model", z domyślną wartością). `max_tokens: 1024`, `temperature: 0`. Bez streamingu.

**c) Prompt i kontrakt JSON.** System prompt (przechowuj w kodzie, po polsku):

```
Jesteś parserem zadań domowych. Z podanego tekstu (wiadomość, transkrypcja
rozmowy) wyodrębnij zadania. Zwróć WYŁĄCZNIE poprawny JSON, bez markdown,
bez komentarzy, w formacie:
{"tasks":[{"title":"...","details":"..."|null,
"category":"ZAKUPY|SPRZATANIE|DOM|DZIECKO|MALZENSTWO|INNE",
"priority":"PILNE|NORMALNE|KIEDYS",
"suggestedDue":"YYYY-MM-DDTHH:mm"|null}]}
Zasady: tytuł w bezokoliczniku, krótko. Jeśli tekst zawiera datę/godzinę
względną ("jutro", "po pracy"), przelicz względem: {NOW_ISO} (strefa
Europe/Warsaw). Jeśli brak zadań, zwróć {"tasks":[]}.
```

Wstrzykuj bieżącą datę/czas jako `{NOW_ISO}` — bez tego "jutro" będzie halucynowane.

**d) Parser defensywny.** LLM potrafi mimo instrukcji owinąć odpowiedź w ` ```json `. Parser: (1) wytnij fences jeśli są, (2) `kotlinx.serialization` z `ignoreUnknownKeys`, (3) nieznana wartość enuma → `INNE`/`NORMALNE`, (4) niepoprawna data → null, (5) całkowity fail parsowania → utwórz jedno zadanie z surowym tekstem jako tytułem i kategorią `INNE`, oznaczone flagą "wymaga edycji". **Nigdy nie gub treści użytkownika z powodu błędu parsera.**

**e) Sieć i offline.** Timeout 30 s, 1 retry z backoffem na 5xx/timeout, brak retry na 4xx (401 → komunikat "sprawdź klucz API w Ustawieniach"). Brak sieci / błąd → zapisz wpis w Room ze statusem `NIEPRZETWORZONE` z surowym tekstem; `WorkManager` z constraintem `NetworkType.CONNECTED` dociąga przetwarzanie później; w Inboxie takie wpisy widoczne z badge "do przetworzenia" i ręcznym "przetwórz teraz".

**f) Testy jednostkowe parsera są obowiązkowe:** poprawny JSON, JSON w fences, zły enum, zła data, pusty `tasks`, kompletny śmieć. To jedyne miejsce projektu, gdzie testy są twardym wymaganiem.

---

## 6. Challenge #5 — ML Kit OCR

- Zależność: `text-recognition` (bundled, latin) — model w APK (+~4 MB), działa offline od pierwszego uruchomienia. Wersja unbundled (Play Services) bywa niedostępna zaraz po instalacji — użyj bundled.
- Polskie znaki diakrytyczne: recognizer latin je obsługuje, ale bywa nierówny — to nie problem, bo tekst i tak idzie do LLM, który domyśli się z kontekstu ("mlko bez laktzy" → "mleko bez laktozy"). Dodaj do system promptu zdanie: "Tekst może pochodzić z OCR i zawierać literówki — interpretuj po sensie."
- Zbieraj tekst z `Text.textBlocks` w kolejności pionowej (sortuj po `boundingBox.top`) — domyślna kolejność bloków potrafi mieszać kolumny w zrzutach czatu.
- OCR odpalaj poza main thread (ML Kit jest async, ale dekodowanie bitmapy już nie).

---

## 7. Challenge #6 — Room i dane

- Enumy trzymaj jako `String` (TypeConverter) — bezpieczniejsze przy ewolucji niż ordinals.
- `exportSchema = true` + katalog schematów w repo **od pierwszej wersji bazy**. Faza 2/3/4 dodają kolumny/tabele → pisz `Migration`, nigdy `fallbackToDestructiveMigration` (user straci zadania = utrata zaufania do aplikacji, a to jej jedyny kapitał).
- Wszystkie query jako `Flow<...>` → UI reaguje na zmiany bez ręcznego odświeżania (zadanie dodane przez Share Sheet ma się pojawić w otwartym Inboxie natychmiast).
- Timestampy: `Instant` (epoch millis) w bazie; formatowanie i "jutro/dziś" w warstwie UI wg `Europe/Warsaw`. Uważaj na zmianę czasu letni/zimowy przy przeliczaniu `suggestedDue` — użyj `java.time` z `ZoneId`, nie ręcznej arytmetyki na millis (wymaga core library desugaring przy minSdk 26 — włącz).

---

## 8. Challenge #7 — cykl życia i śmierć procesu

- `ShareReceiverActivity` + pipeline LLM: proces może zostać ubity w trakcie wywołania API. Kolejność operacji: **najpierw zapis surowca do Room (status NIEPRZETWORZONE), potem wywołanie LLM, potem update statusu.** Wywołanie sieciowe rób w `WorkManager` (expedited) albo minimum w `viewModelScope` z natychmiastowym wcześniejszym zapisem surowca. Zasada: treść od żony nigdy nie ginie, nawet jeśli parsing padnie.
- Ekran potwierdzenia: stan edycji trzymaj w `SavedStateHandle` — rotacja/ubicie nie może wyczyścić poprawek usera.
- Nagrywanie głosu: bufor transkrypcji odporny na rotację (ViewModel), a przy ubiciu procesu — zaakceptowana strata bieżącej sesji (udokumentuj w kodzie, nie kombinuj z foreground service w Fazie 3; jeśli w praktyce będzie to bolało, foreground service typu `microphone` to znany upgrade path).

---

## 9. Pułapki różne (szybka lista)

- `FLAG_IMMUTABLE` we wszystkich PendingIntent (API 31+ crash bez tego).
- Powiadomienia: twórz kanały w `Application.onCreate`, idempotentnie; usera odsyłaj do ustawień kanału, nie próbuj zmieniać dźwięku kanału z kodu po utworzeniu (Android to ignoruje).
- Compose: klucze w `LazyColumn` (`key = { it.id }`) — bez tego animacje odhaczania zadań będą skakać.
- `targetSdk` najnowsze + przejrzyj behavior changes dla tej wersji w docs (foreground service types, restrykcje intentów) — trening agenta może nie znać najnowszego API.
- Locale: aplikacja tylko PL, ale nie zakładaj locale urządzenia — formatowanie dat jawnie `Locale("pl")`.
- ProGuard/R8 w release: reguły keep dla kotlinx.serialization (inaczej parser JSON cicho zwraca puste obiekty). W debug problem nie wystąpi — łatwo przegapić.
- Nie dodawaj analityki, crashlytics ani żadnego SDK telemetrycznego. Local-first znaczy local-first.

---

## 10. Definition of Done per faza (checklisty manualne)

**Faza 1:**
- [ ] Dodanie zadania ręcznie ≤ 4 tapy od otwarcia aplikacji
- [ ] Lista grupuje po kategorii, sortuje po priorytecie, odhaczanie działa z otwartej listy
- [ ] Powiadomienie standardowe przychodzi o czasie przy zgaszonym ekranie
- [ ] Alarm nadrzędny: pełny ekran + dźwięk przy zgaszonym ekranie i włączonym trybie "Nie przeszkadzać" (po przyznaniu uprawnień); Drzemka przestawia alarm
- [ ] Alarm przeżywa restart telefonu
- [ ] Ekran Diagnostyki pokazuje stan wszystkich uprawnień z działającymi przyciskami
- [ ] Obrót ekranu nie gubi żadnego stanu

**Faza 2:**
- [ ] Udostępnienie tekstu z SMS → ekran potwierdzenia z zadaniami ≤ 10 s
- [ ] Udostępnienie screenshota z Messengera → jw.
- [ ] Tryb samodzielny: wklejenie tekstu w aplikacji działa tym samym pipeline'em
- [ ] Wyłączony internet → wpis NIEPRZETWORZONE, przetwarza się po powrocie sieci
- [ ] Błędny klucz API → czytelny polski komunikat, treść nie ginie
- [ ] Testy jednostkowe parsera JSON przechodzą (min. 6 przypadków z sekcji 5f)

**Faza 3:**
- [ ] Nagrywanie 60+ s ciągłej wypowiedzi (pętla restartów niewidoczna dla usera poza mikroprzerwami)
- [ ] Partial results widoczne na żywo
- [ ] Odmowa RECORD_AUDIO → czytelny fallback tekstowy

**Faza 4:**
- [ ] Notatki: CRUD + kategorie
- [ ] Eksport JSON przez Share Sheet, import odtwarza dane 1:1 na czystej instalacji
- [ ] Podsumowanie tygodniowe przychodzi w niedzielę 20:00

---

## 11. Czego NIE robić

- Nie dodawaj logowania, kont, synchronizacji, Firebase — poza zakresem v1.
- Nie zmieniaj kontraktu JSON z LLM bez aktualizacji parsera, testów i tego pliku.
- Nie używaj `fallbackToDestructiveMigration`.
- Nie chowaj błędów: każdy fail ma widoczny, polski komunikat z akcją naprawczą.
- Nie proponuj użytkownikowi refaktorów architektury — jeśli widzisz istotny problem, opisz go po polsku jako ryzyko z opcjami, decyzję podejmuje on.
