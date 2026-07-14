# „Rodzinny Inbox" — architektura aplikacji Android + instrukcja realizacji

Wersja: 1.0 · Data: 2026-07-03 · Autor koncepcji: Hubert

---

## 1. Problem i zasada projektowa

**Problem:** zadania od żony przychodzą wieloma kanałami (rozmowa, SMS, Messenger), w losowych momentach, często gdy jesteś zajęty czymś innym. Każde dotychczasowe narzędzie (listy, karteczki) wymagało ręcznego przepisania — i ten krok był punktem, w którym system się rozpadał.

**Zasada nadrzędna (Design Principle #1):**

> Od bodźca do zadania w systemie: maksymalnie 10 sekund, zero przepisywania ręcznego.

Wszystkie decyzje architektoniczne poniżej wynikają z tej zasady. Druga zasada: **jeden inbox** — wszystko wpada do jednego miejsca, kategoryzacja dzieje się automatycznie (LLM), a nie przez Ciebie w momencie dodawania.

**Miernik sukcesu (po 30 dniach używania):**
- ≥ 80% próśb żony trafia do aplikacji w dniu, w którym padły
- liczba „musiałam ci przypominać" spada w odczuciu żony (zapytaj ją wprost po miesiącu — to jest Twój jedyny prawdziwy KPI)

---

## 2. Zakres funkcjonalny (co aplikacja robi)

| # | Funkcja | Opis |
|---|---------|------|
| F1 | Wrzutka z udostępniania | Screenshot lub zaznaczony tekst z SMS/Messengera udostępniasz do aplikacji przez systemowe „Udostępnij" (Share Sheet). Aplikacja sama wyciąga z tego zadania. |
| F2 | Nagrywanie głosu | Przycisk „Nagraj" — żona mówi, aplikacja zamienia mowę na tekst i rozbija na zadania. |
| F3 | Notatki i pomysły | Osobny moduł na notatki: pomysły na prezenty, obserwacje o dziecku, rzeczy do omówienia, plany rodzinne. |
| F4 | Powiadomienia dwupoziomowe | Standardowe (pasek powiadomień) oraz „nadrzędne" — pełnoekranowy alarm jak budzik, którego nie da się przeoczyć. |
| F5 | Kategorie i priorytety | Automatyczne grupowanie: Zakupy / Sprzątanie / Dom / Dziecko / Małżeństwo / Inne. Priorytety: pilne / normalne / kiedyś. |

---

## 3. Kluczowe decyzje architektoniczne

### 3.1 Natywna aplikacja Android (Kotlin + Jetpack Compose), nie PWA i nie no-code

Tok rozumowania:
- **Alarm „nadrzędny" (F4)** wymaga `AlarmManager.setAlarmClock()` i pełnoekranowego powiadomienia (full-screen intent). PWA i większość platform no-code tego nie potrafi — powiadomienia webowe Android może dowolnie opóźnić lub zdusić.
- **Share Sheet (F1)** — przyjmowanie screenshota/tekstu z innych aplikacji to natywny mechanizm intentów Androida.
- **Rozpoznawanie mowy (F2)** — natywny `SpeechRecognizer` działa na urządzeniu, za darmo, bez wysyłania audio do chmury.

Steelman przeciwko budowaniu w ogóle: Todoist + Google Assistant + share sheet pokrywa ~70% tych potrzeb za 0 zł i 0 godzin pracy. Czego nie pokrywa: alarmu nadrzędnego, automatycznej kategoryzacji przez LLM z screenshota oraz modułu notatek rodzinnych w jednym miejscu. Jeśli po przeczytaniu tego dokumentu uznasz, że 70% wystarczy — nie buduj. Jeśli budujesz, traktuj to też jako projekt portfolio (AI-assisted development end-to-end — to się spina z Twoim pozycjonowaniem).

### 3.2 Local-first, bez backendu

- Wszystkie dane (zadania, notatki, nagrania) żyją w lokalnej bazie **Room (SQLite)** na telefonie.
- **Zero własnego serwera** = zero kosztów utrzymania, zero logowania, zero RODO-bólu, dane rodzinne nie leżą w czyjejś chmurze.
- Jedyny ruch sieciowy: wywołanie API Claude do parsowania tekstu na zadania (patrz 3.3).
- Backup: eksport/import pliku JSON (Faza 4) — wystarczy na start.

Konsekwencja do zaakceptowania: brak synchronizacji między urządzeniami i brak dostępu żony do listy. W wersji 1 to świadomy trade-off — aplikacja jest *Twoją* protezą pamięci, nie wspólnym narzędziem. Współdzielenie to naturalna wersja 2, ale wymaga backendu (Firebase) i podwaja złożoność — nie zaczynaj od tego.

### 3.3 Warstwa inteligencji: OCR lokalnie, strukturyzacja przez Claude API

Przepływ dla screenshota:

1. **ML Kit Text Recognition** (Google, działa w 100% na urządzeniu, za darmo) wyciąga surowy tekst ze screenshota. Obraz nie opuszcza telefonu.
2. Surowy tekst leci do **Claude API (model Haiku)** z promptem: „rozbij na zadania, przypisz kategorię i priorytet, zwróć JSON".
3. Aplikacja parsuje JSON i pokazuje Ci **ekran potwierdzenia** (możesz poprawić przed zapisem — LLM się myli i musi być human-in-the-loop, znasz to z evali).

Dla głosu identycznie, tylko krok 1 to `SpeechRecognizer` zamiast OCR. Dla wklejonego tekstu — od razu krok 2.

Koszt: Haiku przy takim wolumenie (kilka–kilkanaście wywołań dziennie, krótkie teksty) to realnie **poniżej 1–2 USD miesięcznie**. Klucz API trzymasz w zaszyfrowanym `EncryptedSharedPreferences`, wpisywany raz w ustawieniach aplikacji.

Fallback offline: jeśli brak sieci, zadanie zapisuje się jako „nieprzetworzone" z surowym tekstem i przetwarza przy najbliższej okazji. Nigdy nie blokuj zapisu brakiem internetu — to łamałoby zasadę #1.

### 3.4 Powiadomienia dwupoziomowe

| Poziom | Mechanizm | Zachowanie |
|--------|-----------|------------|
| Standardowe | `WorkManager` + kanał powiadomień o normalnym priorytecie | Zwykłe powiadomienie na pasku, o ustawionej godzinie |
| Nadrzędne („budzik") | `AlarmManager.setAlarmClock()` + full-screen intent + dedykowany kanał z dźwiękiem alarmu | Pełny ekran, dźwięk, wibracja — działa nawet w Doze mode i przy wyciszeniu (opcjonalne ominięcie DND za zgodą użytkownika). Trzeba świadomie kliknąć „zrobione" albo „drzemka 30 min / 2 h / jutro". |

Uwaga praktyczna: uprawnienie `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (Android 12+) oraz wyłączenie optymalizacji baterii dla aplikacji — instrukcja w sekcji 7, krok 9. To najczęstsza przyczyna „powiadomienie nie przyszło" na Androidzie.

---

## 4. Architektura — widok komponentów

```
┌────────────────────────────────────────────────────────────┐
│                    WARSTWA UI (Jetpack Compose)             │
│                                                             │
│  Inbox / Lista   Ekran         Notatki    Ustawienia        │
│  zadań (grupy,   potwierdzenia (rodzina,  (klucz API,       │
│  kategorie,      po parsowaniu małżeństwo, kategorie,       │
│  priorytety)     LLM           pomysły)   dźwięk alarmu)    │
└──────────────────────────┬─────────────────────────────────┘
                           │ ViewModel (MVVM, StateFlow)
┌──────────────────────────┴─────────────────────────────────┐
│                    WARSTWA DOMENOWA                         │
│  TaskRepository · NoteRepository · ReminderScheduler        │
│  IngestionPipeline (tekst/obraz/audio → zadania)            │
└───────┬──────────────┬───────────────┬─────────────────────┘
        │              │               │
┌───────┴──────┐ ┌─────┴────────┐ ┌────┴──────────────────────┐
│ DANE (local) │ │ INTELIGENCJA │ │ SYSTEM ANDROID            │
│ Room (SQLite)│ │ ML Kit OCR   │ │ Share Sheet (intent-filter)│
│ Encrypted    │ │ (on-device)  │ │ SpeechRecognizer          │
│ SharedPrefs  │ │ Claude API   │ │ AlarmManager (budzik)     │
│ (klucz API)  │ │ (Haiku,JSON) │ │ WorkManager (zwykłe powiad.)│
└──────────────┘ └──────────────┘ │ NotificationManager       │
                                  └───────────────────────────┘
```

### Model danych (Room)

```
Task
├── id: UUID
├── title: String                  // "Kupić mleko bez laktozy"
├── details: String?               // dodatkowy kontekst
├── category: Enum                 // ZAKUPY | SPRZATANIE | DOM | DZIECKO | MALZENSTWO | INNE
├── priority: Enum                 // PILNE | NORMALNE | KIEDYS
├── source: Enum                   // GLOS | SCREENSHOT | TEKST | RECZNE
├── rawSource: String?             // oryginalny tekst/transkrypcja (audyt: "co żona naprawdę powiedziała")
├── dueAt: Timestamp?              // termin
├── reminderLevel: Enum            // BRAK | STANDARD | ALARM
├── status: Enum                   // OTWARTE | ZROBIONE | ODLOZONE
└── createdAt / completedAt

Note
├── id, title, body
├── category: Enum                 // MALZENSTWO | DZIECKO | RODZINA | POMYSLY
└── createdAt / updatedAt
```

Pole `rawSource` jest ważne z powodów małżeńskich, nie technicznych: gdy pojawi się spór „prosiłam o X, nie o Y", masz oryginał. Traktuj to jak log audytowy.

### Przepływ główny (screenshot z Messengera → alarm)

```
Messenger → [Udostępnij] → Rodzinny Inbox
  → ML Kit OCR (lokalnie) → tekst
  → Claude Haiku → JSON: [{title, category, priority, suggestedDue}]
  → Ekran potwierdzenia (edytujesz / akceptujesz, ustawiasz poziom przypomnienia)
  → zapis do Room → ReminderScheduler rejestruje AlarmManager/WorkManager
  → o 17:00: pełnoekranowy alarm "Odebrać dziecko z basenu"
  → [Zrobione] / [Drzemka]
```

---

## 5. Fazowanie — kolejność budowy

Świadomie pocięte tak, żeby **każda faza była samodzielnie używalna**. Nie zaczynaj Fazy 2, dopóki nie używasz Fazy 1 na co dzień.

| Faza | Zakres | Efekt | Szacunek (AI-assisted, wieczorami) |
|------|--------|-------|-------------------------------------|
| **1 — Szkielet** | Lista zadań, ręczne dodawanie, kategorie, priorytety, oba typy powiadomień, Room | Działający, instalowany na Twoim telefonie menedżer zadań z alarmem-budzikiem | 1 weekend |
| **2 — Wrzutki** | Share Sheet (tekst + obraz), ML Kit OCR, integracja Claude API, ekran potwierdzenia | Screenshot z Messengera zamienia się w skategoryzowane zadania | 3–5 wieczorów |
| **3 — Głos** | Nagrywanie, SpeechRecognizer, ten sam pipeline LLM | „Żona mówi → lista się aktualizuje" | 2–3 wieczory |
| **4 — Rodzina** | Moduł notatek, eksport/import JSON, dopieszczenie UI | Pełny zakres z briefu | 2–3 wieczory |

Antywzorzec, przed którym się chronisz tym podziałem: budowanie Fazy 2–4 „na sucho" przez miesiąc bez używania czegokolwiek. Faza 1 na telefonie po pierwszym weekendzie = pętla zwrotna z prawdziwego życia od razu.

---

## 6. Czego potrzebujesz (przygotowanie)

1. **Komputer** — Windows/Mac/Linux, min. 16 GB RAM (Android Studio jest żarłoczny; 8 GB da radę, ale będzie boleć).
2. **Telefon z Androidem** + kabel USB.
3. **Android Studio** — darmowe, oficjalne środowisko: `developer.android.com/studio`.
4. **Claude Code** (albo inny agent kodujący) — to on będzie pisał kod; Ty jesteś PM-em tego projektu, co jest rolą, którą znasz.
5. **Klucz API Anthropic** — konto na `console.anthropic.com`, doładowanie 5 USD wystarczy na miesiące.
6. Konto Google Play **nie jest potrzebne** — instalujesz aplikację bezpośrednio z komputera na swój telefon (tzw. sideload przez USB). Publikacja w sklepie to opcja na przyszłość, nie warunek.

---

## 7. Instrukcja krok po kroku (dla osoby nietechnicznej)

Model pracy: **Ty nie piszesz kodu**. Formułujesz wymagania (umiesz to zawodowo), agent AI pisze kod, Ty testujesz na telefonie i zgłaszasz poprawki. Dokładnie tak, jak praca z zespołem deweloperskim — tylko zespół odpowiada w sekundy.

### Krok 1 — Zainstaluj Android Studio
Pobierz z `developer.android.com/studio`, instaluj z ustawieniami domyślnymi („Next, Next, Finish"). Przy pierwszym uruchomieniu kreator dociągnie SDK — zgódź się na wszystko domyślne. Trwa to 20–40 minut, w tym czasie zrób krok 2 i 3.

### Krok 2 — Przygotuj telefon (tryb deweloperski)
1. Ustawienia → Informacje o telefonie → znajdź „Numer kompilacji" i **stuknij 7 razy** — pojawi się komunikat „Jesteś programistą".
2. Ustawienia → System → Opcje programistyczne → włącz **„Debugowanie USB"**.
3. Podłącz telefon kablem do komputera; gdy telefon zapyta „Zezwolić na debugowanie USB?", zaznacz „zawsze" i potwierdź.

### Krok 3 — Załóż klucz API
1. Wejdź na `console.anthropic.com`, załóż konto, doładuj 5 USD.
2. Sekcja „API Keys" → utwórz klucz → skopiuj do menedżera haseł. Będzie wpisywany raz, w ustawieniach gotowej aplikacji.

### Krok 4 — Zainstaluj Claude Code i załóż projekt
1. Zainstaluj Claude Code (instrukcja: `docs.claude.com` → Claude Code).
2. Utwórz na dysku pusty folder, np. `rodzinny-inbox`, i uruchom w nim Claude Code.
3. Wklej do folderu ten dokument (`.md`) — będzie służył agentowi jako specyfikacja projektu.

### Krok 5 — Zbuduj Fazę 1
Prompt startowy dla agenta (skopiuj i dostosuj):

> Przeczytaj plik `rodzinny-inbox-architektura-i-instrukcja.md`. Zbuduj **Fazę 1** opisanej tam aplikacji: natywna aplikacja Android w Kotlin + Jetpack Compose, architektura MVVM, baza Room. Zakres Fazy 1: ręczne dodawanie zadań (tytuł, kategoria, priorytet, termin), lista zadań grupowana po kategorii z sortowaniem po priorytecie, oznaczanie jako zrobione, powiadomienia standardowe (WorkManager) oraz alarm nadrzędny (AlarmManager.setAlarmClock + full-screen intent, z przyciskami Zrobione / Drzemka). Interfejs po polsku. Minimalny, czytelny design. Na końcu zbuduj projekt i upewnij się, że kompiluje się bez błędów.

Agent stworzy projekt i poprawi błędy kompilacji. Gdy zgłosi sukces — przejdź dalej. Gdy czegoś nie rozumiesz w jego pytaniach, odpowiadaj jak product owner: opisz **zachowanie**, którego oczekujesz, nie implementację.

### Krok 6 — Uruchom aplikację na telefonie
1. Otwórz folder projektu w Android Studio (File → Open).
2. Poczekaj aż na dole zniknie pasek „Gradle sync" (pierwszy raz: kilka minut).
3. Na górnym pasku wybierz z listy urządzeń swój telefon i kliknij zielony trójkąt **Run ▶**.
4. Aplikacja zainstaluje się i otworzy na telefonie. Od teraz każda poprawka = ponowny klik ▶.

Jeśli coś nie działa: skopiuj komunikat błędu (czerwony tekst z zakładki „Build" lub „Logcat") i wklej agentowi z poleceniem „napraw to". To jest 90% debugowania w tym modelu pracy.

### Krok 7 — Testuj Fazę 1 przez kilka dni
Używaj aplikacji naprawdę: dodaj wieczorem 3 zadania na jutro, ustaw jeden alarm nadrzędny. Notuj co wkurza. Poprawki zgłaszaj agentowi pojedynczo, konkretnie: „przycisk dodawania jest za mały", „alarm ma się powtarzać co 30 minut aż kliknę Zrobione".

### Krok 8 — Faza 2: wrzutki i inteligencja
Prompt:

> Zbuduj Fazę 2 zgodnie ze specyfikacją: (a) aplikacja przyjmuje udostępniony tekst i obrazy przez Share Sheet (intent-filter ACTION_SEND dla text/plain i image/*); (b) obrazy przetwarzaj przez ML Kit Text Recognition lokalnie na urządzeniu; (c) uzyskany tekst wysyłaj do Anthropic API (model claude-haiku, klucz z EncryptedSharedPreferences, wpisywany w ekranie Ustawień) z promptem, który zwraca wyłącznie JSON: listę zadań z polami title, category (ZAKUPY|SPRZATANIE|DOM|DZIECKO|MALZENSTWO|INNE), priority (PILNE|NORMALNE|KIEDYS), suggestedDue; (d) pokaż ekran potwierdzenia z możliwością edycji każdego zadania przed zapisem; (e) przy braku internetu zapisuj wpis jako „nieprzetworzony" z surowym tekstem i przetwarzaj później. Zapisuj oryginalny tekst w polu rawSource.

Test akceptacyjny: zrób screenshot prawdziwej rozmowy z żoną → Udostępnij → sprawdź, czy zadania i kategorie się zgadzają. Zrób to na 10 różnych wiadomościach; jeśli kategoryzacja myli się częściej niż 2/10, popraw z agentem prompt LLM (masz na to własny framework evalowy — to dosłownie Twoja specjalizacja, tylko w wersji domowej).

### Krok 9 — Ustawienia telefonu, bez których alarmy zawiodą
Na telefonie, po instalacji Fazy 1/2:
1. Ustawienia → Aplikacje → Rodzinny Inbox → Bateria → **„Bez ograniczeń"** (wyłącz optymalizację baterii).
2. Ustawienia → Aplikacje → Rodzinny Inbox → uprawnienia → zezwól na **„Alarmy i przypomnienia"** (Android 12+).
3. Sprawdź, czy kanał powiadomień alarmowych ma włączony dźwięk i „wyświetlanie na pełnym ekranie".

Na telefonach Xiaomi/Huawei/Samsung bywają dodatkowe „optymalizatory" ubijające aplikacje w tle — jeśli alarm nie zadziała, wpisz w wyszukiwarkę model telefonu + „app killed in background" albo zapytaj agenta, co włączyć na Twoim modelu.

### Krok 10 — Faza 3: głos
Prompt:

> Zbuduj Fazę 3: przycisk mikrofonu na ekranie głównym uruchamia nagrywanie z transkrypcją przez natywny SpeechRecognizer (język polski, tryb ciągły do zatrzymania przez użytkownika). Transkrypcję przepuść przez istniejący pipeline LLM z Fazy 2 i pokaż ten sam ekran potwierdzenia. Dodaj uprawnienie RECORD_AUDIO z poprawną obsługą zgody użytkownika.

Uwaga etyczna i praktyczna: nagrywaj **jawnie** — powiedz żonie, że włączasz nagrywanie („poczekaj, włączam apkę, mów"). Po pierwsze fair, po drugie zmienia dynamikę: prośba zostaje wypowiedziana raz, wyraźnie, do systemu — i obie strony wiedzą, że została zarejestrowana.

### Krok 11 — Faza 4: notatki rodzinne i backup
Prompt:

> Zbuduj Fazę 4: (a) osobna zakładka „Notatki" z kategoriami MALZENSTWO | DZIECKO | RODZINA | POMYSLY, prosty edytor tekstu, lista sortowana po dacie edycji; (b) eksport wszystkich danych (zadania + notatki) do pliku JSON przez systemowe „Udostępnij" oraz import z takiego pliku; (c) przegląd tygodniowy: co niedzielę o 20:00 standardowe powiadomienie z podsumowaniem — ile zadań zrobione, ile otwartych, ile pilnych na nadchodzący tydzień.

### Krok 12 — Rytuał zamiast siły woli
Aplikacja to narzędzie; nawyk robi robotę. Dwa rytuały, minimalne:
- **Codziennie rano (2 min):** otwórz Inbox przy kawie, potwierdź co dziś, ustaw alarmy nadrzędne na 1–2 rzeczy krytyczne.
- **Niedziela wieczór (10 min):** przegląd tygodniowy z Fazy 4 — najlepiej razem z żoną. To jest moment, w którym aplikacja przestaje być „jego apką" a staje się elementem wspólnego systemu.

---

## 8. Ryzyka i „what am I not seeing here?"

1. **Największe ryzyko nie jest techniczne.** Jeśli żona uzna, że „on znowu zamiast posłuchać, bawi się telefonem" — projekt przegrał niezależnie od jakości kodu. Mitygacja: przedstaw jej to jako *jej* narzędzie wpływu („wszystko co powiesz, ląduje w systemie i przypomni mi się samo"), nie jako Twój gadżet. Pokaż jej działającą Fazę 2 na prawdziwym screenshocie jej wiadomości.
2. **Alarm nadrzędny się zdewaluuje**, jeśli będziesz go używać do wszystkiego. Zarezerwuj go dla maks. 1–2 rzeczy dziennie. Alarm do „kup mleko" = po dwóch tygodniach będziesz odruchowo klikał drzemkę.
3. **Fadeout po Fazie 1** — Twój znany wzorzec. Mitygacja jest wbudowana: Faza 1 sama w sobie jest użyteczna, a użytkownik końcowy (żona) dostarcza presji lepiej niż niejeden stakeholder.
4. **Prywatność:** treść wiadomości żony trafia (jako tekst, nie obraz) do API Anthropic. Dane API nie są używane do treningu w domyślnych ustawieniach, ale to nadal chmura. Jeśli to przekroczy Twój próg komfortu — alternatywą jest lokalny mały model (np. przez llama.cpp na Androidzie), kosztem jakości kategoryzacji i sporej dodatkowej złożoności. Rekomendacja: zacznij od API, oceń po fakcie.
5. **Rozpoznawanie mowy po polsku** bywa nierówne na starszych urządzeniach. Dlatego ekran potwierdzenia (human-in-the-loop) jest obowiązkowy, nie opcjonalny.
6. **SpeechRecognizer w hałasie** (dziecko w tle) będzie gubił słowa. Fallback zawsze dostępny: żona pisze SMS zamiast mówić — Faza 2 to łapie.

---

## 9. Słowniczek (dla nietechnicznych czytelników)

- **Kotlin / Jetpack Compose** — język i biblioteka Google do budowy nowoczesnych aplikacji Android; standard rynkowy.
- **Room** — lokalna baza danych na telefonie (nakładka na SQLite).
- **MVVM** — sposób organizacji kodu oddzielający ekran od logiki; ułatwia zmiany i testowanie.
- **Share Sheet / intent** — systemowy mechanizm „Udostępnij", którym aplikacje Androida przekazują sobie treści.
- **ML Kit** — biblioteka Google do m.in. rozpoznawania tekstu na obrazach, działająca w całości na telefonie.
- **AlarmManager / WorkManager** — systemowe mechanizmy Androida do budzików (dokładny czas, pełny ekran) i zadań w tle (zwykłe powiadomienia).
- **Sideload** — instalacja aplikacji na własnym telefonie bezpośrednio z komputera, z pominięciem sklepu Google Play.
