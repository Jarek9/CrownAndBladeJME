# Crown and Blade: zasady pracy dla Claude

Gra strategiczna w duchu Powermonger. Java 21, jMonkeyEngine 3.8.1, Lemur, Gradle.
Pełny opis stanu gry, historia zmian i plan są w `README.md`. Czytaj z niego tylko potrzebne sekcje, jest długi.

## Zasady współpracy

- Rozmowa po polsku, zwięźle. Kod, nazwy i komentarze po angielsku, ASCII.
- **Nie wykonuj `git commit` ani `git push`.** Operacje Git robi Jarek. Nie zmieniaj jego indeksu.
- Nie twórz obrazów podglądu dla Jarka. Zrzuty do własnej kontroli są w porządku.
- Kierunek: grafika, animacja i dźwięk, szczegółowość w stronę Age of Empires 2. Nowe mechaniki tylko na prośbę.
- Bez zewnętrznych assetów: grafika i dźwięk powstają w kodzie.
- O kolejności prac decydujesz samodzielnie. Zanim zapowiesz następną iterację, sprawdź, czy tego jeszcze nie ma.
- Zmiana przychodzi jako `crown-and-blade-updateN.patch` oraz `.zip`. Napisz wprost, czy paczka usuwa pliki.
- Raport: co się zmieniło, własne błędy, testy z liczbami, ograniczenia, czego nie sprawdzono, następna iteracja.
- Każda iteracja aktualizuje w `README.md`: datę i numer, opis, wiersz w tabeli etapów, następny krok.

## Układ kodu (`src/main/java/com/crownandblade`)

- `world/`: symulacja i stan zapisu. Nie zależy od czasu rzeczywistego.
- `render/`: rysowanie. `render/bake/`: kształty postaci, zwierząt i rzeczy.
- `ui/`: ekrany. `BattleState` to region: tworzy warstwy i co klatkę podaje im światło i kamerę.
- `audio/`: synteza dźwięku. `core/`: kampania, zegar, ustawienia, tłumaczenia.
- Teksty: `assets/Interface/Lang/messages*.properties`, 10 języków, ASCII, bez apostrofów. Nowy klucz dodaj do wszystkich.

## Grafika

**Skala.** Człowiek ma ok. 2,95 jednostki wysokości (`FIGURE_SCALE` 1,7). Nowe rzeczy mierz do niego.
Zoom to połowa wysokości kadru w jednostkach: od 14 do 420, domyślnie 45. Kamera jest ortogonalna, patrzy z kierunku (1; 1,15; 1).

**Wszystko jest bryłą.** Od update230 nie ma sprite'ów ani generowania przy starcie. Nazwy `Sprites`, `WorldSprites`, `Frame`, `FrameBatch` zostały, ale `Frame` to przepis: postać (kto, z czym, co robi) albo sposób rysowania rzeczy. `bake/Figure`, `bake/Animals` i `bake/Structures` nadal opisują wygląd za pomocą prostych kształtów, a `Sculptor` robi z nich siatki. Te klasy można zmieniać swobodnie.

**Bryły.** `Carpentry` składa siatki dla shadera `Timber` (`assets/Shaders/Timber.*`):
- `beam`, `block`, `log`, `turned`, `crag`, `leaf`, `corner`; rodzaj powierzchni to stała (`PLANK`, `PILE`, `CAP`, `LEAF`...), jego część ułamkowa to cecha własna elementu.
- Materiał: `BridgeMesh.timber(...)`, geometria: `BridgeMesh.unpicked(...)`. Co klatkę wołaj `light(...)`, a przy ogniu także `fires(...)`.
- Geometria przesuwana lub obracana przez węzeł wymaga `setBoolean("Turning", true)`.

**Kto co rysuje:** `Cottages` (co pokazać), `Joinery` (chaty i stodoły), `Workshops` (warsztaty), `Tilth` (pola), `Orchards` (sady), `Wildwood` (drzewa, krzewy, trzciny), `Meadow` (trawa i kwiaty łąk), `Beasts` (zwierzęta, jeźdźcy, ludzie), `Flipbook` (siatki klatek ruchu, robione w osobnym wątku), `TerrainMesh` (teren w 64 kaflach).

**Animowane bryły.** `Gait` liczy pozy (ten sam rachunek co w `bake/Animals`), `Clay` składa obłe kształty, na każdą klatkę ruchu jest jedna siatka.
Konie, muły i ludzi robi `Sculptor`: podstawia się za `Raster` i zamienia to, co rysują `bake/Figure` i `bake/Animals`, w bryły. Rysuj zawsze dla kierunku 0. Faktury `Mat.Grain` odtwarza `Timber.frag` (rodzaje 30 i dalej, w kolejności enuma), a wartość `worn` poniżej zera oznacza kolor strony (`Livery`).

**Cienie.** `Sunlight` ogląda świat od strony słońca (technika `Cast` w `Timber.j3md`) i zapisuje głębię do `ShadeMap`. `Shaded.glsllib` odczytuje ją w `Timber.frag` i `Terrain.frag`.
- Materiał spoza `BridgeMesh.timber(...)` nie rzuca cienia i go nie dostaje.
- Jeśli nowy rodzaj powierzchni wycina kształt przez `discard`, powtórz wycięcie w `Cast.frag`.
- Owale (`Shade`, `Underfoot`) przy włączonej mapie są tylko słabym przyciemnieniem pod rzeczą.

**Odbicia.** `Reflections` ogląda świat spod wody (technika `Mirror` w `Timber`, `Flame`, `Terrain`); w alfie jest wysokość rzeczy, żeby woda nie pokazywała tego, co leży niżej od niej. Miesza to `Terrain.frag`, poziom wody bierze z `LevelMap`.
- Technika jest wymuszona tylko do `postFrame`, a kolejka `Translucent` rysuje się później. Dlatego `Reflections` rysuje ją sam w `postQueue`.
- `#import` w shaderach przyjmuje tylko pliki `.glsllib`.

**Jakość.** `core/Quality` (niska, średnia, wysoka) ustala rozmiar mapy cieni i obrazu odbić oraz mnożnik szczegółów. `BattleState.passes()` tworzy `Sunlight` i `Reflections` od nowa po zmianie, więc oba mogą być `null`. Do poziomów szczegółu używaj `BattleState.dots()`.

**Ubrania.** W `bake/Figure` szyj je klasą `Drape` (pierścienie wokół ciała, fałdy) albo metodą `limb` (rękaw, nogawka). Obie dają siatkę do `Raster.sheet`, a rzecz leżącą na tkaninie ustawia `Drape.on(...)`.

**Skóra zwierząt.** `bake/Skin` dostaje kości i mięśnie jak `Raster` (`capsule`, `sphere`, `ellipsoid`), a `lay(...)` naciąga na nie jedną powierzchnię wzdłuż linii przez środek ciała, głowy czy nogi. Rzeczy na skórze kładź przez `strap(...)` i `onto(...)`. Punkty podawaj już w układzie świata (`p.w`, `p.g`). Zwierzęta z `render/Beasts` biorą z niej samą siatkę: `Skin.laid(...)` i `Clay.skin(...)`.

**Poziomy szczegółu** zależą od liczby punktów ekranu na jednostkę: poniżej 20 prostsze, poniżej 7 uproszczone, `Wildwood` ma jeszcze próg 3,5.
Cięższe przebudowy rozkładaj na klatki. Do tego czasu pokazuj poprzednią wersję.

## Pułapki, które już kosztowały czas

- Parametr materiału typu `Float` lub `Int` podpięty w `Defines` trafia do kodu shadera z wartością: każda nowa wartość to nowa kompilacja. Do włączania używaj `Boolean` albo wektora (`Fade` jest `Vector2`).
- Nowa kombinacja parametrów `Timber` używanych w `Defines` powinna mieć swój wpis w `Primer`.
- `Geometry.updateModelBound()` przechodzi po wszystkich wierzchołkach. Po samym `setMesh()` nie jest potrzebne, bo siatki z `Carpentry` i `Clay` znają już swoje granice.
- Budowanie siatek w trakcie gry ma limit czasu na klatkę (`LONGEST`). Zanim będzie gotowa nowa, pokazuj poprzednią.
- Kolory podane do `Carpentry.dye` wychodzą na ekranie ciemniejsze i mocniej nasycone. Używaj jasnych, zgaszonych.
- `LOG` ciemnieje, gdy stoi pionowo. Na słupy i tyczki używaj `PILE`.
- `CAP` ciemnieje z odległością od środka: podawaj `u`, `v` w zakresie ok. -0,5..0,5, nie współrzędne świata.
- W materiale z `Sway` wartość `over` powyżej 15 oznacza roślinę, która się gnie (20 + wysokość). Dla `PILE` podaj tam `water` ok. -8, nie -99.
- `Meadow` robi siatki kwadratów 16 x 16 na własnym wątku. Wątek czyta tylko `Meadow.Turf` i wysokości ziemi; maskę wiosek, ścieżki i pobojowisko sprawdza klatka (`room`).
- Kolory podłoża z `TerrainTexture` idą do shadera wprost, bez `Carpentry.dye`: dlatego trawa mnoży kolor ziemi i nie ma widocznej granicy.
- `setUserData(Sieve.SLIGHT, true)` wyłącza rzecz z map cienia i odbić.
- `Parting.MOST` musi się zgadzać z rozmiarem `m_Press` w `Timber.vert`, a `Glow.LIGHTS` z `m_Fires`.
- `Geometry.updateModelBound()` na kaflu terenu policzyłoby granice całej mapy, bo kafle mają wspólne wierzchołki.
- Po zmianie wysokości obiektu sprawdź też: płomienie, dym, światło okien, chorągwie, pszczoły, liście i `Picker`.
- Po zmianie obrysu budynku sprawdź odstępy w `Homesteads`. Raz zniknęły przez to wszystkie beczki na deszczówkę.
- Miejsca pracy ludzi (`Settlement.BENCH`, pozycje pomocników w `WorldSprites`) muszą pasować do brył.
- Osady powstają zawsze na płaskim terenie.

## Sprawdzanie

- W repozytorium: `gradlew siegeEndTest`, `gradlew rivalChoiceTest`.
- Pozostałe narzędzia (zapis i odczyt, pełna symulacja bez ekranu, zrzuty z gry, licznik trójkątów) są poza repozytorium, w środowisku Claude.
- Po zmianie grafiki obejrzyj: dzień, noc, zimę, pożar, ruinę oraz widok z bliska, domyślny i z oddali.
- FPS nie jest mierzony w środowisku Claude, bo nie ma tam karty graficznej. Podawaj liczbę trójkątów i czas aktualizacji.
