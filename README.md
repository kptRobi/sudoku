# Sudoku

[![CI](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml/badge.svg)](https://github.com/kptRobi/sudoku/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F)
![Flyway](https://img.shields.io/badge/Flyway-migracje-CC0200)

Pełna aplikacja do gry w sudoku: serwer REST w **Javie 21 i Spring Boot 4** z wbudowanym frontendem w czystym JavaScripcie. Generuje łamigłówki o jednym rozwiązaniu, **ocenia ich trudność tak, jak zrobiłby to człowiek** (techniki rozwiązywania, nie sama liczba podpowiedzi), zapisuje rozgrywki w bazie, rozwiązuje dowolne sudoku, drukuje PDF i potrafi **nałożyć rozwiązanie na obraz z kamery**.

<p align="center">
  <img src="docs/gra.png" alt="Gra w przeglądarce: plansza z notatkami ołówkiem i panelem czasu" width="360">
  <img src="docs/kamera.png" alt="Podgląd z kamery: odczytana plansza z dopisanym rozwiązaniem na zielono" width="360">
</p>

*Po lewej gra w przeglądarce (notatki, podpowiedzi, czas liczony na serwerze). Po prawej tryb kamery: z wczytanego zdjęcia odczytano 40 cyfr, a brakujące (zielone) rozwiązał solver.*

## Co tu jest ciekawego

- **Rater trudności oparty na technikach ludzkich** (naked/hidden single, locked candidates, pary, X-Wing). Generator losuje łamigłówki tak długo, aż ocena zgadza się z żądanym poziomem.
- **Solver** na maskach bitowych, który rozpoznaje też łamigłówki bez rozwiązania i z wieloma rozwiązaniami.
- **Czysta domena**: pakiet `domain` jest zwykłą Javą bez Springa, a plansza jest niezmienna. Reguły gry leżą w encji, serwisy tylko orkiestrują.
- **Rozwiązanie nigdy nie wychodzi z API gier**, więc nie da się go podejrzeć w odpowiedziach serwera.
- **Kamera AR w samej przeglądarce**: wykrycie siatki, korekta perspektywy i rozpoznanie cyfr w JavaScripcie, obraz nie opuszcza urządzenia.
- **Skaner zdjęć w Pythonie** (OpenCV) czytający sudoku z fotografii.
- **Dostępność**: pełna obsługa klawiaturą, role i etykiety ARIA, komunikaty dla czytników ekranu, kontrast sprawdzany testem, układ mobilny.
- **Testowalność**: `Clock` i `RandomGenerator` są wstrzykiwane, więc losowanie i czas są w testach deterministyczne. Błędy zwracane jako RFC 9457 (`ProblemDetail`).
- **Testy i CI**: ponad 100 testów Javy (jednostkowe, MockMvc, Flyway, PostgreSQL w Testcontainers), testy frontendu (`node:test`) i skanera (pytest), a GitHub Actions odpala wszystko na każdym pushu i PR.

## Użyte technologie

| Obszar | Technologie |
|---|---|
| Backend | Java 21, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator), springdoc-openapi |
| Baza danych | H2 (domyślnie, w pamięci), PostgreSQL 17, migracje **Flyway** |
| Frontend | statyczny HTML, CSS i JavaScript bez frameworka i bez kroku budowania |
| Testy | JUnit 5, AssertJ, MockMvc, Testcontainers, `node:test`, pytest |
| Narzędzia | Maven Wrapper, Docker i Docker Compose, GitHub Actions |
| Skaner | Python, OpenCV, NumPy |

## Szybki start

```bash
git clone https://github.com/kptRobi/sudoku.git
cd sudoku
./mvnw spring-boot:run
```

Potrzebna jest tylko Java 21. Potem otwórz http://localhost:8080/ (gra), http://localhost:8080/swagger-ui.html (API) lub http://localhost:8080/camera.html (kamera). Szczegóły, PostgreSQL w Dockerze i plik JAR są w sekcji [Uruchomienie](#uruchomienie).

<details>
<summary>Dokumentacja API (Swagger UI)</summary>

<img src="docs/swagger.png" alt="Swagger UI z endpointami gier" width="720">

</details>

## Spis treści

- [Możliwości](#możliwości)
- [Uruchomienie](#uruchomienie)
- [Frontend w przeglądarce](#frontend-w-przeglądarce)
- [API](#api)
- [Generator i rater trudności](#generator-i-rater-trudności)
- [Podgląd z kamery](#podgląd-z-kamery)
- [Skaner zdjęć](#skaner-zdjęć)
- [Baza danych i migracje Flyway](#baza-danych-i-migracje-flyway)
- [Struktura repozytorium](#struktura-repozytorium)
- [Testy](#testy)
- [Plany](#plany)

## Możliwości

- **Generator** łamigłówek z trzema poziomami trudności (EASY, MEDIUM, HARD). Każda ma dokładnie jedno rozwiązanie, a jej ocena techniczna zgadza się z żądanym poziomem.
- **Rater trudności**: odpowiedzi API zawierają pole `rating` mówiące, jakich technik rozwiązywania potrzebuje człowiek.
- **Solver** (backtracking na maskach bitowych, heurystyka „najmniej kandydatów najpierw”), który wykrywa też łamigłówki bez rozwiązania i z wieloma rozwiązaniami.
- **Rozgrywki**: wpisywanie i kasowanie cyfr, lista kolidujących pól po każdym ruchu, podpowiedzi, sprawdzanie błędów, pauza z czasem liczonym na serwerze. Rozwiązanie nigdy nie jest zwracane przez API gier.
- **Frontend** bez frameworka i bez kroku budowania, z notatkami ołówkiem i cofaniem ruchów.
- **PDF do wydruku**: po 4 łamigłówki na stronie, a na końcu rozwiązania.
- **Błędy** zwracane jako RFC 9457 (`ProblemDetail`): `400` błędne dane, `404` nieznana gra, `409` ruch na polu danym z góry lub w zakończonej/wstrzymanej grze, `422` łamigłówka bez rozwiązania, `500` nieoczekiwany błąd (bez szczegółów wewnętrznych).
- **Dokumentacja OpenAPI** (Swagger UI) oraz endpoint zdrowia z Actuatora.
- **H2** w pamięci domyślnie, **PostgreSQL** z profilem `postgres`.

## Uruchomienie

Wymagania: Java 21. Docker jest opcjonalny (PostgreSQL, testy integracyjne). Maven pobiera się sam przez `./mvnw`.

```bash
./mvnw spring-boot:run
```

Domyślnie używana jest baza H2 w pamięci, więc po restarcie gry znikają. Aplikacja startuje na porcie 8080:

- gra w przeglądarce: http://localhost:8080/
- dokumentacja API: http://localhost:8080/swagger-ui.html
- stan aplikacji: http://localhost:8080/actuator/health

### Z PostgreSQL w Dockerze

```bash
docker compose up --build
```

Uruchamia bazę `postgres:17` oraz aplikację z profilem `postgres`. Bez Dockera można wskazać własną bazę:

```bash
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/sudoku \
SPRING_DATASOURCE_USERNAME=sudoku SPRING_DATASOURCE_PASSWORD=sudoku \
./mvnw spring-boot:run
```

### Plik JAR

```bash
./mvnw package -DskipTests
java -jar target/sudoku-*.jar
```

## Frontend w przeglądarce

Pod adresem http://localhost:8080/ działa prosty interfejs w czystym HTML, CSS i JavaScripcie (`src/main/resources/static`). Korzysta wyłącznie z API gier, więc nigdy nie zna rozwiązania.

- Wybierz poziom (Easy, Medium, Hard) i zacznij nową grę. Pola z łamigłówki są zablokowane i pogrubione, Twoje cyfry są niebieskie.
- Cyfry **1-9** wpisują wartość, **Backspace**, **Delete** lub **0** kasują. **Strzałki** przesuwają zaznaczenie o jedno pole, **Ctrl+strzałka** o cały blok 3x3, **Home/End** idą na brzeg wiersza (z Ctrl: planszy), a **PageUp/PageDown** na górę i dół kolumny. Na telefonie służy do tego ekranowa klawiatura.
- Skróty na planszy: **N** tryb notatek (**Esc** z niego wychodzi), **H** podpowiedź, **C** sprawdzenie, **P** pauza. **Shift+cyfra** wstawia notatkę niezależnie od trybu. Logika klawiszy jest w `keys.js`.
- Pola, które kolidują z ruchem (według API), są podświetlone. Podświetlany jest też wiersz, kolumna i blok zaznaczonego pola oraz wszystkie pola z tą samą cyfrą.
- **Notatki i cofanie**: klawisz **N** (lub przycisk *Notatki*) przełącza tryb notatek, w którym cyfry włączają i wyłączają małe kandydatki w pustych polach. Wpisanie cyfry czyści notatki w tym polu i usuwa tę cyfrę z notatek w jego wierszu, kolumnie i bloku. **Ctrl+Z** (lub *Cofnij*) cofa ostatni ruch lub zmianę notatek. Notatki i historia są tylko w `localStorage`, API ich nie zna.
- **Podpowiedź** wpisuje jedno pole (`POST /hint`), **Sprawdź** zaznacza błędne pola na czerwono (`GET /check`).
- **Pauza / Wznów** zatrzymuje zegar na serwerze i ukrywa planszę, a ruchy i podpowiedzi są wtedy odrzucane.
- Nad planszą widać czas, liczbę podpowiedzi i liczbę pustych pól. Po rozwiązaniu pojawia się podsumowanie.
- Identyfikator gry jest w `localStorage`, więc odświeżenie strony wraca do tej samej gry. Czas liczy serwer (`elapsedMillis`, bez pauz), więc biegnie także przy zamkniętej stronie, o ile gra nie jest wstrzymana.

## API

| Metoda | Ścieżka | Opis |
|---|---|---|
| `POST` | `/api/games` | Nowa gra: `{"difficulty": "EASY" \| "MEDIUM" \| "HARD"}` |
| `GET` | `/api/games/{id}` | Aktualny stan gry |
| `PUT` | `/api/games/{id}/cells/{row}/{col}` | Wpisanie wartości `{"value": 1-9}` lub `0`, żeby wyczyścić pole; wiersze i kolumny liczone od 0 do 8 |
| `POST` | `/api/games/{id}/hint` | Wpisuje poprawną cyfrę w jedno puste lub błędne pole |
| `POST` | `/api/games/{id}/pause` | Zatrzymuje zegar; ruchy i podpowiedzi zwracają `409` do wznowienia |
| `POST` | `/api/games/{id}/resume` | Wznawia zegar |
| `GET` | `/api/games/{id}/check` | Lista wypełnionych pól niezgodnych z rozwiązaniem |
| `POST` | `/api/solver` | Rozwiązuje łamigłówkę: `{"puzzle": "<81 znaków, 0 lub . to puste pole>"}` |
| `GET` | `/api/print?difficulty=MEDIUM&count=4` | PDF do druku: 4 łamigłówki na stronie plus rozwiązania (`count` od 1 do 40) |

Pełny opis wraz z możliwością wypróbowania jest w Swagger UI.

Przykład:

```bash
# nowa gra
curl -s -X POST localhost:8080/api/games \
  -H 'Content-Type: application/json' -d '{"difficulty": "MEDIUM"}'

# wpisanie czwórki w wierszu 0, kolumnie 2
curl -s -X PUT localhost:8080/api/games/<id>/cells/0/2 \
  -H 'Content-Type: application/json' -d '{"value": 4}'

# rozwiązanie dowolnej łamigłówki (81 znaków)
curl -s -X POST localhost:8080/api/solver \
  -H 'Content-Type: application/json' \
  -d '{"puzzle": "<81 znaków>"}'

# PDF do druku
curl -s -o sudoku.pdf 'localhost:8080/api/print?difficulty=HARD&count=8'
```

Odpowiedź gry zawiera m.in. `puzzle` (oryginalna łamigłówka), `board` (bieżąca plansza), `conflicts`, `emptyCells`, `hintsUsed`, `paused`, `elapsedMillis` oraz `rating`. Odpowiedź na ruch zawiera zaktualizowaną grę i pola, które powtarzają tę samą cyfrę w wierszu, kolumnie lub bloku, żeby klient mógł je podświetlić.

## Generator i rater trudności

**Rater** (`TechniqueRater`) rozwiązuje łamigłówkę technikami ludzkimi, od najprostszej do najtrudniejszej, i zawsze używa najprostszej, która akurat daje postęp. Wynikiem jest najtrudniejsza technika, bez której się nie obejdzie. Jest w pełni deterministyczny.

| Technika | Poziom |
|---|---|
| Naked single (jedyny kandydat w polu) | `EASY` |
| Hidden single (jedyne miejsce dla cyfry w wierszu, kolumnie lub bloku) | `MEDIUM` |
| Locked candidates (pointing i claiming), naked pair, hidden pair, X-Wing | `HARD` |
| `BEYOND_KNOWN_TECHNIQUES`: znane techniki utknęły, potrzebne zaawansowane techniki lub zgadywanie | `HARD` |

Pole `rating` w odpowiedziach `/api/solver` i gier ma postać `{"level": ..., "hardestTechnique": ..., "solvedByTechniques": ...}`.

**Generator** (`PuzzleGenerator`) buduje pełną planszę, usuwa z niej pola tak, żeby rozwiązanie zostało jedyne, i startuje od docelowej liczby podpowiedzi: około 40 dla EASY, 32 dla MEDIUM i 26 dla HARD. Potem losuje od nowa, aż ocena rateru zgadza się z żądanym poziomem. Dzięki temu gra o poziomie EASY ma w praktyce ocenę EASY (po 100 nieudanych próbach generator oddaje ostatnią łamigłówkę mimo wszystko).

## Podgląd z kamery

Strona `/camera.html` (link „Kamera” na stronie głównej) pokazuje obraz z kamery i na żywo nakłada na niego rozwiązanie. Kierujesz kamerę na wydrukowane lub narysowane sudoku, a gdy plansza zostanie odczytana, brakujące cyfry pojawiają się na obrazie, ustawione zgodnie z perspektywą kartki. „Wczytaj zdjęcie” robi to samo dla pliku, także tam, gdzie przeglądarka nie daje kamery.

Całość to czysty JavaScript w przeglądarce: `scan.js` znajduje siatkę, prostuje ją i rozpoznaje cyfry, dopasowując je do cyfr wyrenderowanych czcionkami urządzenia, a `camera.js` jest samą stroną. Obraz z kamery nie opuszcza przeglądarki, do `POST /api/solver` trafia tylko odczytana plansza (81 znaków), raz na planszę (po trzech identycznych odczytach z rzędu, potem z pamięci podręcznej). Przeglądarka udostępnia kamerę tylko na https lub `localhost`. Testy: `src/test/js/scan.test.js` (obrazy syntetyczne); działanie na prawdziwej kamerze nie było jeszcze sprawdzane.

## Skaner zdjęć

`tools/scanner` to niewielkie narzędzie w Pythonie (OpenCV, NumPy), które czyta sudoku ze zdjęcia lub zrzutu ekranu i wypisuje je jako 81 znaków, czyli w formacie `POST /api/solver`. Opcjonalnie rozwiązuje łamigłówkę przez działające API.

```bash
cd tools/scanner
pip install -r requirements.txt
python -m sudoku_scan zdjecie.jpg                 # wypisuje 81 znaków
python -m sudoku_scan zdjecie.jpg --solve         # rozwiązuje przez http://localhost:8080
python -m sudoku_scan zdjecie.jpg --solve --api http://host:8080
```

Skaner znajduje siatkę, prostuje ją do kwadratu i rozpoznaje cyfry klasyfikatorem k najbliższych sąsiadów, wytrenowanym w około sekundę na cyfrach z czcionek zainstalowanych w systemie. Obsługuje tylko cyfry drukowane (nie pismo odręczne) i w miarę płaskie, dobrze oświetlone zdjęcia. Kod wyjścia 1 oznacza powtórzone cyfry w wierszu, kolumnie lub bloku (zwykle źle odczytana cyfra) albo odmowę API. Szczegóły: [tools/scanner/README.md](tools/scanner/README.md).

## Baza danych i migracje Flyway

Schemat bazy zarządza **Flyway**, a Hibernate (`ddl-auto: validate`) tylko go sprawdza. Migracje leżą w `src/main/resources/db/migration` i są pisane tak, żeby działały zarówno na H2, jak i na PostgreSQL:

| Plik | Zawartość |
|---|---|
| `V1__create_games.sql` | tabela `games` |
| `V2__add_pause_to_games.sql` | kolumny `paused_at` i `paused_millis` (pauza) |

Zasady:

- Zmianę schematu robi się nowym plikiem `V<n>__opis.sql`. Nigdy nie edytuje się migracji, która już została zastosowana.
- Bazy utworzone przez wcześniejsze wersje (Hibernate `ddl-auto`) są przejmowane automatycznie jako wersja 1 (`baseline-on-migrate`).
- Zmiana encji `Game` bez migracji przewróci start aplikacji i testy walidacji schematu.

## Struktura repozytorium

```
.
├── src/main/java/pl/sudoku
│   ├── domain     Board (niezmienna plansza 9x9), SudokuSolver, PuzzleGenerator, TechniqueRater, Difficulty
│   ├── game       encja Game z regułami (ruch, podpowiedź, błędy), GameService, repozytorium
│   │   └── api    kontroler REST i rekordy żądań/odpowiedzi
│   ├── solver     endpoint rozwiązywania dowolnej łamigłówki
│   ├── print      generowanie PDF do wydruku
│   └── common     mapowanie wyjątków na ProblemDetail, RatingResponse
├── src/main/resources
│   ├── static     frontend: index.html, style.css, app.js, notes.js, keys.js
│   ├── db/migration  migracje Flyway
│   └── application*.yml  konfiguracja (domyślna H2, profil postgres)
├── src/test       testy Javy (JUnit 5) oraz src/test/js (node:test)
├── tools/scanner  skaner zdjęć w Pythonie
├── Dockerfile, compose.yaml
└── .github/workflows/ci.yml
```

Zasady projektu:

- Pakiet `domain` jest czystą Javą, bez Springa, a `Board` jest niezmienny.
- Reguły gry leżą w encji `Game`. Serwisy tylko orkiestrują, wczytują, zapisują i dostarczają zegar oraz generator losowy.
- `RandomGenerator` i `Clock` są wstrzykiwane, więc generowanie i znaczniki czasu są deterministyczne w testach.
- Rozwiązanie gry jest zapisane, ale nigdy nie wychodzi przez API.

## Testy

```bash
./mvnw verify          # wszystko: testy jednostkowe, API i integracyjne
./mvnw test            # tylko testy jednostkowe i API
node --test 'src/test/js/*.test.js'     # logika notatek, cofania i klawiszy (Node 20+)

cd tools/scanner && python -m pytest -q   # testy skanera (po pip install -r requirements.txt)
```

- Testy jednostkowe planszy, solvera, generatora, rateru i reguł gry.
- Testy API na MockMvc, które rozgrywają całą grę aż do `SOLVED`, test pauzy i czasu gry ze sterowanym zegarem, testy formatu błędów (`ProblemDetail`) oraz test obecności statycznych plików frontendu.
- `SchemaMigrationTest` sprawdza migracje Flyway, a `PostgresPersistenceIT` uruchamia się na prawdziwym PostgreSQL przez Testcontainers. Testy `*IT` są pomijane bez Dockera, a w CI zawsze się wykonują.
- Testy skanera rysują syntetyczne zdjęcia (czyste, w perspektywie z szumem, samą siatkę, czcionką TrueType, pustą siatkę).

GitHub Actions przy każdym pushu i pull requeście uruchamia testy frontendu, `./mvnw verify`, testy skanera i budowę obrazu Dockera.

## Plany

- Więcej technik w raterze (np. Y-Wing, swordfish), żeby rozróżnić łamigłówki, które dziś mają ocenę `HARD` (wszystkie zostają na poziomie `HARD`).
- Skaner wymaga jeszcze strojenia na prawdziwych zdjęciach.
