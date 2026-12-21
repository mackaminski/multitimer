# Timery (MultiTimer)

Aplikacja na Androida do prowadzenia kilku timerów jednocześnie.

## Funkcje

- **Dowolna liczba timerów**, każdy z **opcjonalną nazwą** (bez nazwy pokazuje się „Timer N”).
- **Jednorazowe** albo **wielorazowe**: wielorazowy po upływie czasu sam zaczyna kolejny cykl i liczy powtórzenia.
- **Zmiana odstępu w trakcie odliczania** (ikona ołówka). Dla timera wielorazowego masz dwie opcje:
  - **od razu**: nowy odstęp obowiązuje w bieżącym cyklu, a czas, który już upłynął, się liczy (jeśli nowy odstęp jest już przekroczony, timer odpala natychmiast);
  - **od następnego cyklu**: bieżący cykl kończy się po staremu, a nowy odstęp obowiązuje od kolejnego.
- Start, pauza, wznowienie, reset, usuwanie. Szybkie przyciski 1/5/10/15/30/60 min.
- **Dźwięk** i **okienko z wiadomością** po upływie czasu. Każdą z tych opcji włączasz i wyłączasz osobno dla każdego timera, prosto z karty (ikony głośnika i dymku) albo w oknie edycji. Do okienka możesz wpisać własną wiadomość.
  - Gdy aplikacja jest otwarta albo ekran jest zablokowany, pojawia się okienko. Timer wielorazowy ma w nim też przycisk „Zatrzymaj timer”.
  - Gdy używasz innej aplikacji, Android pokazuje wiadomość jako baner na górze ekranu. Jeśli zezwolisz na „wyświetlanie nad innymi aplikacjami”, zamiast banera zawsze pojawi się okienko.
  - Dźwięk gra na kanale **alarmu** (jak w aplikacji Zegar), więc słychać go także w trybie wibracji lub ciszy. Jego głośność ustawiasz suwakiem „Alarm” w głośności telefonu. Gra w pętli do 30 s. Wyciszają go: zamknięcie okienka, przycisk „Wycisz”, odsunięcie powiadomienia albo otwarcie aplikacji.
- Odliczanie działa **w tle i przy zamkniętej aplikacji**: zajmuje się tym `AlarmManager.setAlarmClock`, który działa też w trybie Doze. Po upływie czasu przychodzi powiadomienie z dźwiękiem alarmu i wibracją.
- Powiadomienia pokazują się na **ekranie blokady** z pełną treścią (nazwa timera i wiadomość). Przycisk „Wycisz” działa bez odblokowywania telefonu.
- Timery przetrwają restart telefonu, bo alarmy są ustawiane ponownie po uruchomieniu systemu.

## Pobranie APK (bez Android Studio)

Repozytorium ma workflow GitHub Actions (`.github/workflows/build.yml`), który buduje APK przy każdym pushu na `main`:

1. Wejdź w zakładkę **Actions**, wybierz ostatnie uruchomienie **Build APK** i pobierz artefakt **MultiTimer-debug-apk**.
2. Rozpakuj ZIP i zainstaluj `app-debug.apk` na telefonie (trzeba zezwolić na instalację z nieznanych źródeł).

Gdy wypchniesz tag zaczynający się od `v` (np. `git tag v1.0 && git push --tags`), APK zostanie też dołączony do **GitHub Release**.

## Budowanie lokalnie

- **Android Studio**: *File → Open* i wskaż folder projektu, potem ▶ Run.
- **Z linii poleceń** (wymaga JDK 17 i Android SDK): `./gradlew assembleDebug`. APK pojawi się w `app/build/outputs/apk/debug/`.

## Wymagania i uprawnienia

- Android 8.0 (API 26) lub nowszy.
- `POST_NOTIFICATIONS`: na Androidzie 13+ aplikacja poprosi o nie przy pierwszym uruchomieniu.
- `USE_EXACT_ALARM` (Android 13+) / `SCHEDULE_EXACT_ALARM` (Android 12): potrzebne do punktualnych alarmów. Jeśli na Androidzie 12 zgoda jest wyłączona, aplikacja pokaże baner z przyciskiem „Zezwól”.
- `RECEIVE_BOOT_COMPLETED`: przywraca timery po restarcie telefonu.
- `USE_FULL_SCREEN_INTENT`: okienko z wiadomością na zablokowanym ekranie. Jeśli na Androidzie 14+ ta zgoda jest wyłączona, aplikacja pokaże baner z przyciskiem „Zezwól”.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`: odtwarzanie dźwięku alarmu przy zamkniętej aplikacji i zgaszonym ekranie.
- `SYSTEM_ALERT_WINDOW` (opcjonalne, włączasz w ustawieniach): okienko także wtedy, gdy używasz innej aplikacji.

Uruchomione timery korzystają z mechanizmu „alarmu budzika”, dlatego w pasku stanu może być widoczna ikona budzika.

## Struktura kodu

```
app/src/main/java/pl/multitimer/
├── TimerModel.kt        model danych + formatowanie czasu
├── TimerRepository.kt   logika: start/pauza/reset/edycja, obsługa cykli, zapis (SharedPreferences/JSON)
├── AlarmScheduler.kt    ustawianie i kasowanie alarmów
├── Receivers.kt         TimerReceiver (upływ czasu) i BootReceiver (po restarcie)
├── Notifications.kt     kanały (z dźwiękiem / bez) i powiadomienia
├── AlarmSoundService.kt dźwięk alarmu (strumień ALARM, gra też w trybie wibracji)
├── AlertActivity.kt     okienko z wiadomością (także na zablokowanym ekranie)
├── AppIcons.kt          kilka dodatkowych ikon Material
├── TimerApp.kt          inicjalizacja
├── MainActivity.kt      aktywność + motyw (Material You)
└── TimersScreen.kt      interfejs w Jetpack Compose
app/src/main/res/drawable/ic_launcher_*.xml   ikona aplikacji (stoper, wektorowa)
```

Stack: Kotlin 2.0, Jetpack Compose (Material 3), AGP 8.7, Gradle 8.9, compileSdk 35.
