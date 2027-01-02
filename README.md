# Crown and Blade – plan rozwoju

Dokument roboczy aktualizowany po każdej iteracji. Najnowsze wpisy są na górze każdej sekcji.

Ostatnia aktualizacja: **update238** (2027-01-02)

---

## 1. Aktualny stan gry

Crown and Blade to strategia w duchu Powermongera. Działa na jMonkeyEngine 3.8.1 i Lemur UI, z izometryczną kamerą ortograficzną i figurami z wypiekanego atlasu sprite'ów.

**Świat i mapa**
- Kampania to siatka regionów (mapa świata). Każdy region jest wyspą 513×513 z wysokościami, wilgotnością, biomami i roślinnością.
- Region ma cechy (`RegionTraits`): GAME, WET, OUTLAWS, IRON, HARSH. Zmieniają one pogodę, faunę, bandy i surowce.
- Rzeki (`Rivers`) spływają z gór do morza. Płyną na własnym poziomie, z łagodnymi brzegami i 1–2 brodami na rzekę.
- Przy rzekach są łąki, a pola nad rzeką rodzą ×1.25.
- Wieśniacy budują mosty przez rzeki, odkładając drewno przez kilkadziesiąt dni (update48).
- Zlecenia budowy (update66). W panelu handlu jest przycisk „Opłać budowę” (10 żywności). Wieś od razu dokłada 6 drewna do mostu, grobli albo młyna (w tej kolejności: rozpoczęta budowa, most, grobla, młyn).
  - Przez 30 dni wieś dodaje 0.8 drewna dziennie niezależnie od zapasu i zaczyna budowę już przy 4 mieszkańcach.
  - Bez zlecenia most powstaje po ok. 80 dniach, ze zleceniem po ok. 14 dniach (test `CommissionTest`).
  - Karta wsi pokazuje postęp mostu, grobli i młyna oraz liczbę dni opłaconej pracy.
- Młyny wodne (update65). Duża wieś (min. 8 mieszkańców, 2 pola) z rzeką w zasięgu odkłada 1.2 drewna dziennie do 14 i stawia młyn na brzegu, kołem do wody.
  - Zbiory rolników z młynem są o 20% większe.
  - Młyn ma własny sprite (kamienna podmurówka, strzecha, koło łopatkowe), wiersz na karcie wsi i komunikat z dźwiękiem młotka.
- Jeziora (`Lakes`, update63). W głębokich zagłębieniach terenu z dala od morza jest 1–2 jezior na region. Mają lustro wody na własnym poziomie i płaskie dno.
  - Wsie nad jeziorem mają tam łowiska.
  - Armie muszą je obchodzić, a wylewy podnoszą też poziom jezior.
  - Na początku gry dziennik wymienia każde jezioro z nazwą.
  - Rybacy z łodziami wypływają na środek jeziora, a nad wodą wyskakują ryby (update64).
- Mokradła (`Marshes`, update52) powstają na niskim, płaskim i wilgotnym terenie przy morzu i wzdłuż rzek. Rzeka jest punktem odniesienia na swoim własnym poziomie. Pokrycie zależy od regionu: od 0% do ok. 16% lądu.
  - Na mokradłach marsz jest do 50% wolniejszy. Droga przez bagno to błotnisty trakt: zmniejsza spowolnienie o połowę (do 25%), a trasa po niej jest droższa niż po suchej drodze (update66).
  - Groble (update66). Gdy droga między sąsiednimi wioskami prowadzi przez bagno na co najmniej 5 jednostkach, wieś bliższa bagnu (min. 8 mieszkańców) odkłada 1.2 drewna dziennie. Koszt to 0.7 drewna na jednostkę bagna, od 8 do 28. Potem kładzie groblę z bali.
    - Bagno pod groblą i tuż obok staje się suchym gruntem, więc marsz i trasy są tam jak na zwykłej drodze. Trzcina na grobli zostaje wycięta.
    - Grobla to model 3D z bali w poprzek drogi, z palikami na skrajach. Jest widoczna na minimapie, a gra ogłasza ją komunikatem z dźwiękiem młotka. Karta wsi pokazuje postęp zbierania drewna.
    - Kandydaci są w 3 z 25 regionów, bo drogi zwykle omijają bagna.
  - Trasy omijają bagna (koszt do ×2), a drogi tym bardziej (×4).
  - Nie rosną tam drzewa, a krzaków jest mniej. Rośnie trzcina, nowy gatunek roślinności z 6 stanami sezonowymi.
  - Wioski, domy i pola nie powstają na bagnie.
  - Wieś obok mokradeł latem częściej łapie gorączkę (do ×4), ale ma trzcinę na dachy: dom kosztuje o 35% mniej drewna.
  - Walczący w wodzie po kolana trafia rzadziej i łatwiej obrywa (dotyczy tylko walki wręcz).
  - Na początku gry dziennik podaje, jaką część krainy zajmują mokradła.
- Wrzosowiska (`Moors`, update54): otwarte wyżyny między doliną a skałami, w nieregularnych płatach, od 4% do ok. 15% lądu.
  - Drzew jest o 85% mniej, a krzaków (janowca) więcej.
  - Pastwiska są lepsze: żyzność gleby dla wypasu rośnie z 0.25 do 0.75, a pole na wrzosowisku rośnie o 35% wolniej.
  - Na wzgórzach, skałach i wrzosowiskach leżą głazy (50–220 na region, 4 warianty), a roślinność je omija.
  - Na początku gry dziennik podaje, jaką część krainy zajmują wrzosowiska.
- Las jako teren taktyczny (update56). Osłonę liczy się co dzień z żywych drzew: 0 na otwartym terenie, 1 w gęstym lesie.
  - W gęstym lesie marsz jest o 20% wolniejszy, a trasy go omijają (koszt do ×1.3). Droga przez las znosi oba efekty.
  - Strzały do celu w lesie trafiają do 45% rzadziej.
  - Kto atakuje wręcz z lasu wroga na otwartym terenie, ma +8% do trafienia.
  - Rywal wybiera na zasadzkę najgęstszy las przy wiosce, a bandyci zakładają kryjówki w najgęstszym lesie.
  - Karta terenu pokazuje „Gęsty las” i procent osłony.
- Palenie mostów (update60).
  - Gracz klawiszem X podpala most, przy którym stoi wybrany oddział.
  - Rywal w odwrocie podpala most za sobą, jeśli wróg jest po drugiej stronie rzeki w promieniu 70.
  - Po spaleniu znika pomost, trasy szukają innej przeprawy, a most dymi i płonie przez około minutę. Wieś może z czasem zbudować most od nowa.
- Wiosenne wylewy rzek (`Floods`, update59). Rzeki rosną wiosną od roztopów, a przy ulewach w każdej porze roku poza zimą. W regionie WET wylewy są większe.
  - Woda zajmuje nadrzeczny teren, który leży najniżej względem rzeki: do kilku procent lądu, przy dużych powodziach ok. 9%.
  - W wodzie marsz jest do 55% wolniejszy, a trasy omijają zalany teren.
  - Przy wysokiej wodzie brody są zatopione, więc trasy szukają mostów lub objazdu. Mosty działają dalej.
  - Zalane pola nie rosną i powoli gniją.
  - Tekstura FloodMap w shaderze terenu rysuje brunatną taflę z falowaniem i ciemnym, mokrym brzegiem.
  - Gra ogłasza wylew rzeki i jej powrót do koryta komunikatem.
- Gródki (update58). Armia, która rozbije obóz lub trzyma szyk w ruinach i ma je tylko dla siebie, odbudowuje je w gródek. Ośmiu ludzi potrzebuje ok. 6 dni i zjada przy tym więcej.
  - Gródek ma mury i palisadę: obrońcy właściciela są trafiani o 35% rzadziej i dostają o 30% mniejsze obrażenia.
  - Ranni w obozie w gródku zdrowieją o 55% szybciej.
  - Wioski właściciela w promieniu 100 są wierniejsze.
  - Gródek bez załogi przechodzi bez walki na tego, kto rozbije w nim obóz.
  - Rywale zajmują puste gródki wroga i obozują we własnych.
  - Nad gródkiem powiewa sztandar właściciela, a na minimapie gródek ma kolor frakcji. Gra ogłasza budowę i zdobycie gródka komunikatem.
- Ukrycie w lesie (`Concealment`, update57).
  - Obcy żołnierz w gęstym lesie (osłona ≥ 0.55) znika z widoku gracza: nie ma go na ekranie, na minimapie, nie ma paska zdrowia i nie da się go kliknąć.
  - Widać go dopiero, gdy ktoś gracza (wódz, żołnierz albo jego wioska) podejdzie na 14–19 jednostek, zależnie od gęstości lasu, albo gdy sam zacznie walczyć.
  - Gdy wcześniej niewidoczny oddział wyłoni się w pobliżu, gra ostrzega komunikatem i rogiem.
  - Rywale nie zauważają gracza ukrytego w lesie dalej niż 30 jednostek, chyba że walczy.
  - Od update65 kryje też gęsta trzcina na mokradłach (`Concealment.cover`): rywale szukają tam zasadzek, a bandy zakładają kryjówki.
- Dawne miejsca (`Landmarks`, update53), 3–5 na region:
  - ruiny warowni na najbardziej wybitnym wzgórzu: obrońcy w murach są trafiani o 20% rzadziej i dostają o 15% mniejsze obrażenia;
  - kamienne kręgi na otwartych wyżynach: oddział w obozie lub szyku ma wyższe morale;
  - kapliczka przy drodze między wioskami: wioski w promieniu 80 powoli zyskują lojalność.

  Każde miejsce ma nazwę, kartę po kliknięciu, wpis w dzienniku na starcie i znacznik na minimapie. Roślinność i drogi je omijają.
- Pogoda: deszcz, błoto, susza, pożary (`Wildfire`).
- Pory roku: rok ma 160 dni, w tym 20 dni zimy.
- Ścieżki wydeptują się same (`Tracks`).
- Drogi między wioskami (`Roads`, update49) powstają przy tworzeniu regionu. Omijają strome zbocza, przechodzą przez rzeki brodami, łączą się w trakty i nie zarastają. Na drodze nie rosną drzewa, idzie się po niej o 35% szybciej, a trasy armii i wieśniaków się jej trzymają. Nowy most dostaje własną drogę na drugi brzeg.

**Osady i ekonomia**
- Osady mają ludność, żywność (spichlerz z limitem), drewno, broń, łodzie i lojalność.
- Mieszkańcy pracują: pole, las, polowanie, rybołówstwo, rzemiosło broni.
- Broń i żywność na ziemi (update99) leżą, dopóki ktoś nie podniesie ich celowo.
  - Lewy klik pokazuje kartę przedmiotu. Prawy klik wysyła wodza (`Warband.orderFetch`): gdy dojdzie, podnosi przedmiot, nawet jeśli juki są pełne. Broń trafia do nieuzbrojonych ludzi albo do zapasu.
  - Oddział, który tylko przechodzi po pobojowisku, niczego nie zbiera.
  - Rywale nadal jadą po łupy w pobliżu, ale także celowym rozkazem.
  - Wieśniacy znoszą do wsi już tylko drewno.
  - Nieruszone przedmioty po 30 dniach gniją i rdzewieją w trawie (`Remnants.LOOT_DAYS`).
  - Zimą pole leży pod śniegiem, więc rolnicy zmieniają zajęcie (update93): łowią ryby, gdy wieś ma brzeg, polują, gdy w okolicy jest zwierzyna, albo rąbią drewno. Dzielą się po równo między to, co daje okolica, a wiosną wracają na swoje pola (`Villager.summerJob`, `Settlements.winterTrade`). Zapasy zimą nadal maleją, ale wolniej: w próbie z 2 lat w regionie G1 o ok. 18% zamiast ok. 30%. Pastwisko zostaje przy jednym pasterzu.
  - Kilku rolników na jednym polu pracuje obok siebie, co ok. 2,8 m wzdłuż zagonów, a przy większej liczbie także w kolejnych rzędach (`Settlements.plotSpot`). Rybacy na brzegu wybierają miejsce, z którego łowi najmniej osób, a gdy wszystkie są zajęte, stają kilka kroków obok na suchym gruncie (`Settlements.bankSpot`). W tej samej próbie liczba sytuacji, w których dwie pracujące osoby stały w jednym miejscu, spadła z ok. 51 600 do ok. 960.
- Działa handel, rekrutacja i oddawanie broni.
- Wędrowni kupcy (`Pedlars`, update67). Co 25–40 dni (nie zimą) z krawędzi mapy przychodzi kupiec z mułem jucznym. Niesie 3–5 mieczy i 6–11 sztab żelaza.
  - Odwiedza 2–3 wioski, kolejno najbliższe, i zostaje w każdej na dzień. Potem odchodzi krawędzią mapy najbliższą ostatniej wiosce.
  - W wioskach handluje:
    - sprzedaje żelazo wioskom bez kopalni, które mają go mniej niż 6 (2.5 żywności za sztabę);
    - sprzedaje miecz wiosce, która ma za mało broni (6 żywności);
    - kupuje nadwyżkę wełny.
  - Gracz kupuje miecze dla ludzi bez broni po 10 żywności: podchodzi wodzem i naciska T.
  - Napady na kupca:
    - bandy ruszają na niego z odległości do 170 jednostek;
    - głodny rywal napada go w promieniu 80;
    - gracz napada tylko w postawie agresywnej.
  - Skutki napadu: rabuś zabiera zapasy kupca, jego miecze i 12 żywności. Wioski rabusia tracą 5% lojalności, a następny kupiec przychodzi po 30–45 dniach.
  - Eskorta: armia gracza (min. 3 ludzi) w promieniu 22 chroni kupca, więc nikt go nie rusza. Gdy dotrze pod eskortą do wioski gracza, wioska zyskuje 6% lojalności, a wioska niezależna 10% przekonania do gracza.
  - Muł idzie krokiem dopasowanym do przebytej drogi. Na postoju stoi z podniesionym łbem, a pasie się dopiero po dłuższej przerwie (poprawka w update74).
  - Kupiec ma czerwony strój, własną kartę po kliknięciu i znacznik na minimapie. Gra ogłasza jego przybycie, napad, pochwałę i odejście.
- Ucieczka przed napadem (update62). Na alarm wszyscy, którzy nie walczą, uciekają do gródka swojego pana (do 90 jednostek), a gdy go nie ma, do gęstego lasu po stronie przeciwnej niż napastnik. Dopiero gdy nie ma ani jednego, ani drugiego, zostają na placu. Bandyci zabierają wtedy 35% żywności zamiast 60%. Gracz dostaje komunikat o ucieczce ze swojej wioski.
- Dożynki (update62). Późną jesienią (dni 118–140 roku) wieś z pełnymi spichrzami, bez alarmu i zarazy, raz w roku urządza święto.
  - Wszyscy stają w kręgu wokół dużego ogniska na placu, z poświatą i dymem.
  - Lojalność rośnie o 0.08, a święto zjada 0.6 żywności na mieszkańca.
- Pasterze (update55).
  - Wieś (od 5 mieszkańców), koło której pasie się stado dzikich owiec (co najmniej 4 sztuki w promieniu 110), wysyła jednego drwala lub myśliwego do pilnowania stada.
  - Pasterz przynosi mleko i ser (0.9 żywności na wyprawę). Daje też wełnę: wiosną przy strzyży najwięcej, latem mniej, jesienią mało.
  - Wilki omijają pilnowane stado, a myśliwi go nie ruszają, chyba że wieś głoduje.
  - Gdy stada zabraknie, pasterz wraca do innej pracy.
- Handel wełną (update60). Wieś, która ma ponad 14 wełny, wysyła nadwyżkę do sąsiadów, którym jej brakuje, i bierze za nią żywność. W panelu Handlu w obcej wiosce można kupić płaszcze dla całej armii po 3 żywności za sztukę.
- Wełniane płaszcze (update55): rekrut z wioski z wełną dostaje płaszcz, a przycisk „Broń” rozdaje płaszcze z magazynu wioski. Żołnierz w płaszczu traci zimą połowę zdrowia i jedną trzecią lojalności w porównaniu z resztą. Rywale korzystają z tego tak samo.
- Specjalizacja wiosek (update50): rolnicza, rybacka, myśliwska, drwali, górnicza. Wynika z tego, co wieś faktycznie wytwarza (pamięć ok. 2 miesięcy) na tle całego regionu. Wieś w swoim fachu ma +20% plonu (górnicza +25% rudy), chętniej obsadza ten zawód i wysyła nadwyżki drewna lub żelaza do sąsiadów za żywność. Gdy wieś przestaje się wyróżniać, specjalizacja wygasa.
- Fach wpływa na pobór (update51). Myśliwi z wioski myśliwskiej przychodzą z łukami, a rybacy z rybackiej z oszczepami. Wioska drwali robi włócznie z zapasu drewna, a górnicza miecze z żelaza. Wieś rolnicza może oddać więcej ludzi. Zasada działa tak samo dla gracza i rywali.
- Losowe zdarzenia: zaraza, napady band, wilki.
- Osady mają kolorowe znaczniki stanu na mapie i minimapie (głód, zaraza, napad, bunt).

**Armie i walka**
- `Warband`: wódz, żołnierze, porucznicy, marsz w kolumnie i marsz forsowny.
- Postawy armii: pokojowa, neutralna, agresywna.
- Jest broń, morale, oblężenie osad i zasadzki.
- Bród daje przewagę obrońcy (update48): atakujący stoi w wodzie i ma ×0.8 obrażeń i niższe trafienie, a obrońca na brzegu ma ×1.35.

**AI**
- Rywale (`Rival`): zdobywanie wiosek, zwiadowcy i zasadzki.
- Rywale robią odwrót, leczenie w obozie, rozejmy i koalicje.
- Rywale wykorzystują cechy regionu.
- Słabszy rywal broni przeprawy na swoim brzegu (update48).
- Rywal w przewadze wroga (1.1–3.3×) zajmuje pobliskie ruiny, jeśli zdąży przed wrogiem, i broni się w nich (update53).
- Rywal ceni wyżej wioski górnicze (×1.35) i drwali (×1.1) jako cel podboju (update50).
- Bandy (`Bandits`), zwierzęta (`Fauna`) i porucznicy.

**Grafika i dźwięk**
- Końcowy przebieg obrazu (update68, `DioramaFilter` + `Shaders/Post/Diorama.frag`, FXAA z jme3-effects):
  - efekt „makiety na stole” (tilt-shift). Od update72 rozmywa się tylko wąski pasek przy górnej i dolnej krawędzi ekranu oraz świat daleko poza mapą, a cały teren gry jest ostry;
  - lekkie wyostrzenie środka i wygładzanie krawędzi (FXAA);
  - korekcja barw według pory roku: wiosną i latem ciepłe światło, jesienią złote, zimą chłodne; w deszczu obraz szarzeje;
  - przełącznik efektów pod klawiszem F7 (opis jest na liście klawiszy F2).
- Morze i jeziora (update70):
  - przybój: fale biegną do brzegu wzdłuż linii równej głębokości, stromieją nad płycizną i rozbijają się w poszarpaną pianę;
  - na jeziorach fale są dużo mniejsze, a na rzekach ich nie ma, bo rzeki mają własny nurt;
  - chmury odbijają się na otwartej wodzie jaśniejszymi, wędrującymi plamami.
- Mgła przy ziemi (update70, `mist` w `Clouds.glsllib`, wspólna dla terenu i postaci):
  - ławice mgły dryfują nad krainą i gęstnieją w nisko położonych miejscach (łąki nad rzeką, wybrzeże);
  - najgęstsza jesienią, potem zimą, słabsza wiosną, latem jej nie ma; po deszczu rośnie;
  - zawsze tylko welon: teren i jednostki są przez nią widoczne.
- Wiatr (update72):
  - drzewa i krzewy kołyszą się: wierzchołek się wygina, a pień stoi; każda roślina ma własne tempo, a porywy przetaczają się przez krainę (`SWAY` w `Sprite.vert`, `Sprites.swayMaterial`, `FrameBatch` z wysokością rogów w `TexCoord2`);
  - po łąkach przetaczają się łagodne fale jaśniejszej i ciemniejszej zieleni (shader terenu);
  - siła wiatru jest ta sama co dla dymu z kominów: słaba latem, silniejsza jesienią, w deszczu i śnieżycy.
- Rzeki (update69):
  - brzegi są gładką linią: woda jest tam, gdzie teren leży poniżej poziomu rzeki (`BattleMap.waterLevelAt`), a nie w obrysie wierzchołków koryta;
  - dno koryta łagodnie wznosi się do brzegu, a zbocza doliny przechodzą płynnie we wzgórza, więc zniknęły ząbkowane ściany wzdłuż siatki;
  - bród to sucha mielizna, która łagodnie schodzi do głębi po obu stronach;
  - nurt: smugi i płatki piany płyną w dół rzeki, szybciej w głębokim środku (mapa kierunków `FlowTexture`, `HAS_FLOW` w shaderze terenu);
  - rozlewisko podczas wezbrania wygląda jak mętna woda z odbiciem nieba i pasem piany na skraju, a nie szara plama.
- Z bliska każdy grunt ma ziarno i drobną rzeźbę (update68). Goła ziemia i piasek mają kamyki, a wrzos ciemne kępy i różowe kwiaty.
- Teren jest wypiekany do tekstury z shaderem: mokro, deszcz, ślady.
- Dym, iskry, poświata i pył.
- Animowane figury: 16 klatek na 8 kierunków.
- Mosty są modelem 3D (`BridgeMesh`, od update195 z shaderem drewna).
- Drogi widać na terenie (z kałużami po deszczu) i na minimapie.
- Wrzos w teksturze terenu: purpurowo-brązowe kępy z kwitnącymi płatami. Na minimapie mają osobny kolor. Głazy to sprite'y z porostami (update54).
- Duszki 3D ruin, kamiennego kręgu i kapliczki w atlasie (`Structures.ruin/stones/shrine`, update53).
- Mokradła w teksturze terenu: oliwkowa turzyca w kępach, ciemne torfowe oczka z odbiciem nieba i obwódką błota. Na minimapie mają osobny kolor (update52).
- Tabliczka z symbolem fachu (snop, ryba, łuk, topór, kilof) wisi nad każdą wyspecjalizowaną wioską, pod znacznikami kłopotów (update51).
- Proceduralne dźwięki (`Sfx`) i ambient.
- Cykady latem (update73) są syntezowane na wzór nagrania terenowego dostarczonego przez autora (`Summer.ogg`). Odtwarzają jego cechy zmierzone na spektrogramie:
  - pulsowanie ok. 6 razy na sekundę, głośno przez nieco ponad połowę taktu;
  - w każdym takcie ok. 200 kliknięć tymbalu na sekundę, więc słychać brzęczenie, a nie gwizd;
  - każde kliknięcie rezonuje w paśmie 3,5–5 kHz, słabiej przy 2,7 kHz i do 7 kHz.
  - Śpiewa 6 owadów we wspólnym takcie, a dwa z nich powoli rozjeżdżają się w czasie. Pętla trwa 20 s i nie ma słyszalnego szwu. Cykady są też nieco głośniejsze niż wcześniej.
- Echo od zboczy i klifów (update87). Co 0,4 s `Echoes.survey` sprawdza teren wokół środka widoku. Idzie 16 kierunkami do 170 m, aż trafi na stromą ścianę wyraźnie wyżej niż słuchacz (co najmniej 12 m wyżej i co najmniej 3 m wzrostu na 5 m drogi).
  - Zostają najwyżej dwie najsilniejsze ściany. Wyższa i bliższa ściana odpowiada głośniej, a opóźnienie to droga tam i z powrotem przy 343 m/s.
  - Gdy dwie ściany stoją naprzeciw siebie (dolina), dźwięk odbija się jeszcze raz, ciszej i później.
  - Echo mają głośne, ostre dźwięki: szczęk broni, topór, młot, róg, wycie, szczekanie, łoskot, krzyk, wiwat i krakanie. Szelesty, plusk i trzepot skrzydeł echa nie mają.
  - Odbity dźwięk to osobna wersja tego samego dźwięku (`Sfx.wet`): bez wysokich tonów (filtr ok. 1,4 kHz) i z rozmytym atakiem, jak oddaje go skała i darń. Dochodzi głównie od strony ściany.
  - Na otwartej równinie i nad morzem nic nie odpowiada. W próbie 10 regionów echo było w 7–45% miejsc na lądzie, wyraźne głównie w regionach górzystych.
- Kroki oddziału zależne od podłoża (update95). Pięć pętli marszu (`Ambience.Ground`), które przenikają się przy zmianie gruntu i mają wyrównaną głośność:
  - trawa: miękkie stąpnięcia i brzęk ekwipunku;
  - błoto: głuche plaśnięcie i mlaśnięcie wyciąganego buta;
  - bruk, most i grobla: twarde obcasy i dzwonienie ćwieków;
  - śnieg: chrzęst drobnych ziaren;
  - bród: chlupot nóg w wodzie i plusk.
  Grunt pod wodzem rozpoznaje `BattleState.groundUnder`: most, grobla lub bruk placu to bruk; płycizna i bród to woda; śnieg, gdy leży pokrywa; błoto na bagnie i po deszczu; w pozostałych przypadkach trawa.
- Pogłos w lesie (update94). W gęstym lesie każdy dźwięk w świecie gry, czyli topór, krzyk czy szczęk broni, ma krótki, miękki ogon, który znika w pół sekundy. Las nie ma jednej ściany, która by odpowiadała echem; to setki pni i gałęzi tuż obok.
  - Ogon to osobna wersja dźwięku (`Sfx.woods`): stłumione wysokie tony (filtr ok. 2,3 kHz) i 60 rozproszonych odbić w pierwszych 0,45 s, coraz rzadszych i cichszych.
  - Siłę ustala `BattleState.surveyPlace` z gęstości lasu w promieniu ok. 9 m od środka widoku (`Sfx.setForest`). Pojedyncze drzewa nie dają nic; potrzebny jest las.
  - W próbie 5 regionów ogon słychać w 23–48% miejsc na lądzie, wyraźnie w 9–31%.
- Trzecia warstwa muzyki bitwy (update98): `Music.Track.FRAY`. Ma to samo tempo i długość co warstwa wojenna i startuje z nią w takt.
  - Wielkie bębny bijące na każdą miarę, z zagęszczeniem w ostatnim takcie każdej frazy.
  - Rogi powtarzające krótko jeden niski dźwięk na słabe części taktu.
  - Uderzenie talerza na początku każdej frazy.
  - Muzyka narasta trzystopniowo: spokojna muzyka pola, przy pierwszych starciach bębny warstwy wojennej, a przy zaciętej walce (natężenie od 0,45) dochodzą wielkie bębny, w pełni przy ok. 0,85.
- Muzyka pór roku (update78): każda pora roku ma w bitwie własną muzykę pola, w tym samym tempie i długości co warstwa wojenna, więc bębny nadal wchodzą w takt:
  - wiosna: skala miksolidyjska (jaśniejsza), falujące arpeggia harfy, lekki bęben i flet prosty o oktawę wyżej;
  - lato: dotychczasowa muzyka pola (lutnia i flet, skala dorycka);
  - jesień: skala eolska (ciemniejsza), wolna lutnia na ćwierćnutach, mocniejszy bordun, niska melodia długich nut;
  - zima: niemal bez ruchu, zimny niski bordun i pojedyncze dźwięki jak dzwonki z cichymi odpowiedziami;
  - przy zmianie pory roku muzyka płynnie przechodzi w nową, a utwór dla nowej pory komponuje się w tle przy pierwszej potrzebie.
- Pożary (update76):
  - płonący dach ma sześć języków ognia, które podskakują i opadają, każdy w swoim rytmie;
  - nad pożarem unosi się gruby czarny słup dymu i obok drugi, brunatny. Dym zaczyna się przed dachem, więc obrazek domu go nie zasłania (wcześniej dym był prawie niewidoczny);
  - z ognia lecą żarzące się iskry, które wiatr unosi i niesie, a stygnąc, czerwienieją (`Sparks.ember`);
  - mocniejsza, migocząca łuna na ziemi wokół płonącego domu;
  - trzask ognia słychać w pobliżu płonących domów, tak jak przy ognisku obozowym.
- Obrys (update75): gdy oddział gracza jest zaznaczony, jego ludzie i wódz mają jasną obwódkę, widoczną także z daleka i w tłumie walki (`Sprite.frag`, alfa ≥ 3 w kolorze wierzchołka, `FrameBatch.markLast`, `WorldSprites.setOutlined`).
- Panorama dźwięku (update75): pętle otoczenia (morze, rzeka, las, mokradła, wieś) i zgiełk bitwy dochodzą z tej strony ekranu, po której są. Morze po lewej słychać z lewej, a bitwę z kierunku, w którym trwają starcia.
- Płaszcze (update74): żołnierz z płaszczem w statystykach nosi go też na sobie. Brązowa wełniana peleryna okrywa barki i plecy aż do kolan, ma kaptur i zapinkę (osobne klatki `Figure.Body.CLOAKED`).
- Smugi strzał (update74): za lecącą strzałą ciągną się dwa jasne, coraz krótsze ślady.
- Trafienie w walce (update73): trafiona postać na chwilę jaśnieje (`Unit.flash`, alfa powyżej 1 w `Sprite.frag`). Tam, gdzie żołnierze się starli, spod nóg unosi się kurz.
- Dźwięk miejsca (update71): `BattleState.surveyPlace` kilka razy na sekundę bada teren w kadrze, a `Ambience` miesza pętle według tego, co widać:
  - przybój tam, gdzie morze styka się z lądem (fale z narastaniem, uderzeniem i szumem cofającej się wody), ciszej nad otwartym morzem, głośniej w sztormie;
  - szum rzeki z bulgotaniem wody na kamieniach;
  - szelest liści w lesie z rzadkim skrzypnięciem gałęzi, słabszy zimą, mocniejszy na wietrze;
  - żaby na mokradłach wiosną i latem, głośniejsze w deszczu;
  - gwar wsi z niewyraźnymi głosami i turkotem wozu, a do tego pojedyncze dźwięki: topór, młotek i szczekanie psa (nowy `Sfx.Cue.BARK`);
  - drobne dźwięki wymagają przybliżenia, morze słychać też z wysoka.

**Postacie (update81)**
- Ludzie są rysowani w skali 1,7 zamiast 1,3, a zwierzęta 1,25 raza większe (`WorldSprites.FIGURE_SCALE`, `ANIMAL_SCALE`). Tak jak w Stronghold i Age of Empires, człowiek sięga mniej więcej okapu chaty. Odstępy w szyku, w kręgu przy ognisku i wokół wodza są odpowiednio większe (`Warband.RANK_SPACING`, `LANE_SPACING`).
- Ludzie i zwierzęta mają przy wypiekaniu ciemny kontur grubości 1,6 piksela atlasu, poza sylwetką i zabarwiony kolorem części, którą obrysowuje (`Raster.outline`, `Sprites.CONTOUR`).
- Ostrzejsze światło (`Raster.punch`): mniej światła rozproszonego, więcej słońca i mniejszy, słabszy połysk metalu. Postać ma stronę jasną i cienistą, a hełmy nie świecą już na biało.
- Zwierzęta (owce, wilki, jelenie, muł) są wypiekane w gęstości postaci (32 piksele na jednostkę).
- `Sprite.frag` próbkuje atlas z ujemnym przesunięciem poziomu mipmap (`SHARPEN_BIAS`), więc pomniejszone sprite'y nie rozmywają się.
- Suknie wieśniaczek (update82) sięgają kostek i kończą się płaskim rąbkiem tuż nad ziemią. Nogi nie są rysowane, więc spod sukni widać tylko buty, także w kroku. Na siedząco suknia i fartuch leżą na kolanach i opadają na łydki (`Figure.render`).
- Atlas nadal mieści się na 3 stronach. Pierwsze wypiekanie po zmianie trwa ok. 63 s zamiast 60 s na 2 rdzeniach.

**Mapa świata i ekran tytułowy (update85)**
- Mapa kampanii rysowana jest własnym shaderem (`MatDefs/Gui/WorldMap.j3md`, `Shaders/Gui/WorldMap.frag`). Pergamin pozostaje spod spodu, a nad nim jest ta sama pogoda co w bitwie (wspólne `Clouds.glsllib`):
  - morze w poznanych regionach faluje, błyszczy i ma przybój przy brzegu;
  - po całej mapie suną cienie chmur;
  - nad nieznanymi regionami zamiast płaskiej sepii przesuwa się powoli mgła z przerwami, przez które widać wyblakłą mapę; mgła rzednie przy granicy poznanych ziem i nie zakrywa ramy arkusza;
  - całość przechodzi przez ten sam `grade()` co bitwa.
- Maskę wody i nieznanych ziem maluje `WorldMapArt.paintMask` (granice regionów rozmyte). Cieniowanie wzgórz jest łagodniejsze, a w nieznanych ziemiach ledwie zaznaczone, więc mapa nie wygląda jak zmięty papier.
- Menu na dębowej desce (update86): menu tytułowe, jego podmenu (dźwięk, wczytywanie, licencje) i menu pauzy w grze wiszą na desce z dębowych klepek ze złotą listwą i żelaznymi nitami (`MenuPlaque`, rysowana w kodzie, nine-slice, więc ramka nie rozciąga się z wysokością menu). Przyciski mają ikony jak panel rozkazów: korona przy nowej grze, zwój przy wczytywaniu i zapisie, róg przy dźwięku, nuta przy muzyce, drzwi przy wyjściu, księga przy licencjach, strzałki przy nawigacji. W jednej kolumnie przyciski mają równą szerokość.
- Ekran tytułowy i tło mapy: w dolinach między pasmami leży i powoli płynie mgła w barwach zmierzchu (`Shaders/Gui/TitleMist.frag`), przez którą prześwitują zamek i świerki.

**Zdobycie wioski (update101)**
- Gdy wieś się poddaje, nowy pan od razu ją oznacza:
  - jego chorągiew przez 2 s wjeżdża na maszt;
  - na dachach kolejnych chat, jedna po drugiej, pojawiają się proporce w jego barwach;
  - po ok. 25 s proporce są zdejmowane wszystkie naraz.
  Mechanizm to `WorldSprites.celebrate` i działa dla każdego zdobywcy.
- Gdy wieś zdobywa gracz, z miejsca zdobycia słychać krótki zew rogów z uderzeniem bębna (`Sfx.Cue.CAPTURE`, z echem w górach) i wiwat. Pełna fanfara zostaje dla zwycięstwa w regionie.

**Przemarsz na mapie świata (update102)**
- Wybór regionu nie przenosi od razu do bitwy. Chorągiewka w barwach gracza wyrusza z najbliższego zdobytego regionu (przy pierwszym regionie: od brzegu mapy) i w ok. 1,8 s przechodzi łukiem do celu, zostawiając kropkowany szlak jak na starej mapie. Na start gra róg, na koniec uderza bęben, potem ładuje się bitwa.
- Kliknięcie w trakcie pomija przemarsz. Na pasku stanu widać „Przemarsz do …”.

**Wkroczenie do regionu (update103)**
- Na początku bitwy drużyna nie czeka już rozbita w obozie. Wkracza kolumną, parami za wodzem, ok. 55 jednostek od miejsca obozu (albo od brzegu mapy, jeśli jest bliżej) i to od strony, z której przyszła chorągiewka na mapie świata (`Campaign.approach`, ten sam kierunek dla mapy świata i bitwy). Marsz trwa ok. 2 dni gry (~16 s przy tempie x1).
- Na miejscu sama rozbija obóz i rozpala ognisko. Każdy inny rozkaz po drodze przerywa wkroczenie (`Region.marchIn`, `Warband.headingFor`).

**Odejście ze zdobytego regionu (update104)**
- Po zwycięstwie drużyna formuje kolumnę i maszeruje do najbliższego brzegu mapy (`Region.marchOut`), a w tym czasie widać podsumowanie.
- Pierwsze kliknięcie albo Enter zdejmuje podsumowanie: kamera przez ok. 2,6 s idzie za kolumną, lekko się przybliżając, i dopiero potem przechodzi na mapę świata. Drugie kliknięcie pomija ten krok.
- Na mapie świata chorągiew zdobytego regionu spada z góry na jego pole: najpierw duża, potem maleje, przy lądowaniu uderza bęben, chorągiew lekko się odbija i unosi się pierścień kurzu. Przez ten czas mapa nie przyjmuje wyboru. Mechanizm: `WorldMapState(campaign, landed)` i `WorldMapArt.paint(..., noBanner)`.

**Odsłanianie regionów (update105)**
- Gdy chorągiew wyląduje, regiony otwarte przez podbój wyłaniają się spod mgły w ok. 2,8 s: mgła rozrywa się płatami jak bank chmur na wietrze, a sepia przechodzi w kolor, plama po plamie. Towarzyszy temu podmuch wiatru (`Sfx.Cue.GUST`).
- Technicznie `WorldMap.frag` (define `REVEAL`) miesza starą mapę i jej maskę z nową według szumu. Starą mapę daje `Campaign.before(region)`, czyli kampania bez ostatniego podboju.
- Nazwa i znaczniki zdobytego regionu znikają spod spadającej chorągwi.

**Karta regionu (update106)**
- Po najechaniu na otwarty region po prawej stronie mapy świata pojawia się karta na dębowej desce (`RegionCard`). Pokazuje:
  - miniaturę terenu regionu w pełnym kolorze (`WorldMapArt.regionPreview`);
  - liczbę wiosek i rodów rywali;
  - trudność słownie;
  - udział wody, lasów i wzgórz;
  - każdą cechę regionu z ikoną, nazwą i opisem.
- Region podbity dostaje kartę z dopiskiem „twoja ziemia”, a zablokowany nie dostaje karty.

**Ekran ładowania bitwy (update107)**
- Region nie buduje się już w jednej zamrożonej klatce na mapie świata. `BattleState` buduje go w czterech etapach, po jednym na klatkę:
  1. ziemie i osady;
  2. teren;
  3. lasy i zwierzyna;
  4. drużyna i interfejs.
- W tym czasie widać ekran ładowania (`LoadingScreen`): wieczorne niebo z ekranu tytułowego, a na dębowej desce nazwę regionu, miniaturę jego terenu i cechy z opisem.
- Pod deską jest pasek postępu, który napełnia się według zmierzonego udziału etapów (22/58/15/5%), i napis, co się właśnie dzieje (`load.*` w 10 językach).
- Klawisze i mysz podpinają się dopiero po zbudowaniu regionu.
- update108: malowanie tekstury terenu (ok. 50% czekania) idzie pasami po 160 wierszy na klatkę (`TerrainTexture.Painter`, `TerrainMesh.painter` / `build(..., rgba, size)`), więc pasek rośnie płynnie przez kilkanaście klatek.
  - Etapy: ziemie i osady → cienie wzgórz → kształtowanie terenu (pasami) → drogi i nurt rzek → lasy i zwierzyna → drużyna.
  - `BattleState.isLoading()` mówi, czy bitwa jeszcze się buduje (używają go testy headless).
- update110: pod paskiem postępu wyświetla się losowa porada z rozgrywki (`loadtip.1`–`loadtip.12` w 10 językach), zmieniana co 4,5 s według zegara rzeczywistego. Porady dotyczą m.in. obozu, brodów, marszu forsownego, zbierania łupów, głodu i dezercji, deszczu, kamiennych kręgów, poruczników, weteranów, postaw, gołębi i warunku zwycięstwa.
- update109: przy wczytywaniu zapisanej bitwy deska pokazuje pod miniaturą stan z zapisu: datę (rok, pora roku, dzień), podbój w % wobec progu zwycięstwa, wioski pod sztandarem gracza oraz liczbę ludzi i żywność drużyny (`load.saved`, `load.savedband`).

**Przelot kamery na starcie (update111)**
- Nowa bitwa otwiera się widokiem całego regionu z wysoka. W ok. 2,4 s kamera opada na drużynę gracza: zoom maleje po krzywej logarytmicznej, a widok przesuwa się nad drużynę, więc ta ląduje na środku.
- Każdy klawisz, klik albo kółko myszy od razu kończy przelot, a to naciśnięcie nie wywołuje nic więcej. Wczytana bitwa przelotu nie ma.
- update112: w czasie przelotu nad wioskami unoszą się ich nazwy na półprzezroczystych tabliczkach, w rozjaśnionych barwach właścicieli. Pojawiają się w pierwszych chwilach, gasną, gdy kamera schodzi nisko, i znikają przy lądowaniu albo pominięciu przelotu. Nie wchodzą na dok ani na górny pasek.
- update113: dźwięk przelotu. Przelot zaczyna się powiewem `GUST`. `Ambience.setAltitude` podbija wiatr i podnosi jego ton na wysokości, a wycisza ziemię (morze, rzekę, liście, żaby, wieś, cykady, ognisko). W miarę opadania kamery wiatr słabnie i ziemia narasta. Na czas przelotu i 1,5 s po nim miks reaguje szybciej, żeby nadążał za kamerą. Pomiar: wiatr 0,145 → 0,065, a morze i ognisko od zera do pełnego poziomu przy lądowaniu.
- Poprawka błędu z update97: strzała myśliwego do zwierzyny nie ma strzelca, a zdarzenie `IMPACT` odwoływało się do jego frakcji, co kończyło się `NullPointerException` w `Conflict.advance`.

**Muzyka mapy rośnie z kampanią (update114)**
- Do tematu mapy świata (dron, harfa, melodia) dochodzą kolejne głosy, wszystkie w jego tempie, długości i na jego akordach (`Music.Track.MAP_DRUMS`, `MAP_LUTE`, `MAP_HORNS`):
  - od 2 podbitych regionów: procesyjny bęben;
  - od 6: lutnia;
  - od 15: rogi co cztery takty.
- Warstwy startują równo z tematem (`setTimeOffset`). Nowy głos wchodzi płynnie w ciągu 2,2 s, akurat gdy na mapie spada chorągiew.
- Temat lekko ścisza się z każdym głosem, żeby pełny miks mniej się spiętrzał (szczyt sumy 1,1-1,25 przy muzyce na 100%, ok. 0,75 przy domyślnych 60%). `Soundtrack.setProgress` ustawia `WorldMapState`.

**Fraza zwycięstwa po zdobyciu wioski (update115)**
- Gdy gracz zdobędzie wioskę, na najbliższej kresce taktowej muzyki pola rozbrzmiewa raz cztery takty w jasnej, durowej skali mixolidyjskiej, na początku i końcu wspólnego tematu (od update156): harfa, wysoka melodia, lekki bęben i zew rogów (`Music.Track.TRIUMPH`, `Soundtrack.triumph()`).
- Muzyka pola i warstwa wojenna cichną na ten czas do 18%, żeby ich mollowa tercja nie gryzła się z durową, a potem wracają w porze roku. Kolejna fraza nie nachodzi na trwającą.

**Fraza straty wioski (update116)**
- Utrata wioski gracza ma swój odpowiednik frazy zwycięstwa (`Music.Track.LAMENT`, `Soundtrack.lament()`): cztery takty w ciemnej skali eolskiej (moll) na początku i końcu wspólnego tematu (od update156). Gra je niska melodia nad ciężkim dronem, wolna lutnia i stłumiony bęben, na najbliższej kresce taktowej muzyki pola.
- Fraza gra, gdy wioskę gracza zdobędzie rywal, gdy przejdzie do niego pusta albo gdy się zbuntuje. Zdarzenia mają teraz pole `Event.from` (poprzedni właściciel). Bunt zapamiętuje go w `Settlement.revoltedFrom` (transient).
- Zajęcie pustej wioski przez gracza (`JOINED`) również gra frazę zwycięstwa.

**Dzwony alarmowe wiosek (update117)**
- Zaatakowana wioska bije w dzwon (`Sfx.Cue.BELL`, brąz: ton bazowy, ton uderzenia, nieharmoniczne alikwoty i stuk serca o krawędź; 4 warianty lekko rozstrojone względem siebie).
- Najpierw są to pojedyncze uderzenia co 2,4 s, a w miarę zbierania się milicji coraz szybsze, aż do 0,7 s.
- Dźwięk pochodzi z kierunku wioski, odbija się od zboczy jak róg i niesie się ok. dwa razy dalej niż odgłos walki. Często to pierwsza wieść, że rywal jest u bram.
- update118: gdy dzwoni wioska gracza poza kadrem, na krawędzi ekranu pojawia się znacznik (`AlarmMarkers`). Jest to krążek w barwie wioski z kołyszącym się dzwonem (nowa ikona `StatIcons.Icon.BELL`) i grotem wskazującym kierunek, na linii od środka widoku do wioski.
  - Znacznik nie wchodzi na dok ani na górny pasek. Naraz są najwyżej 4 znaczniki, chowają się w czasie przelotu i po końcu bitwy.
  - Kliknięcie znacznika przenosi tam kamerę.
- update119: każde uderzenie dzwonu w wiosce gracza daje czerwony, pulsujący pierścień na minimapie, niezależnie od położenia kamery. Pierwsze uderzenie dodaje do kroniki wpis z nazwą napastnika („Goldford bije w dzwon: u bram stoi Sigurd the Bold!”, `msg.alarm` w 10 językach). Kliknięcie wpisu przenosi kamerę do wioski.
- update120: rozkaz „Na pomoc” (klawisz **V**). Drużyna pod rozkazami rusza do wioski gracza, która najpóźniej zaczęła bić w dzwon (a jeśli ta już ucichła, to do najbliższej wciąż dzwoniącej), i atakuje napastnika u jej bram. Gdy napastnika już nie ma, po prostu idzie do wioski.
  - Rozkaz stawia znacznik na mapie, gra róg i dodaje wpis do kroniki. Gdy żadna wioska nie dzwoni, kronika to mówi.
  - Klawisz V jest na liście klawiszy (F2). Nowe teksty `help.rescue`, `msg.rescue` i `msg.norescue` są w 10 językach.
- update121: odsiecz popłaca. Gdy oblężenie wioski gracza się skończy (napastnik zginął, zawrócił albo ucieka), a w promieniu 30 jednostek od jej murów stoi drużyna gracza, wioska zyskuje +0,12 lojalności (`Conflict.relieved`, zdarzenie `RELIEVED`). Nad dachami podnoszą się chorągwie, słychać wiwaty, a starszyzna dziękuje w kronice (`msg.relieved` w 10 językach). Bez drużyny gracza w pobliżu nagrody nie ma.
- update122: wdzięczność. Po odsieczy wioska przez 6 dni gry (`Settlement.gratitudeDays`) oddaje ochotników bez utraty lojalności. Normalnie każdy rekrut kosztuje 0,04 lojalności. Karta wioski pokazuje „Wdzięczność za odsiecz: ochotnicy bez urazy jeszcze N dni”, a rekrutacja w tym czasie dodaje wpis w kronice. Wdzięczność znika, gdy wioska zmieni pana. Stare zapisy wczytują się z wartością 0.
- update123: pamięć porażki. Ród, którego oblężenie wioski gracza zostało odparte odsieczą, przez 4 dni gry nie wybiera tej wioski na cel i szuka łatwiejszego (`Settlement.repulsed` / `repulsedDays`, filtr w wyborze ofiary w `Rival`). Karta wioski pokazuje „Odparty: Czerwony Ród trzyma się z dala jeszcze N dni” (`stats.repulsed` w 10 językach).
- Liczony w sekundach rzeczywistych: przy szybkim tempie gry nie zamienia się w terkot. Nie dzwoni przy pauzie. Naraz biją najwyżej dwa dzwony.

**Ogień rysowany shaderem (update126)**
- Płonące dachy, drzewa i mosty, ogniska obozu i ognisko dożynkowe nie są już wypiekanymi klatkami sprite'ów (12 klatek/s, krawędź z ditheringu). Rysuje je nowy shader: `render/Flames.java`, `MatDefs/Flame.j3md`, `Shaders/Flame.vert/frag`.
- Każdy język ognia to quad zwrócony do kamery, z kroplą płomienia, której brzeg rwie szum wznoszący się przez płomień. Język faluje mocniej u szczytu niż u nasady, ma przerwy wyżej i wygasa na czubku zamiast urywać się linią. Kolor przechodzi od białożółtego u nasady przez pomarańcz do czerwieni.
- Mieszanie z premultiplikacją: chłodniejsza część zakrywa tło, a gorący rdzeń częściowo się do niego dodaje, więc ogień jest czytelny i nad słonecznym dachem, i nocą. Rysowany jest po dymie (kubełek Translucent), żeby własny czarny dym go nie przygasił.
- Płonący dom ma 6 języków rozłożonych wzdłuż dachu tak, jak widzi go ekran. Płonący most dostał wreszcie płomienie: wcześniej miał tylko dym i poświatę.
- Cały ogień to jedna siatka i jedno wywołanie rysowania.

**Gorące powietrze, żar i rozpalanie się ognia (update127)**
- Falowanie powietrza: obraz nad ogniem drży o 1-4 piksele w kolumnie unoszącej się nad płomieniami (`shimmer` w `Shaders/Post/Diorama.frag`, define `HEAT`). `Flames.hotAir` zgłasza źródła, a `DioramaFilter.preFrame` wybiera 8 najsilniejszych w kadrze. Bez ognia shader nie zawiera tego kodu. Efekt wyłącza się razem z resztą efektów obrazu.
- Żar: iskry z ognia rysuje shader ognia (`Flames.embers`) jako krótkie smugi w miękkiej poświacie, stygnące od żółci do czerwieni. Są funkcją czasu, więc ich liczba nie zależy już od liczby klatek na sekundę. Mają go też drzewa, mosty i ogniska, a nie tylko domy. `Sparks` obsługuje odtąd wyłącznie iskry ze stali.
- Rozpalanie i dogasanie: dom zajmuje się ogniem w ok. 2 s, ostatniego dnia pali się niżej, a po spaleniu płomienie opadają nad ruiną zamiast zniknąć. Ogień na drzewie wspina się od pnia do korony.
- Wiatr pochyla płomienie w tę samą stronę co dym.
- Poprawka błędu z update126: ogień rysował się po filtrach obrazu, bez głębi sceny, więc prześwitywał przez wzgórza i domy. Teraz przechodzi przez `TranslucentBucketFilter`, czyli jest zasłaniany, wygładzany i korygowany barwnie jak reszta sceny.
- Płonące drzewa poza kadrem nie zajmują miejsca w siatce płomieni.

**Dym rysowany shaderem (update128)**
- Dym z kominów, ognisk i pożarów rysuje shader (`MatDefs/Smoke.j3md`, `Shaders/Smoke.vert/frag`), a nie gładkie krążki. Szum wgryza się w brzeg kłębu coraz mocniej z wiekiem, więc słup się rwie. Kłęby obracają się powoli i mają jaśniejszą stronę od słońca, a nad ogniem świecą od spodu światłem płomieni.
- Czarny dym jest czarny. Kolor szedł do shadera bez przeliczenia na przestrzeń liniową, więc „prawie czerń” 0.18 wychodziła na ekranie jako średnia szarość (ok. 118/255) i dymu nad pożarem prawie nie było widać. Teraz `Smoke.linear` go przelicza, a parametr `grey` oznacza jasność na ekranie.
- Dym nad płonącym domem jest gęstszy (15 i 10 kłębów w dwóch słupach) i rzednie dopiero u góry.
- Zmiana wiatru nie szarpie już dymem. Dym ma własny zegar, który przyrasta co klatkę. Wcześniej faza była iloczynem czasu bitwy i prędkości, więc im dłużej trwała bitwa, tym mocniej słupy przyspieszały przy każdej zmianie wiatru.
- Limit 60 dymiących drzew liczy drzewa w kadrze, a nie pierwsze na liście pożaru.

**Światło i ruch całej sceny (update129)**
- Obraz bitwy zachowuje światło jaśniejsze niż biel (bufor zmiennoprzecinkowy z `FilterPostProcessor`). Rdzeń płomieni, żar, iskry i odblaski na wodzie przekraczają biel, a `SoftBloomFilter` z jme3-effects rozlewa ich blask na otoczenie. Krzywa tonów w `Diorama.frag` zmienia tylko to, co jest powyżej 0,8 bieli.
- Cień w zakamarkach: `ContactFilter` (`Shaders/Post/Contact.frag`) przyciemnia styk ścian z ziemią, wnętrze lasu i szczeliny w skałach. Liczy go z samej głębi, z par próbek po przeciwnych stronach piksela, więc płaski i pochyły teren zostaje czysty. `SSAOFilter` z jME się tu nie nadaje, bo wymaga normalnych, których billboardy nie mają.
- Gęstszy ruch: chód, noszenie, praca i walka mają 20 klatek na cykl zamiast 12, śmierć 16 zamiast 10, chód zwierząt 16 zamiast 8, lot ptaków 12 zamiast 6. Tempo ruchu się nie zmienia. Animacje zwierząt mają teraz `cycle` osobno od `frames`, jak postacie.
- Ludzie i zwierzęta obracają się przez kierunki pośrednie (`Unit.turn`, pół obrotu w ok. 0,2 s), a nie przeskokiem. Padające zwierzę przewraca się z przyspieszeniem i lekko odbija od ziemi.
- Kurz i śnieg spod nóg rysuje shader dymu. Liście i odłamki mają kolory przeliczone na przestrzeń liniową, więc nie są już wyblakłe.
- Sprite'y wypiekają się od nowa przy pierwszym uruchomieniu (o ok. 45% dłużej niż dotąd), a atlas ma 4 strony zamiast 3. Bloom i cień wyłącza ta sama opcja co resztę efektów obrazu.

**Wici: stosy sygnałowe na wzgórzach (update130, `Beacons`)**
- **Świat:** w regionie jest zwykle 3–5 stosów na wzgórzach (nowy rodzaj miejsca `Landmarks.Kind.BEACON`), najchętniej tam, skąd widać następny. Starsze zapisy dostają je przy wczytaniu.
- **Osady:** stosem opiekuje się najbliższa wioska (do 130 jednostek) i to jej pan jest jego właścicielem. Pełny stos to dwa ładunki po 3 drewna. Po spaleniu trzeba go ułożyć od nowa. Bez opiekuna drewno gnije.
- **Mieszkańcy:** ktoś, kto właśnie wrócił do wsi z ładunkiem, bierze drewno, niesie je na wzgórze, układa i wraca (`Villager.stoking`).
- **Alarm:** straż widzi na 95 jednostek, o ile teren nie zasłania. Zapala stos, gdy wrogie wojsko idzie na wioskę jej pana albo maszeruje w postawie agresywnej. Wojsk w gęstym lesie nie widzi. Kolejne stosy tego samego pana odpowiadają ogniem (do 280 jednostek, przy wolnej linii widoku).
- **Skutek:** wioski do 140 jednostek są czujne przez 4 dni. Dzwon bije tam z odległości większej o 50 jednostek, obrońcy są trafiani o 12% rzadziej i biją o 12% mocniej.
- **Rywale:** liczą obronę ostrzeganej wioski jako o 20% większą. Gdy stos leży niedaleko trasy, najpierw idą go rozrzucić (`Rival.silence`). Na znak własnych wici ruszają bronić wioski, zanim zacznie się oblężenie.
- **Gracz:** wódz przy własnym gotowym stosie zapala go klawiszem X. Wszyscy porucznicy ruszają do niego, a okoliczne wioski są czujne. Cudzy stos rozrzuca, podchodząc na 7 jednostek w postawie neutralnej.
- **Karta wioski** pokazuje siłę obrony tak, jak widzi ją rywal (`Landmarks.defence`), i ile dni wioska pozostanie czujna.
- **Obraz i dźwięk:** trzy stany stosu, wysoki ogień z żarem i słupem dymu, róg i trzask ognia, pulsujący znak na minimapie.
- **Próby:** w 5 regionach przez 160 dni było po 1–3 alarmy, a ostrzeżone wioski miały 1,5–3,5 dnia wyprzedzenia. W 36 regionach po 320 dni średnia ludność to 128 wobec 132 przed zmianą, czyli różnica mieści się w rozrzucie. Czas `update` bez mierzalnej zmiany (ok. 1,3–1,4 ms).

**Walka o przeprawy (update131, `Crossings`)**
- **Rozkaz gracza:** „Trzymaj” (K) do 22 jednostek od brodu lub mostu oznacza obronę przeprawy (`Warband.orderGuard`). Wódz staje na swoim brzegu, a ludzie tworzą szereg w poprzek drogi: broń biała z przodu, łucznicy za wodzem. Drugie K przy tej samej przeprawie każe stać w miejscu.
- **Rywale:** przed natarciem sprawdzają, przez którą przeprawę prowadzi droga (`Rival.wayRound`). Gdy trzyma ją wróg, szukają innej (trasa do 2,5 raza dłuższa plus 90 jednostek). Siłą przechodzą dopiero przy przewadze 1,7. Gdy nie ma obejścia, na 6 dni wybierają inną wioskę. Broniąc brodu, ustawiają taki sam szereg.
- **Trasy:** `Pathfinder.route` przyjmuje miejsce do ominięcia.
- **Gospodarka i mieszkańcy:** kto broni przeprawy, bierze od obcych handlarzy piątą część ładunku, wypłacaną w żywności, raz na podróż. Lojalność ich wioski wobec jej pana spada o 2 punkty procentowe. W postawie pasywnej drużyna przepuszcza za darmo.
- **Świat:** na obu brzegach każdego brodu stoją pary słupków z białymi opaskami.
- **Animacja:** kto się zatrzymuje, dostawia nogę, a zamach i ruch pracy są doprowadzane do końca (`Unit.settle`, najwyżej ok. 0,27 s). Marsz zaczyna się od złączonych stóp. Zwłoka dotyczy tylko rysunku. Cios, śmierć i ruszenie z miejsca widać od razu.
- **Kolory:** deski mostów i grobli przeliczone na przestrzeń liniową, więc są ciemniejsze i nasycone.
- **Optymalizacja:** `FrameBatch` liczy granice siatki raz na klatkę zamiast trzech. W `PerfRun` nie widać mierzalnej różnicy.
- **Próby:** `CrossTest` w 15 regionach: 44 z 44 strzeżonych dróg miały obejście i rywal je wybrał, a z dwukrotną siłą zawsze szedł wprost. W 36 regionach po 320 dni średnia ludność to 134 wobec 128 przed zmianą, w granicach rozrzutu.

**Żywe szlaki handlowe (update132, `TradeRoads`)**
- **Handlarze:** pamiętają cło pobrane na przeprawie. Po dwóch opłatach w krótkim czasie szukają innej drogi (do 2 razy dłuższej plus 60 jednostek), a gdy jej nie ma, płacą. Pamięć słabnie z dnia na dzień, a szybciej, gdy drużyna przy przeprawie przepuszcza za darmo.
- **Gracz:** wysokość cła zależy od postawy drużyny: pasywna 0, neutralna 20%, agresywna 50% ładunku. Agresywna budzi dwa razy większą niechęć i mocniej obniża lojalność wioski.
- **Świat:** tam, gdzie chodzi wielu handlarzy (co najmniej 38 jednostek od wiosek), przy drodze powstaje targ (`Landmarks.Kind.MARKET`), najwyżej trzy w regionie. Gdy ruch zamiera, targ się zwija.
- **Osady:** ładunek handlarza zyskuje na targu 15% (raz w każdą stronę), a najbliższa wioska dostaje 1,5 żywności od każdego przechodzącego.
- **Konflikty:** drużyna w postawie agresywnej, wroga wobec pana targu, łupi go, gdy przechodzi obok: 10 żywności dla niej, 6 punktów procentowych lojalności mniej w wiosce.
- **Obraz:** dwa kramy z pasiastymi daszkami i trzy osoby przy nich, znak na minimapie, karta z liczbą handlarzy.
- **Zwierzęta:** ruszają od stania i kończą krok, zamiast zastygać z nogą w powietrzu (`Sheep.stepOut`).
- **Poświata ognia** (`Glow`) ma kolory przeliczone na przestrzeń liniową.
- **Refaktoryzacja:** cło przeniesione z `Region` do `TradeRoads`, długość trasy liczona w jednym miejscu (`Pathfinder.length`).
- **Próby:** `TollRound`: w 16 przypadkach handlarz dwa razy zapłacił, za trzecim razem poszedł objazdem i dotarł. `RoadsTest`: w 6 regionach przez 320 dni powstało od 0 do 3 targów. W 36 regionach średnia ludność to 127 wobec 129 przed zmianą, w granicach rozrzutu. Region zapisany w update131 wczytuje się i działa dalej.

**Patrole i wypady na targi (update133, `Patrol`)**
- **Gracz:** klawisz U wysyła drużynę na patrol po własnych wioskach i targach w promieniu 150 jednostek (od 2 do 5 miejsc). PPM na własnym targu robi to samo, zaczynając od niego. Każdy inny rozkaz ruchu, ataku, obozu, trzymania lub odwrotu kończy patrol. Patrol zapisuje się z grą.
- **Zachowanie patrolu:** atakuje wroga, gdy jest o 25% silniejszy od wszystkich wrogów w jego pobliżu, i melduje o nim. Silniejszego omija, idąc do najdalszego od niego miejsca trasy. Mocno poraniony wycofuje się i odpoczywa. Uzupełnia żywność we własnych wioskach.
- **Rywale:** od 30. dnia, poza zimą, wyprawiają się na targi wrogich panów do 140 jednostek od siebie (`Rival.raidMarket`), najwyżej raz na 30 dni. Rezygnują, gdy targu pilnuje drużyna o sile ponad 70% ich własnej.
- **Handlarze:** przystają przy kramach na około 1/3 dnia.
- **Dźwięk:** gwar targu z nawoływaniem i brzękiem monet, słyszalny z bliska i z właściwej strony (`Ambience.Bed.MARKET`).
- **PPM na targu wroga** bez postawy agresywnej podpowiada, jak go złupić.
- **Próby:** `RaidTest`: bez strażnika rywal łupi targ i wraca do postawy neutralnej, ze strażnikiem nie wyrusza. `PatrolTest`: 10 regionów po 60 dni, drużyna na patrolu ginęła tak samo często jak stojąca w obozie (3 z 10). W 36 regionach średnia ludność to 132 przed zmianą i po niej.

**Domy rzemiosła: osady o własnym wyglądzie (update134)**
- Każda wioska ma jeden budynek, po którym ją widać z daleka (`HouseKind.HALL`, `House.trade`, modele w `Structures.hall`):
  - **spichlerz**: na kamiennych stopach, z drabiną i dwoma brogami siana;
  - **dom rybacki**: smołowane deski, suszące się ryby, rozwieszone sieci, odwrócona łódź, jasny dym;
  - **dom myśliwski**: z bali, z porożem nad drzwiami i skórami na ramach;
  - **tartak**: otwarta szopa z pniem na kozłach, stos kłód i sterta desek;
  - **kuźnia**: ciemny kamień, wielki komin z czarnym dymem, żarzące się palenisko i kowadło.
- **Dobór** (`Settlements.ensureHalls`): według tego, co daje okolica (kopalnia, brzeg, las, wzgórza, pola). Powtórzenia w regionie są karane, żeby sąsiednie wioski się różniły. Wioska z ustalonym fachem dostaje dom tego fachu.
- **Zmiana fachu:** gdy wioska zasłynie z czego innego, przebudowuje dom za 8 drewna (nie zimą).
- **Działanie, dopóki dom stoi:** praca w jego fachu daje o 10% więcej, a ponadto:
  - spichlerz: zapas żywności większy o 40%, banici zabierają o 30% mniej;
  - dom rybacki: łodzie tańsze o 25%;
  - dom myśliwski: łuk za 2 drewna zamiast 3;
  - tartak: budowa i odbudowa domów tańsza o 20%;
  - kuźnia: miecz za 1,5 żelaza zamiast 2.
- Dom rzemiosła zajmuje miejsce jednego ze zwykłych domów, więc liczba mieszkańców się nie zmienia. Można go spalić, a wioska go odbudowuje. Starsze zapisy dostają domy przy wczytaniu.
- **Dobrobyt** (`Settlement.prosperity`): wioska przy ruchliwym targu bogaci się. Rodzi się w niej do 50% więcej dzieci, na placu staje kram, a rywale cenią ją do 40% wyżej.
- **Patrol:** trasa drużyny, którą dowodzisz, jest wykropkowana na minimapie.
- **Karta wioski** pokazuje dom rzemiosła, jego korzyść i dobrobyt.
- **Próby:** `HallTest`: 75 regionów, 477 wiosek, każda z domem, w żadnym regionie wszystkie takie same. `HallLife`: w 5 regionach przez 320 dni 9 przebudów i 4 pożary domów rzemiosła. W 36 regionach średnia ludność to 129 wobec 126 przed zmianą, w granicach rozrzutu.

**Domy z tego, co pod ręką, rzemieślnicy i broń na zamówienie (update135)**
- **Wygląd wiosek** (`Settlement.Style`, modele w `Structures.styled`): cała wioska buduje jednakowo, z tego, co daje okolica:
  - **szachulec i strzecha**: otwarte pola (dotychczasowe domy);
  - **kamień i łupek**: wzgórza, z murkiem przy narożniku;
  - **plecionka i trzcina**: mokradła, na niskich palach, z wysokim jasnym dachem, bez komina;
  - **bale i dach z darni**: lasy, z drewnem opałowym przy ścianie.
- Stodoły i zgliszcza wyglądają wszędzie tak samo. Starsze zapisy dostają styl przy wczytaniu.
- **Rzemieślnicy** (`Villager.crafting`): ktoś bez zajęcia albo, po dwóch pustych dniach, wracający z ładunkiem pracuje przy domu rzemiosła i przynosi wiosce mniej więcej tyle, co z wyprawy. W kuźni lecą iskry i słychać młot.
- **Broń na zamówienie:** w panelu handlu można zamówić 3 sztuki broni, z którą wioska radzi sobie najlepiej: miecze w kuźni (30 żywności), łuki w domu myśliwskim (24), włócznie gdzie indziej (18). Zamówienie ma pierwszeństwo przed łodziami i własną zbrojownią. Bez surowców powstaje wolniej, ale powstaje. Gotową broń odbiera pierwsza drużyna kupującego w zasięgu wioski.
- **Rywale** też zamawiają broń we własnych wioskach, gdy mają nieuzbrojonych ludzi i nadmiar żywności.
- **Próby:** `StyleTest`: 477 wiosek: 180 szachulcowych, 98 kamiennych, 21 trzcinowych, 178 z bali. `OrderTest`: 6 regionów, pierwsza sztuka po 4 dniach, całość po 11–13. Stanowisko przy domu rzemiosła obsadzone przez ok. 45% czasu. W 36 regionach średnia ludność to 134 wobec 139 przed zmianą, w granicach rozrzutu. Atlas ma 5 stron zamiast 4.

**Sady, wypady i gaszenie pożarów (update136)**
- **Świat: sady** (`Settlement.orchard`, `Trees.fruit`): część wiosek na otwartych polach ma obok sad, 10 jabłoni w dwóch rzędach. Drzewa kwitną wiosną na biało i różowo, jesienią wiszą na nich jabłka, zimą są gołe. Dzikie rośliny tam nie wyrastają (`BattleMap.reserve`). Starsze zapisy dostają sady przy wczytaniu.
- **Gospodarka:** sad rodzi raz w roku 18 żywności. Czego ludzie nie zbiorą do zimy, przepada.
- **Mieszkańcy:** jesienią do trzech osób naraz zbiera jabłka (`Villager.picking`). Gdy pali się dom, a wróg już odszedł, do ośmiu osób biega z wiadrami między studnią a ogniem (`Settlements.fightFire`). Ugaszenie zajmuje ok. 1,5 dnia, a dom spala się po 2,5–4.
- **Gracz: wypad.** Shift+PPM na wrogiej wiosce: drużyna podpala dom rzemiosła i wraca tam, skąd ruszyła, bez zajmowania wioski (`Warband.orderRaid`). Dzwon bije i milicja staje jak przy każdym ataku. Po wypadzie wraca poprzednia postawa.
- **Rywale** (`Rival.raidHall`): od 40. dnia, poza zimą i najwyżej raz na 30 dni, robią to samo wrogim panom. Wolą kuźnie, zwłaszcza pracujące na zamówienie. Zawracają, gdy w pobliżu jest dość silna drużyna pana wioski.
- **Optymalizacja:** klatki identyczne co do piksela są w atlasie tylko raz (`Sprites.pack`). Atlas ma 4 strony zamiast 5. Budynki zajmują tylko ok. pół strony, więc wcześniejszy pomysł z mniejszą liczbą kierunków nic by nie dał.
- **Próby** (`FireRaid`): z 39 podpalonych domów rzemiosła wioski ugasiły 29. Wypad gracza udał się w 2 z 6 prób na najmniejsze wioski, w pozostałych wioska poddała się wcześniej albo drużyna przegrała. Rywale: 2 wypady w 6 regionach przez 320 dni. W 36 regionach średnia ludność to 139 wobec 138 przed zmianą.

**Łąki w 3D (update238)**

Na otwartej ziemi rośnie prawdziwa trawa: niska murawa, wyższa trawa pod lasem i przy bagnach, kłosy latem i jesienią, a wśród niej stokrotki, jaskry, koniczyna, chabry i maki, każde w swoich skupiskach. Trawa kołysze się na wietrze i rozchyla pod nogami. Ma kolor ziemi, z której wyrasta. Wiosną jest niska i rośnie, jesienią żółknie, zimą ze śniegu wystają suche źdźbła. Nie ma jej na drogach, polach, placach, pod domami, na wydeptanych ścieżkach, pogorzeliskach i w błocie po bitwie. Widać ją z bliska: od około 9 punktów ekranu na jednostkę, w pełni od 12,5, najwyżej do wysokości widoku 80.

**Pozostałe zwierzęta z jednej skóry (update237)**

Owce, świnie, jelenie, wilki i psy mają taką samą gładką skórę jak konie: brzuch podciągnięty u jelenia i wilka, obwisły u świni, runo owcy w jednym kawałku od zadu po kark. Kosmyki wilka i psa oraz szczecina świni wyrastają ze skóry.

**Konie i muły z jednej skóry (update236)**

Ciało konia i muła nie jest już złożeniem osobnych kul i walców. Mięśnie i kości są takie jak dotąd, ale leży na nich jedna gładka skóra, która przechodzi płynnie z łopatki na szyję i z zadu na udo. Grzywa i ogon są ciągłym włosem w pasmach z postrzępionym końcem, a rzemienie uprzęży leżą na skórze.

**Ubrania z jednego kawałka (update235)**

Tuniki, suknie, fartuchy, tabardy, kolczugi, spodnie i rękawy są teraz ciągłą tkaniną, a nie złożeniem kul i walców. Spódnice i tuniki układają się w fałdy od pasa, w krok wypychają je nogi, a rękawy i nogawki marszczą się w zgięciu. Tabard jest otwarty po bokach i widać pod nim kolczugę.

Poprawka do update234: pola mogły zostać w uproszczonej wersji po przybliżeniu, bo limit czasu na ich budowanie liczył też pracę innych części gry.

**Płynność (update234)**

- Naprawiony błąd z update229: przezroczystość postaci była wpisywana do kodu shadera, więc każda jej nowa wartość kazała karcie kompilować shader od zera. Stąd zacięcia do ponad sekundy, takie same na każdym poziomie jakości.
- Wszystkie odmiany shadera kompilują się na końcu ekranu wczytywania (`Primer`), a nie w trakcie gry.
- Przy zmianie przybliżenia drzewa, pola i przedmioty przechodzą na inny poziom szczegółu stopniowo, po ok. 2 ms na klatkę (ludzie i zwierzęta do 4 ms).
- Cienie (z większej odległości) i odbicia odświeżają się na zmianę, co drugą klatkę, gdy widok stoi.
- Ekran tytułowy: domki i drzewa nie wystają już spod menu, zniknął pionowy szew na górach.

**Jakość grafiki (update233)**

W menu tytułowym („Grafika”) i w menu pauzy (Esc) wybiera się jakość. Zmiana działa od razu i jest zapamiętana.

| Poziom | Cienie | Odbicia w wodzie | Szczegóły brył |
|---|---|---|---|
| wysoka (domyślna) | 4096 | 1280 × 800 | pełne |
| średnia | 2048 | 640 × 400 | prostsze od bliższej odległości |
| niska | owale | brak | najprostsze |

- F8 włącza licznik: klatki na sekundę i czas najwolniejszej klatki w ostatniej sekundzie. Gra ma włączoną synchronizację pionową, więc licznik nie pokaże więcej niż odświeżanie monitora.
- Przebiegi cieni i odbić pomijają to, co nic by w nich nie zostawiło (`Sieve`): rzeczy mniejsze niż punkt obrazu oraz, przy odbiciach, wszystko, co stoi daleko od wody.

**Odbicia w wodzie (update232)**

To, co stoi przy brzegu albo pływa, odbija się w rzece, jeziorze i morzu: drzewa, domy, młyny, mosty, łodzie, ludzie i zwierzęta. Nocą pochodnie i ogniska kładą na wodzie smugę światła. Fale rozciągają i łamią odbicie, wiatr i deszcz je osłabiają, a piana i lód zakrywają. Nad płycizną jest słabsze, bo widać dno.
Odbicia liczą się tylko wtedy, gdy w kadrze jest woda, i zanikają przy dużym oddaleniu. Wyłącza je F7.

**Prawdziwe cienie (update231)**

Domy, drzewa, płoty, łany, ludzie i zwierzęta rzucają cienie o własnym kształcie: na ziemię i na siebie nawzajem. Cienie obracają się i wydłużają z porą dnia, nocą rzuca je księżyc, a pod chmurami bledną. Wyłączają się razem z pozostałymi efektami obrazu; wtedy wracają owale.
Przy słabszej karcie można zmniejszyć mapę cieni: `-Dshadows.size=2048` (domyślnie 4096).

**Koniec sprite'ów (update230)**

- Gra nie maluje już żadnych obrazków. Nie ma generowania przy pierwszym uruchomieniu, paska postępu ani pliku `sprites.cache` (stary jest usuwany przy starcie gry).
- `Frame` to teraz przepis: kto i co robi albo jak narysować rzecz. `Sprites` trzyma przepisy, a bryłę robi z nich `Sculptor`, gdy jest pierwszy raz potrzebna. `FrameBatch` stawia bryły w świecie.
- Bryłami stały się ostatnie rzeczy ze sprite'ów: kury, gęsi, kruki, szpaki, mewy, kaczki, orły, gołębie, ryby, palisady i bramy, drabiny, tarany, chorągwie, pochodnie, łupy, porzucony sprzęt, strzały, pieńki, kości, słupy przy brodach, bałwany i pranie.
- Strzała w locie jest ustawiona dokładnie wzdłuż toru.
- `render/Underfoot.java`: miękkie cienie pod postaciami i rzeczami.
- Usunięte pliki: `ui/BakeBar.java`, `render/bake/BlockCodec.java`, `MatDefs/Sprite.j3md`, `Shaders/Sprite.vert`, `Shaders/Sprite.frag`.

**Wszyscy ludzie z bliska (update229)**

- Żołnierze, wieśniacy, dzieci, pielgrzymi i handlarze są bryłami, we wszystkich dotychczasowych pozach i z narzędziami. `Sprites.figure(...)` nie zwraca już obrazka, tylko opis (`Frame.person`): kto, z czym, co robi i w której chwili. `FrameBatch.add` przekazuje go do `Beasts.person`.
- `render/Flipbook.java` trzyma siatki wszystkich klatek ruchu. Szczegółowe powstają w osobnym wątku, a do tego czasu widać sąsiednią klatkę albo prostszą wersję. Limit to 6 mln wierzchołków (ok. 300 MB), najdawniej używane są zwalniane.
- Cztery poziomy szczegółu: ok. 6-12 tys., 2-3 tys., 1 tys. i 200-500 trójkątów na człowieka.
- Zaznaczona drużyna ma jasny kontur (materiał `Hull`), także wódz na koniu. Trafiony błyska, a znikający rozprasza się (`Fade`) jak dawniej.
- Cienie wszystkich postaci i zwierząt to jedna siatka, wydłużona w stronę, w którą pada cień.
- Sprite'ów jest 4 tys. zamiast 93 tys., atlas ma 12 stron zamiast 51 (pełna ostrość), a generowanie trwa na 2 rdzeniach 252 s zamiast 575 s.
- **Sprite'y generują się raz od nowa.** Późniejsze zmiany w `bake/Figure` już tego nie wymagają.

**Konie, muły i wodzowie z bliska (update228)**

- `render/Sculptor.java` podstawia się za `Raster` i zamiast malować kule, kończyny, skrzynki i trójkąty składa z nich bryłę. Dzięki temu wszystko, co umieją malarze (`bake/Figure`, `bake/Animals`), może stać w świecie w 3D, w tych samych pozach i strojach.
- Tak rysowane są: konie gniade i siwe z rzędem, muły juczne i w zaprzęgu oraz wodzowie, konno i pieszo, we wszystkich ruchach (`Beasts.horse`, `rider`, `lord`).
- Faktury z `Mat.Grain` (kolczuga, przeszywanica, sukno, włosy, skóra, blacha) liczy teraz `Timber.frag`, więc są ostre przy każdym zbliżeniu. Kolor strony to parametr `Livery`.
- Sprite'y owiec, świń, jeleni, wilków, psów, koni, mułów, jeźdźców i wozów nie są już malowane. Atlas jest o ok. 1/5 mniejszy (17 stron zamiast 21 przy mniejszej ostrości).
- **Sprite'y generują się raz od nowa** przy pierwszym uruchomieniu.
- Zaznaczanie zwierząt i wodza na koniu: `Picker.boxDepth`.

**Jelenie, wilki i psy z bliska (update227)**

- Kolejne animowane bryły w `render/Beasts.java`, z pozami w `render/Gait.java`.
- Jelenie: byk z wieńcem o sześciu odnogach na każdej tyce i grzywą pod szyją, łania, cielę w białe cętki. Ryk ma 16 klatek (wcześniej 8).
- Wilki: futro z osobnych kosmyków, kryza, ciemny grzbiet, jasny brzuch i policzki, żółte ślepia, pazury.
- Psy pasterskie w czterech maściach (czarna, brązowa, piaskowa, siwa), z białą piersią, strzałką na pysku i skarpetami.
- Na klatkę powstają najwyżej 2 szczegółowe siatki zwierząt. Zanim będą gotowe, widać poprzednią klatkę ruchu albo prostszą wersję.
- Muły, konie, ptaki i ludzie są nadal sprite'ami.

**Owce i świnie z bliska (update226)**

- Pierwsze ruchome bryły: `render/Beasts.java` (wygląd i rysowanie), `render/Gait.java` (pozy), `render/Clay.java` (obłe kształty o wspólnych wierzchołkach).
- Owce: kosmyki runa, racice, ruszająca się żuchwa, uszy. Trafiają się barany z zakręconymi rogami i owce brunatne (`Fauna.Sheep.coat`), jagnięta są bielsze i mają mniej wełny. Świnie: różowe albo w czarne łaty, ze szczeciną i ubłoconymi nogami.
- Ruchy są te same co w sprite'ach: chód, bieg, skubanie, rozglądanie, leżenie i sen, otrząsanie, drapanie, padanie. Chód i bieg mają po 32 klatki, obrót jest płynny, a zwierzę pochyla się ze stokiem.
- Każda klatka to osobna siatka, tworzona przy pierwszym użyciu i wspólna dla wszystkich zwierząt. Limit to 1,5 mln wierzchołków, najdawniej używane znikają pierwsze.
- Padłe zwierzę pod koniec zapada się w ziemię zamiast blednąć.
- Jelenie, wilki, psy, konie, ptaki i ludzie są nadal sprite'ami.

**Krzewy i trzciny z bliska (update225)**

- Ostatnie rośliny ze sprite'ów są bryłami w `render/Wildwood.java`. `VegetationMesh` tylko przekazuje, co rośnie w sektorze.
- Krzewy: leszczyna, głóg (białe kwiaty, czerwone owoce), żarnowiec (żółte kwiaty), dzika róża (różowe kwiaty, owoce). Mają ok. 1,5-2 jednostki wysokości (wcześniej 1,1).
- Trzciny: trzcina pospolita z pióropuszami i pałka wodna, do ok. 2,7 jednostki. Wiosną niskie i zielone, jesienią złote, zimą blade i połamane.
- Te same pory roku, usychanie, wiatr, rozchylanie przez ludzi i poziomy szczegółu co drzewa.
- Widok całej mapy: 644 wywołania rysowania zamiast 1001.

**Las z bliska (update224)**

- Drzewa leśne są geometrią 3D (`render/Wildwood.java`): dąb, czereśnia, brzoza i buk, trzy świerki i sosna. Są 1,6 raza wyższe niż dawne obrazki, do ok. 6-7 jednostek.
- Każde w czterech porach roku, usychające i martwe. Krzewy i trzciny są nadal sprite'ami (`VegetationMesh`).
- Cztery poziomy szczegółu: z bliska osobne drzewa ze wspólnych siatek (ok. 2-8 tys. trójkątów), dalej cały sektor lasu w jednej siatce (ok. 1000, 250 i 100 na drzewo). Przebudowa ma limit na klatkę.
- Powalone drzewa przewracają się jako bryły, a płomienie, dym i spadające liście sięgają nowych koron.
- `Carpentry` składa siatki bez zbędnego kopiowania, co przyspieszyło też pola.
- Nowy plik `CLAUDE.md` w katalogu głównym: zasady pracy, skala, układ kodu i znane pułapki.

**Sady z bliska (update223)**

- Jabłonie są geometrią 3D (`render/Orchards.java`): pień z korzeniami, konary, liście osadzone wokół końców gałęzi. Mają ok. 5 jednostek wysokości (wcześniej ok. 2,5), więc człowiek staje pod koroną.
- Pory roku: kwiaty i opadłe płatki wiosną, zawiązki owoców latem, jabłka i spady jesienią, nagie gałęzie ze śniegiem zimą.
- Jabłka znikają w czterech krokach, w miarę jak są zbierane (`Settlement.fruit`), najpierw te najniżej. Podczas zbiorów stoi drabina i trzy kosze, które się napełniają.
- Drzewa korzystają z materiału, wiatru i poziomów szczegółu pól (`Tilth`). Płatki i pszczoły latają teraz na wysokości nowych koron.

**Pola z bliska (update222)**

- Uprawy są geometrią 3D (`render/Tilth.java`): zboże z kłosami, makami i chabrami, kwitnący len, rzepa i kapusta na redlinach, ściernisko ze snopami ustawionymi w mendle. Pod każdym polem leży uprawiona ziemia.
- Rośliny są wyższe: dojrzałe zboże ma ok. 1,6 jednostki (człowiek 2,95), wcześniej ok. 1,0. Rosną płynnie między pięcioma etapami.
- Trzy poziomy szczegółu: z bliska łaty ze wspólnych siatek, dalej całe pole w jednej siatce z szerszych roślin, z oddali kępy. Przebudowa pól jest rozłożona na klatki (`Tilth.A_FRAME`).
- Wiatr i rozchylanie roślin przez ludzi działa w `Timber.vert` (`Sway`), tak jak w `Sprite.vert`.

**Lżejszy widok z oddali (update221)**

- Budynki mają drugą, prostszą bryłę (`Cottages.FAR`, `FAR_RUIN`): jedna siatka zamiast sześciu, 4,5-19 tys. wierzchołków zamiast 35-92 tys. Włącza się poniżej 7 punktów ekranu na jednostkę (przy 1080p od przybliżenia 77), wraca powyżej 7,7.
- `Carpentry.plain` pomija wszystko, co byłoby cieńsze niż punkt ekranu. Budowa i pożar zawsze używają pełnych brył.
- Teren jest podzielony na 64 kafle ze wspólnymi wierzchołkami (`TerrainMesh.TILE`); karta rysuje tylko te, które są w kadrze.
- Zmierzone w regionie 6, w tysiącach trójkątów: z bliska 953 -> 494, przybliżenie domyślne 1002 -> 529, przybliżenie 100: 1618 -> 983, cała mapa 1968 -> 1316.

**Warsztaty z bliska (update220)**

- Pięć domów rzemiosł (`HALL`) jest geometrią 3D: klasa `render/Workshops.java`, rozszerzenie `Joinery`. Wszystkie budynki osady są teraz bryłami.
- Spichlerz na kamiennych grzybkach, z drabiną, klepiskiem, snopami, brogami i workami. Dom rybacki z desek na zakład, z suszarnią ryb, siecią, łodzią stępką do góry, wiosłami, kotwicą i wiklinowymi pułapkami.
- Dom łowiecki z bali, z porożem nad drzwiami, skórami na ramach, łukiem i oszczepami. Tartak: otwarta wiata, kłoda na kozłach z piłą w rzazie, stosy kłód i desek. Kuźnia: palenisko z żarem pod okapem, miech z drągiem, kowadło, klingi, koło, węgiel drzewny.
- Sprzęty stoją tam, gdzie pracują rzemieślnik (`Settlement.BENCH`) i jego pomocnik. Zmiana rzemiosła osady przebudowuje bryłę.
- Każda ruina warsztatu ma własne pozostałości: ziarno, suszarnię, poroże, piłę lub kowadło.
- Poprawione szyby w oknach chat: były czarne zamiast szarozielonych.

**Chaty długie i stodoły z bliska (update219)**

- `LONGHOUSE` i `BARN` są geometrią 3D, tak jak chaty. Wykonanie brył jest w nowej klasie `render/Joinery.java` (długość i głębokość domu są parametrem), a `render/Cottages.java` decyduje, co pokazać.
- Chata długa: w osadach szachulcowych z desek pod strzechą (skrzyżowane wiatrownice z głowami bestii, tarcze przy drzwiach, podpory, dymnik w kalenicy), w pozostałych z kamienia, plecionki lub bali.
- Stodoła: deski między słupami, dach z gontu, lukarna z sianem i wciągarką, podwójne wrota otwarte za dnia i zamykane na noc.
- Chaty długie dymią (wcześniej tylko `COTTAGE`). Pożar, odbudowa, ruiny, śnieg, sople, okiennice i światło w oknach działają jak w chatach; płomienie i budowniczowie są dopasowani do wielkości domu.
- Najcięższy budynek ma ok. 72 tys. wierzchołków.

**Chaty z bliska (update218)**

- Chaty (`HouseKind.COTTAGE`) są geometrią 3D rysowaną shaderem Timber (`render/Cottages.java`), we wszystkich czterech stylach: szachulec i polepa pod strzechą (4 układy belek), kamień pod łupkiem, plecionka na palach pod trzciną, bale pod darnią.
- Skala bliższa ludzkiej, ale nie pełna: drzwi mają ok. 1,9 jednostki wysokości (1,6 w chacie na palach), a człowiek 2,95. Okap ok. 2,4, kalenica 4,0-5,0. Obrys rośnie o 18%, a wysokość o 45%.
- Drzwi obracają się na zawiasie, okiennice zamykają się w 4 krokach, sople rosną z zimnem, śnieg leży na dachu, progu, ławie i beczkach.
- Pożar zdejmuje dach w 8 częściach i odsłania zwęglone krokwie, potem opadają osmalone ściany. Odbudowa: usuwanie zgliszcz, ściany, nowe krokwie, dach po kawałku. Komin zostaje w ruinie.
- Nowy rodzaj powierzchni w `Timber.frag`: polepa (kind 16) z rysami, ubytkami i sadzą.
- Siatki są wspólne dla stylu i wariantu; najcięższa chata ma ok. 57 tys. wierzchołków.

**Ogniska i biesiada z bliska (update217)**

- **Ognisko obozowe** (`render/Hearths.java`): krąg kamieni, popiół, polana z żarzącymi się końcami, trójnóg z łańcuchem i kociołek z potrawką. Po zwinięciu obozu żar gaśnie, a popiół znika po 45 sekundach.
- **Stos dożynkowy**: kłody ułożone na krzyż i oparte o nie drągi, chrust u dołu, żar w środku. Opada, gdy się dopala, i zostawia popiół z niedopałkami. Płomienie są wyższe niż człowiek.
- **Stoły biesiadne**: blat na kozłach, ławy, obrus z czerwonym brzegiem, chleby, ser, pieczeń z jabłkami, dzbany, miski, kufle i beczka.
- **Wieniec dożynkowy** na słupie jest pleciony z kłosów, ze wstążkami i snopkami. **Girlanda** ma liście, proporczyki i trzy lampiony, które świecą po zmroku.
- **Rozstawianie biesiady** (`render/Revel.java`) omija szopy, płoty i ogródki przy chatach.

**Namioty i wozy z bliska (update216)**

- **Namiot lorda** (`render/Tents.java`): okrągły, z szesnastu brytów w barwach rodu, z lambrekinem, kotarami przy wejściu, dywanem, skrzynią i proporcem, który obraca się z wiatrem.
- **Namioty żołnierzy**: płótno zwisa między masztami i jest napięte odciągami. Przy wejściu leżą posłanie, tarcza, hełm i tobołek.
- **Szałasy banitów**: skóry przewieszone przez żerdź i przykryte gałęziami jodły.
- **Rozbijanie obozu** jest płynne: najpierw płótno w stercie, potem maszty, potem płótno idzie w górę, na końcu odciągi. Zwijanie przebiega odwrotnie.
- **Kozioł z włóczniami** i tarczami przy ognisku też jest bryłą.
- **Wozy** (`render/Wagons.java`): koła z dziesięcioma szprychami toczą się na osi, wóz przechyla się na pochyłości. Ładunek to worki, kłody, rudy w koszach albo runo. Wóz z zapasami w obozie stoi z dyszlami opartymi o ziemię.
- Namioty stoją dalej od siebie i od domów, bo są większe (`render/Camps.java`).

**Młyn wodny i łodzie z bliska (update215)**

- **Młyn** (`render/Watermills.java`): dom z desek na kamiennej podmurówce, dach z gontu z mchem, okna z okiennicami, worki i zużyte żarno przy drzwiach. Koło o dwóch wieńcach i szesnastu łopatach obraca się w drewnianym korycie ze śluzą. Rusztowanie budowanego młyna ma te same wymiary.
- **Łodzie** (`render/Fleet.java`): kadłub z klepek na zakładkę, wręgi, ławki, dulki, zwój liny. Skręcają płynnie. Łódź żołnierza jest mniejsza od rybackiej, a lord z koniem płynie szeroką łodzią ze słomą na dnie.
- **Przystań** (`render/Landing.java`): łodzie cumowane liną do palika mają w środku wiosła, sieć i czerpak. Wyciągnięte leżą dnem do góry na dwóch kłodach, zawsze na suchym lądzie.
- **Ślad na wodzie** (`render/Ripples.java`) jest dopasowany do dłuższego kadłuba i nie rysuje się w środku łodzi.

**Palisada osady i szturm z bliska (update214)**

- **Palisada** (`render/Bulwarks.java`): pale z ciosanymi czubami w wale ziemi, związane sznurem z dwiema żerdziami i podparte od środka. Przy niedokończonej leży zapas pali i wióry.
- **Brama**: dwa słupy, podwójna belka, daszek z gontu, okute skrzydła otwierane do środka i zasuwa. Nad wejściem wisi tarcza lorda, a w wolnej osadzie rogi.
- **Miejsce bramy** (`Walls.Ring.way`): na drodze, która wchodzi do osady, i nie przy ścianie domu.
- **Drabiny** są podnoszone z ziemi i opierane o pale. Gdy pale pod nimi padną, drabina też opada.
- **Taran** na kołach pod dachem ze skór: koła się toczą, pień z żelazną głową buja się na linach, widać nogi ludzi. Po trzech uderzeniach pale przewracają się do środka i zostają połamane.

**Plac osady z bliska (update213)**

- **Studnia** (`render/Squares.java`): cembrowina z czterech warstw kamieni, woda w środku, słupy z zastrzałami, dach z gontu, obok koryto i wiadro. Kołowrót, korba, lina i wiadro ruszają się razem z kobietą, która nabiera wodę (`WellSide`).
- **Pomnik**: trzy stopnie, cokół z tablicami z brązu, trzon z sześciu bloków z mieczem i wieńcem, złocony szczyt i kwiaty. Jest dwa razy wyższy od człowieka.
- **Stragany** na placu i na targu przy drodze: cztery kolory markiz, lada na kozłach, worki, beczka i skrzynia. Towar to jedzenie, tkaniny z garnkami albo ryby w osadzie rybackiej. Na noc i podczas alarmu towar znika z lady.
- Sprzedawca stoi przy końcu lady, żeby markiza go nie zasłaniała. W ciasnych osadach stragan jest węższy.
- Śnieg nie osiada już pod dachem: na towarze, na ladzie i w niszy kapliczki. Kapliczka stoi przodem do klęczących, a zwierzęta omijają studnię i pomnik szerszym łukiem.

**Kapliczka, kamienny krąg i stos sygnałowy z bliska (update212)**

- **Kapliczka** (`render/Monuments.java`): trzy stopnie z ciosanego kamienia, słup ze wstążkami, nisza z figurą, dach z gontu, żelazny krzyż, kwiaty i klęcznik z połowy pnia. Świece na płycie są bryłami, zapalają się i gasną jak dotąd.
- **Kamienny krąg**: dwanaście głazów wysokości 2,7-4,6 jednostki, dwie pary nakryte kamienną belką, jeden głaz przewrócony, pośrodku ołtarz na dwóch kamieniach. Każdy krąg jest inny.
- **Stos sygnałowy**: słup z kołkami i żelaznym koszem, krąg kamieni, popiół ułożony według terenu. Przybywa po jednej kłodzie (do 20), pełny stos ma chrust, linę i beczkę smoły. Podczas pożaru kłody są zwęglone i żarzą się, potem zostają niedopałki. Ogień i dym są wyższe.
- **Pielgrzymi** (`Haunts.lead`) wyznaczają najkrótszą drogę wokół kapliczki i płyty ze świecami. Wcześniej potrafili przejść po płycie.
- Głazy z `render/Rocks.java` nie leżą w tych miejscach, a pole kliknięcia myszą jest powiększone.

**Gródek z bliska (update211)**

- **Gródek** (`render/Forts.java`) jest teraz bryłą 3D w ludzkiej skali: palisada z ostrzonych pali, brama z pomostem i tarczą lorda, ganek za palisadą z drabiną, długi dom załogi i kamienna wieża z blankami.
- **Budowa rośnie razem z postępem prac** w 16 krokach. Do 25% stoi jeszcze stara ruina, a obok leżą belki i kamienie. Potem wieża rośnie w rusztowaniu, a palisada zamyka się od wieży ku bramie.
- **Brama** ma dwa skrzydła, które zamykają się, gdy wróg podejdzie na 34 jednostki, a w gródku jest załoga.
- **Wartownik** chodzi po wieży od narożnika do narożnika, a nocą płonie tam kosz z ogniem. Pusty gródek nie ma ani wartownika, ani ognia.
- **Obóz w gródku**: namioty stają na zewnątrz, z dala od bramy, i bez zaostrzonych palików. Głazy nie leżą już w obrębie ruin.
- Zasady gródka się nie zmieniły. Zamknięta brama nikogo nie zatrzymuje, nic nowego nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Mokradła z bliska (update210)**

- **Pałki wodne** (`render/Fens.java`) rosną na brzegach torfowych oczek, a **kępy turzycy** na suchszym. Brązowe kolby pojawiają się latem, zimą rośliny są suche.
- **Lilie wodne** z białymi i żółtymi kwiatami leżą na oczkach od późnej wiosny do jesieni.
- **Spróchniałe pnie** w wodzie, z mchem i hubami, oraz **martwe drzewa** bez kory i czubka.
- **Błędne ogniki**: w cichą, ciemną noc bez deszczu i mrozu nad oczkami krążą niebieskozielone płomyki. Gasną, gdy podejdzie oddział, i zapalają się nad innym oczkiem. Najwyżej 9 na region.
- Oczka są dokładnie tam, gdzie maluje je tekstura terenu (`TerrainTexture.hollow`). Rośliny zmieniają się dwa razy na porę roku, po jednym kwadracie mapy na klatkę.
- To tylko obraz: nic nie blokuje ruchu ani nie kryje oddziałów, nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Wybrzeże z bliska (update209)**

- **Skały w morzu** (`render/Shores.java`) stoją przy stromych brzegach, od dwóch do czterech razem. Nad wodą są mokre i ciemne, a wokół nich faluje piana (`SWELL` w `Timber.frag`).
- **Mewy** siadają na skałach, wzlatują, gdy zbliża się oddział, i wracają. Zachowują się tak samo jak te na pomostach.
- **Linia przypływu** na łagodnych brzegach: splątane wodorosty, muszle, a czasem rozgwiazda.
- **Drewno wyrzucone przez morze**: wybielone pnie z resztkami korzeni i konarów.
- **Wraki łodzi**: przechylony kil z żebrami i resztkami poszycia, obok oderwane deski. Najwyżej 3 na region, tylko tam, gdzie cały kadłub mieści się na lądzie; w wielu regionach nie ma żadnego.
- Wszystko omija wsie, przystanie, pola i ujścia rzek. Nie blokuje ruchu ani łodzi, nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Obóz wojskowy z bliska (update208)**

- **Zaostrzone paliki** (`render/Encampments.java`) otaczają obóz oddziału od 8 ludzi. Są wbijane odcinek po odcinku, z odgłosem młota, a przy wymarszu szybko wyciągane. Omijają wodę, domy, pola, drogi i głazy.
- **Wejście** jest od strony widza, między dwoma proporcami w barwie lorda. Proporce obracają się z wiatrem i opadają, gdy nie wieje.
- **Sprzęt** (`Camps.RACK`, `CHESTS`, `TABLE`, `WOOD`): stojak z włóczniami i tarczami w barwie lorda, skrzynie z beczkami i workami, stół z ławami, drewno z pieńkiem i siekierą. Im większy oddział, tym więcej rzeczy. Nic nie stoi przed wejściem do namiotu.
- **Banici** mają tylko skrzynie i drewno, a palików mało i rzadko, bez proporców.
- To tylko obraz: paliki nikogo nie zatrzymują i nie dają premii w obronie. Nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Skały z bliska (update207)**

- **Głazy** (`render/Rocks.java`) leżą tam, gdzie dotąd, ale są teraz bryłami 3D zamiast sprite'ów. Mają cztery odmiany: cały głaz, pęknięty na pół, ułożony z płyt i zapadnięty w ziemię. Wokół leżą odłamki, więcej w dół zbocza.
- **Rumowiska** pod stromymi zboczami: drobne kamienie u góry, największe stoczyły się najdalej. Najwyżej 190 na region, z dala od wsi, pól i kopalni.
- **Kopczyki** z płaskich kamieni: na najwyższych szczytach wokół tyczki (do 7) i przy drogach przez wzgórza i wrzosowiska (do 14). Przydrożne powstają wraz z drogami.
- **Śnieg, deszcz, mgła i światło ognia** działają na skały tak jak na inne obiekty 3D, a pod głazami i kopczykami leżą miękkie cienie.
- Skały nie blokują ruchu, tak jak wcześniej. Nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Obejścia chat z bliska (update206)**

- **Ogródek** (`render/Homesteads.java`): dwie grządki za plecionym płotkiem, a na nich kapusta, fasola na tyczkach, dynie albo pory. Rosną od wiosny, jesienią są stopniowo zbierane, zimą zostają głąby i tyczki.
- **Drewutnia**: daszek z gontów, szczapy ułożone końcami na zewnątrz i pieniek z wiórami. Drewna przybywa latem, jesienią jest pełno, a do wiosny ubywa.
- **Kurnik** na nogach z drabinką i **beczka na deszczówkę** przy rogu chaty.
- **Domownik**: na zmianę rąbie drewno (słychać siekierę) albo pieli grządki. Zimą tylko rąbie. Chowa się w nocy, w ulewie, podczas alarmu, święta i choroby.
- Każda rzecz staje tylko tam, gdzie jest miejsce między domami, polami, sadem i drogą. Spalona chata traci swoje obejście, odbudowana je odzyskuje.
- **Liść** (`Carpentry.leaf`, rodzaj `LEAF` w `Timber.frag`): wycinany w shaderze, z nerwem i żyłkami.
- To tylko obraz: nie daje żywności ani drewna, nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Proporcje i cienie (update205)**

- **Miara**: człowiek na mapie ma ok. 2,9 jednostki, tyle co okap chaty. Obiekty 3D z update198-201 były do niego za małe.
- **Mielerz** jest 1,55 raza większy razem z drabiną, stosem drewna i szałasem. Szałas ma łagodniejszy dach widoczny z góry.
- **Cmentarz**: większe groby, krzyże, nagrobki i kaganki; wyższy płot, a pod daszkiem bramy można przejść. Widać do 18 grobów zamiast 24.
- **Kondukt**: większe mary niesione na wysokości rąk, dłuższy odstęp między niosącymi.
- **Drogowskazy, kamienie graniczne, płoty z bramą i kłody do siedzenia** są 1,5-1,7 raza większe.
- **Pomosty**: szersza kładka, wyższe pale, większe beczki, kosze i stojaki z sieciami.
- **Mosty** zostają bez zmian: ich poręcz sięga człowiekowi do biodra.
- **Miękkie cienie** pod mielerzami, drogowskazami i kamieniami. Darń ma spokojniejszą zieleń.
- Bez ponownego przeliczania sprite'ów, nic nie jest zapisywane.

**Kopalnie z bliska (update204)**

- **Kopalnia** (`render/Mines.java`) jest teraz cała z brył 3D zamiast sprite'a: łupane skały (`Carpentry.crag`), wejście w obudowie z belek, deski nad nim, latarnia i stemple oparte o skałę.
- **Wózek**: górnik wypycha go po drewnianych szynach, przechyla na hałdę i wraca z pustym. Tam, gdzie grunt opada, szyny stoją na kozłach.
- **Szyb** z kołowrotem: kobieta kręci korbą, kubeł wyjeżdża z rudą i zjeżdża pusty.
- **Dymarka**: gliniany piec z żarem w otworze i gardzieli, miech poruszany dźwignią, węgiel drzewny i żużel. Hutnik na zmianę dmucha i wygarnia. Nocą piec tylko się żarzy.
- Każda część staje tylko tam, gdzie ma równe i wolne miejsce, więc niektóre kopalnie mają samo wejście.
- **Dźwięki** (`Sfx.Cue.BELLOWS`, `SPOIL`): miech i sypiący się urobek.
- **Poprawione proporcje**: wiatrak jest 1,6 raza większy, a szałas pasterski 1,55 raza. Wcześniej ludzie byli ponad dwa razy wyżsi od ich drzwi.
- **Miękkie cienie** (`render/Shade.java`) pod kopalniami, szałasami i stertami siana. Siano i strzecha mają spokojniejszy kolor.
- Wydobycie się nie zmienia, nic nie jest zapisywane. Bez ponownego przeliczania sprite'ów.

**Wiatraki z bliska (update203)**

- **Wiatrak kozłowy** (`render/Windmills.java`): obity deskami, pod gontem, na jednym słupie z zastrzałami i kamiennych podporach. Stoi na wzniesieniu przy osadach, które żyją z roli i nie mają miejsca na młyn wodny.
- **Skrzydła** kręcą się tak szybko, jak wieje w tym miejscu. Przy silnym wietrze niosą pół płótna, a nocą, w ulewie i podczas alarmu stoją zwinięte.
- **Cały budynek** obraca się do wiatru: młynarz pcha dyszel, gdy wiatr zmieni kierunek.
- **Młynarz**, biały od mąki, nosi worki po schodach do drzwi. Obok leżą worki na deskach i zużyty kamień młyński.
- **Cień** budynku i kręcących się skrzydeł kładzie się na terenie (`VANES` w `Timber.frag`).
- **Dźwięk** (`Sfx.Cue.VANE`): szum skrzydła, stuk drewnianych kół i skrzypienie wału.
- **Wiatr** (`Wind`) wieje teraz częściej od strony widza w głąb ekranu, żeby wiatraki stały przodem. Nadal wieje w prawo.
- To tylko obraz: plony się nie zmieniają, nic nie jest zapisywane.
- Bez ponownego przeliczania sprite'ów.

**Pastwiska z bliska (update202)**

- **Zagroda** (`render/Pastures.java`): krąg z plecionych żerdzi z uchyloną bramką, na równej łące za polami. Ma ją ok. 2/3 osad.
- **Owce i jagnięta** w zagrodzie skubią, przechodzą z miejsca na miejsce i kładą się na noc. W dzień jest ich 3, w nocy, w śniegu i w ulewie 7. Nie liczą się do owiec pasących się w regionie i nie można na nie polować.
- **Szałas pasterski**: okrągły, z polnych kamieni układanych na sucho, pod strzechą przywiązaną linami z kamieniami.
- **Pasterz** stoi oparty o kij przy bramce albo siedzi z fujarką. Obok są poidło z wodą, kamień solny i wiadro.
- **Sterty siana** rosną przez lato, jesienią są pełne, a zimą i wiosną ubywa ich.
- To tylko obraz, nic nie jest zapisywane.
- Bez ponownego przeliczania sprite'ów.

**Lasy z bliska (update201)**

- **Runo** (`render/Woodland.java`): paprocie wokół drzew, gęściej w głębi lasu. Wiosną są jasne, latem zielone, jesienią rdzawe, a zimą zostają nieliczne, położone.
- **Grzyby** rosną jesienią, latem jest ich niewiele: brązowe i muchomory.
- **Omszałe pnie** leżą w lesie z wyrwanymi korzeniami i hubami.
- **Mielerz** stoi na skraju lasu, najwyżej dwa na region: kopiec pod ziemią i darnią, otwory, drabina, stos drewna, szałas z kory, hałda węgla i kosze. Dymi dzień i noc, a po zmroku lekko świeci.
- **Smolarz** na zmianę poprawia kopiec i siedzi przy szałasie. Znika, gdy w pobliżu jest wojsko.
- **Koszt**: las jest obsadzany kwadratami 32×32, po jednym na klatkę, gdy pojawi się w widoku (średnio 0,3 ms). Z wysoka runo nie jest rysowane.
- To tylko obraz: mielerz nic nie produkuje. Nic nie jest zapisywane, więc po wczytaniu bitwy mielerz może stać w innym miejscu, jeśli las się zmienił.
- Bez ponownego przeliczania sprite'ów.

**Drogi z bliska (update200)**

- **Drogowskazy** (`render/Waysides.java`) stoją na rozstajach i mają po jednym ramieniu na każdą osadę, do której prowadzi droga. Kierunki są prawdziwe: gra przechodzi drogę od rozstaju do pierwszej osady.
- **Kamienie graniczne** stoją tam, gdzie po drodze kończy się ziemia jednej osady, a zaczyna drugiej.
- **Wjazdy do osad**: płot z żerdzi po obu stronach drogi i otwarta brama, jeśli jest na to miejsce między polami.
- **Podmokłe odcinki** mają ułożone deski.
- Wszystko jest odczytywane z ułożonych dróg, więc działa też po wczytaniu bitwy i uwzględnia nowe drogi przez mosty i groble.
- **Ile tego jest** (80 regionów): średnio 1,8 drogowskazu, 4–5 kamieni granicznych i 4 bramy.
- To tylko obraz: płoty nie zatrzymują nikogo.
- Bez ponownego przeliczania sprite'ów.

**Przystań z bliska (update199)**

- **Pomost** (`render/Jetties.java`) stoi tam, gdzie rybacy schodzą na brzeg, jeśli woda jest dość otwarta: pale czarne i zielone przy wodzie, belki, nierówne deski, czasem jednej brakuje. Osada rybacka może mieć dwa. Ma go ok. 3/4 osad nad wodą.
- **Na pomoście i brzegu**: beczki z klepek z obręczami, kosze z rybami, zwój liny.
- **Sieci** suszą się na żerdziach, z pływakami na brzegu. Oczka sieci są naprawdę dziurawe.
- **Ludzie**: wędkarz na końcu pomostu i rybak naprawiający sieć. Znikają w nocy, w deszczu, podczas alarmu, święta, choroby i w śniegu.
- **Mewy** siedzą na palach, przelatują między nimi i zrywają się przed wojskiem, tak jak kruki w ruinach.
- To tylko obraz: łodzie cumują tam, gdzie dotąd, i nic nie jest zapisywane.
- Bez ponownego przeliczania sprite'ów.

**Cmentarze z bliska (update198)**

- **Cmentarz** przy każdej osadzie (`Settlements.layYard`, `render/Churchyards.java`): pleciony płot, brama z daszkiem od strony wsi, wysoki krzyż i groby: drewniane krzyże, nagrobki z kamienia, stare i pochylone.
- **Grobów przybywa** po śmierci mieszkańców (`Settlement.burials`, zapisywane). Świeży grób to goła ziemia, która zarasta trawą przez 30 dni. Miejsc jest 24, potem najstarsze są używane ponownie.
- **Pogrzeb** (`render/Mourners.java`), ok. 50 sekund: dwóch niesie mary, za nimi idą żałobnicy, bije dzwon, zmarłego składają do grobu i wszyscy wracają. Kilku zmarłych naraz ma jeden pogrzeb. Odbywa się tylko wtedy, gdy cmentarz widać i nie ma alarmu.
- **Odwiedzający** przychodzą i klękają przy grobach. Po zmroku płoną lampki, jesienią prawie na każdym grobie, który ją ma.
- To tylko obraz: na ludność i gospodarkę nie ma wpływu. Pomiar: ok. 6 pochówków na osadę w 200 dni.
- Bez ponownego przeliczania sprite'ów.

**Rzeki z bliska (update197)**

- **Bystrza i wodospady** (`render/Streams.java`): tam, gdzie koryto opada stromo, woda rwie się w białe smugi i stojące fale. Przy spadku powyżej 0,85 jest to wodospad: kurtyna wody, kipiel u stóp i mgiełka. Miejsca wynikają z rzeźby terenu, więc w danym regionie są zawsze te same.
- **Kamienie w nurcie** z pianą przed sobą i smugą za sobą, ciemne i zielone przy wodzie. Na brzegach leżą łachy drobnych kamieni.
- **Powalone drzewa**: korzenie na brzegu, korona w wodzie, piana wzdłuż pnia.
- Brody i mosty zostają wolne. Kamienie i pnie to tylko obraz i nie zmieniają tras.
- **Szum** (`Ambience.RAPIDS`) słychać z bliska i z właściwej strony, głośniej przy wodospadzie. Zimą piana słabnie, ale wodospad nie zamarza do końca.
- **Ile tego jest** (104 regiony z rzekami): średnio 41 kamieni, 3–4 bystrza i jedno powalone drzewo. Wodospad ma co trzeci region.
- Bez ponownego przeliczania sprite'ów.

**Budowa z bliska (update196)**

- **Młyn rośnie etapami** (`BridgeMesh.mill`): kamienna podmurówka, szkielet z belek i zastrzałów, krokwie, na końcu deski na ścianach. Koło powstaje obok, oparte o ścianę. Po ukończeniu ściany gotowego młyna zamykają się nad szkieletem w ok. 4 sekundy.
- **Grobla rośnie od strony wsi** (`BridgeMesh.begun`): ułożone bale, przed nimi faszyna, a dalej paliki wyznaczające drogę.
- **Cieśle** (`render/Crews.java`) pracują przy moście, grobli i młynie: jeden wbija gwoździe tam, gdzie kończy się robota, drugi ciosa belkę na kozłach, trzeci nosi kłody ze stosu. Co kilka uderzeń robią przerwę.
- **Plac budowy**: stos kłód i desek maleje z postępem, przy kozłach leżą wióry, a spod narzędzi lecą drzazgi.
- Robota ustaje w nocy, w ulewie, podczas alarmu, święta i choroby. Cieśle to tylko obraz: nie liczą się do ludności i nie zmieniają tempa budowy.
- Bez ponownego przeliczania sprite'ów.

**Mosty i groble z bliska (update195)**

- **Drewno** (`Shaders/Timber.*`, `render/Carpentry.java`): słoje, sęki, pęknięcia, gwoździe z rdzawymi zaciekami, kora i słoje na przekrojach są liczone dla każdego piksela, więc nie rozmywają się przy zbliżeniu.
- **Most** (`render/BridgeMesh.java`): pary pali z oczepem i zastrzałami, trzy belki, nierówne deski (środek i koleiny wytarte), poręcze z żerdzi wiązanych liną, zjazdy na brzeg i kamienie przy przyczółkach.
- **Woda**: przed palami piętrzy się piana, za nimi ciągną się smugi i wodorosty. Pale są przy wodzie czarne i zielone. Pomost rzuca cień, który przesuwa się ze słońcem.
- **Budowę widać**: im więcej drewna wieś odłożyła na most, tym więcej go stoi: pale, belki, potem deski. Reszta drewna leży na brzegu.
- **Spalony most** pali się 24 sekundy, w połowie pomost wpada do rzeki, a zostają zwęglone pale. Stoją do odbudowy albo do wyjścia z bitwy (nie są zapisywane).
- **Grobla**: okrągłe bale w korze z mchem na końcach, żerdzie przybite palikami i faszyna po bokach.
- Śnieg, deszcz, cienie chmur, mgła i światło ognia działają na drewno tak jak na resztę obrazu.
- Bez ponownego przeliczania sprite'ów.

**Osady na płaskowyżach i dawne miejsca z bliska (update194)**

- **Płaskowyże** (`world/Shelves.java`): przy tworzeniu regionu gra najpierw wybiera miejsca na osady, z dala od rzek i morza, a potem wyrównuje pod nimi teren. Płaski jest rynek, domy i pola (promień ok. 30). Dalej, przez 36 jednostek, grunt łagodnie przechodzi w okoliczną rzeźbę, a zbocza obok są złagodzone, żeby nie zasłaniały dachów.
  - Pod osadą nie powstaje jezioro ani bagno, a na płaskowyżu rośnie dużo mniej drzew.
  - Brzegi rzek i krawędzie regionu zostają bez zmian.
  - Bitwa zapisana przed update194 zachowuje dawny teren.
- **Pomiar** na 176 regionach (1183 osady), różnica wysokości w promieniu 14 od środka: mediana 6,0 → 0,2, najwięcej 29,1 → 0,4. Domów zasłoniętych przez teren: 3,3% → 0. W ok. 2% osad skraj pól nadal schodzi po stoku.
- **Kapliczka** (`render/Haunts.java`): pielgrzymi przychodzą od strony drogi, klękają (`Figure.Anim.KNEEL`), modlą się i odchodzą. Część niesie kostur, reszta zapala świecę na kamieniu obok (`Structures.votive`). Świece się wypalają, ulewa je gasi, a nocą zawsze płoną co najmniej dwie.
- **Ruiny**: 4–6 kruków siedzi na murach, przelatuje między nimi i kracze. Gdy podejdzie wojsko, zrywają się i krążą. O zmierzchu, poza zimą, z bramy wylatują nietoperze (`render/OldAir.java`).
- **Kamienny krąg**: nocą i w mgliste poranki leży w nim mgła, a w głębi nocy krążą blade światła. Gasną, gdy ktoś zbrojny podejdzie.
- To tylko obraz: pielgrzymi nie liczą się do ludności i nic z tego nie jest zapisywane.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Dożynki z bliska (update193)**

- **Zabawa** (`render/Revel.java`) trwa ok. 56 sekund. Samo święto w symulacji nadal zajmuje 0,45 dnia (niecałe 4 sekundy) i kosztuje tyle samo: tancerze i goście są tylko do oglądania i nie liczą się do ludności.
- **Grajkowie**: lutnia, piszczałka i bęben (`Figure.Anim.STRUM`, `TOOTLE`, `DRUMMING`). Melodia (`Ambience.feastTune`) dochodzi z placu, a muzyka gry na ten czas ścicha (`Soundtrack.giveWay`).
- **Tańce**: na zmianę pary (`SWING`) i łańcuch wokół ogniska (`RING`).
- **Goście** przy stołach wznoszą kubki (`TOAST`), inni klaszczą (`CLAP`).
- **Na placu** (`Structures.feast`): stoły z chlebem, serem, pieczenią i dzbanami, wieniec dożynkowy na słupie i girlanda z lampionami, które świecą po zmroku.
- Alarm, ulewa albo upływ 14 dni kończą zabawę wcześniej.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Zima z bliska (update192)**

- **Sople** (`Structures.icicles`) wiszą na okapach domów, gęściej tam, gdzie spływa woda. Pojawiają się i znikają razem ze śniegiem.
- **Zabawy na śniegu** (`render/Yard.java`) zastępują zwykłe, gdy śniegu jest dość:
  - śnieżki: dwie strony, każdy lepi, celuje i odskakuje, a kula leci łukiem i rozpryskuje się (`Sfx.Cue.SNOWBALL`);
  - bałwan: dzieci toczą po kolei trzy kule, a na koniec dostaje oczy, nos z marchwi, szalik i wiadro albo kapelusz. Stoi do odwilży i wtedy maleje;
  - ślizgawka: rozbieg, ślizg z rozłożonymi rękami i powrót do kolejki. Lód wygładza się w miarę ślizgania (`SmallLife.ice`).
- Nowe ruchy dzieci: `Figure.Anim.THROW`, `GLIDE`, `PUSH`.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Drobne życie łąk i lasu (update191)**

- **Motyle** (`render/SmallLife.java`, `Wing.frag`): sześć odmian, od bielinka po pawika. Latają od kwiatu do kwiatu, siadają i powoli składają skrzydła. Są tam, gdzie shader terenu maluje kwiaty, bo gra liczy ten sam szum (`noise`, `bloom`).
- **Ważki** nad rzekami, jeziorami i bagnami: krótki zryw i zawis. **Nartniki** na jeziorach i bagiennych oczkach, z kręgami na wodzie.
- **Ule** (`render/bake/Skeps.java`): trzy słomiane kosze pod daszkiem na skraju sadu, zimą ze śniegiem. Pszczoły kłębią się przy wlotach i latają na kwiaty, a wiosną na drzewa w sadzie. Z bliska słychać brzęczenie (`Ambience.Bed.HIVES`).
- **Płatki** z kwitnących drzew owocowych sypią się wiosną, mocniej w podmuchu (`Leaves`).
- Pojawiają się w dzień i przy suchej pogodzie: najliczniej latem, zimą wcale. Przed deszczem znikają stopniowo. Widać je z bliska, powyżej zoomu 70 nie są rysowane.
- To tylko wygląd: położenie wynika z czasu, nic nie jest zapisywane. **Sprite'y nie są przeliczane**, obraz uli powstaje przy wczytywaniu regionu.

**Domy w ruchu (update190)**

- **Drzwi** (`render/Household.java`, `Structures.leaf`): otwierają się na zewnątrz w trzech etapach, widać ciemną izbę, a wieczorem na próg pada światło. Skrzypią cicho (`Sfx.Cue.DOOR`).
- **Kto wychodzi**: domownicy stają przed progiem na kilkanaście sekund i wracają, a dzieci wołane do domu wbiegają przez otwarte drzwi. Domownicy są tylko do oglądania, jak kupujący przy straganach: nie liczą się do ludności.
- **Okiennice** zamykają się na noc, każdy dom o swojej porze, a także w ulewie, śnieżycy i podczas alarmu. Przez zamknięte prześwituje mało światła.
- **Pranie** (`Structures.washing`): na ok. cztery domy przypada jeden sznur obok chaty (najwyżej trzy na wieś). W pogodny dzień gospodyni wiesza po kolei prześcieradło, koszulę, nogawice i ręcznik, a przed deszczem i nocą je zdejmuje. Zimą sznurów nie ma.
- Drzwi i okiennice to nakładki: z obrazka domu zostają tylko piksele, które się zmieniły, więc plik ze sprite'ami prawie nie rośnie.
- Chaty na bagnach mają zamiast drzwi odsuniętą plecionkę, więc tam nic się nie otwiera.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Ludzie na postoju (update189)**

- **Przestępowanie z nogi na nogę** (`Figure.Anim.EASE`): ciężar na jednej nodze, druga stopa odstawiona, kciuk za pasem, spojrzenie w lewo i w prawo. Głowa obraca się teraz osobno od tułowia (`Pose.headYaw`).
- **Poprawianie broni i narzędzi** (`FIDDLE`): włócznik opiera się oburącz na drzewcu, miecznik ogląda ostrze, łucznik próbuje cięciwy, drwal i rolnik podrzucają narzędzie na ramieniu, a kto ma puste ręce, ten się przeciąga.
- **Mróz** (`COLD`): zimą i w śnieżycy ludzie chuchają w dłonie, zacierają je i tupią.
- **Kiedy** (`WorldSprites.stirring`): każdy ma własny rytm, naraz rusza się ok. 12% stojących. Nikt tego nie robi podczas alarmu ani przez 8 sekund po ostatnim ciosie w polu widzenia.
- Dotyczy wieśniaków, żołnierzy, lorda pieszo i nocnego stróża.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Zwierzęta na postoju (update188)**

- **Otrząsanie się** (`Animals.Anim.SHAKE`): skręt idzie falą od barków do ogona, uszy latają na boki, łeb kontruje. Wszystkie zwierzęta robią to od czasu do czasu, często po wstaniu z ziemi, a w deszczu ok. cztery razy częściej i wtedy lecą z nich krople.
- **Zwyczaj gatunku** (`Animals.Anim.HABIT`, `Habit`): koń i muł grzebią kopytem, owca i jeleń skubią bok, pies siada i drapie się tylną łapą, wilk przeciąga się i ziewa, świnia siada i się rozgląda.
- Zwyczaj ma wejście, pętlę i wyjście (`world/Posture.java`), więc zwierzę spłoszone w połowie najpierw szybko wraca na nogi.
- **Szczęka** owcy, jelenia i konia rusza się przy jedzeniu, a owcy i jelenia także przy przeżuwaniu na leżąco.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Dźwięki pożaru, pogody i pobojowiska (update187)**

- **Pożar** (`Ambience.Bed.BLAZE`): płonące domy mają własny, niski szum z trzaskami i słychać je z tej strony ekranu, po której się palą. Dotąd używały dźwięku ogniska.
- **Zawalenie** (`RAFTERS`, `COLLAPSE`): dach i ściany walą się z hukiem, w chwili gdy `HouseWorks` pokazuje to na ekranie. Lecą przy tym kurz, drzazgi i iskry. Zgliszcza potrzaskują jeszcze przez dzień (`EMBERS`).
- **Budowa** (`ADZE`): drugi cieśla ciosa belkę toporem ciesielskim, pierwszy dalej używa młotka.
- **Deszcz** (`RAIN_ROOF`, `RAIN_WATER`): z bliska osobno słychać krople na dachach wioski i na wodzie.
- **Zboże** (`CORN`): dojrzały, nieskoszony łan szeleści, tym mocniej, im silniejszy podmuch.
- **Pobojowisko** (`LOOSE_IRON`): porzucone hełmy, kolczugi i broń czasem brzękną na wietrze.
- Wszystkie dźwięki są liczone w kodzie, bez plików audio. Sprite'y nie są przeliczane.

**Pożar i odbudowa domów (update186)**

- **Pożar w etapach** (`render/HouseWorks.java`, `Structures.open`): ogień chwyta z jednego końca i idzie wzdłuż dachu. Najpierw znikają płaty strzechy z żarzącym się brzegiem i odsłaniają krokwie, potem walą się krokwie i ściany, a na końcu zostaje ruina. Płomienie schodzą niżej razem z domem.
- **Dom ugaszony** zostaje z osmalonymi dziurami i jest naprawiany przez ok. 2,5 dnia.
- **Budowa** nowego i spalonego domu trwa na ekranie 3 dni: ściany rosną od ziemi, potem stoi jasna więźba, a na końcu dach kryty od okapu. Przed domem jest rusztowanie i belki, przy pracy stoi dwóch cieśli, słychać młotki.
- Przejścia liczy shader (`FrameBatch.part`, `Sprite.frag`), więc są płynne i nie wymagają obrazka na każdy etap.
- To tylko wygląd: dla rozgrywki dom stoi od razu, tak jak dotąd. Stan budowy nie jest zapisywany.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Ruiny i porzucona broń (update185)**

- **Ruiny według zabudowy** (`Structures.ruin`, `styledRuin`): dotąd każdy spalony dom był taką samą niską skrzynką. Teraz szachulec zostawia osmalone słupy, resztki gliny i gołą plecionkę, kamień stoi bez dachu ze szczytem i kominem, dom na bagnach zostaje na palach z dziurą w podłodze, a zrąb ma nadpalone bale wokół komina.
- W środku leżą krokwie, popiół, palenisko z kociołkiem, a przed domem drzwi i rozbity dzban. Domy rzemiosła zostawiają ślad po swoim zajęciu: zboże, suszarnię ryb, poroże, piłę albo kowadło.
- **Sprzęt na pobojowisku** (`Structures.litter`, `Battlefield`): 10 rodzajów zamiast 4. Doszły złamany łuk, kołczan ze strzałami, topór, chorągiew w barwach strony, cała tarcza i kolczuga z rękawicą. Dawne cztery są dokładniejsze. Leży najwyżej 260 sztuk zamiast 180.
- Łucznik zostawia łuk lub kołczan, a poległy dowódca chorągiew. To tylko wygląd, tego sprzętu nie da się zebrać.
- **Sprite'y są przeliczane raz** przy pierwszym uruchomieniu.

**Ruch roślin i wody (update184)**

- **Zboże i sady** (`FrameBatch.limp`, `Sprite.vert`): dotąd stały nieruchomo. Teraz przez pole biegną fale zgodne z wiatrem i podmuchami, a drzewa owocowe kołyszą się jak pozostałe.
- **Gałęzie i liście** (`Sprite.frag`): z bliska każdy konar rusza się osobno, a liście drżą, mocniej w podmuchu. Wcześniej drzewo kołysało się tylko jako całość.
- **Rozchylanie** (`render/Parting.java`): zboże i krzaki ustępują przed idącym i podnoszą się za nim w ok. 1,7 s. Działa w 24 miejscach naraz, z pierwszeństwem dla pól.
- **Kilwater** (`Ripples.Wake`, `Ripple.frag`): za płynącą łodzią i brodzącym ciągną się dwa ramiona fali, poprzeczne fale i spieniona woda. Fala narasta po ruszeniu i zanika po zatrzymaniu, a w wąskim nurcie jest węższa.
- To tylko wygląd. `Sprites.java` i klasy z `bake` są bez zmian, więc sprite'y nie są przeliczane.

**Pobojowisko i ślady (update183)**

- **Ślady** (`render/Footprints.java`, `Print.frag`): zostają już nie tylko w śniegu, ale też w błocie po deszczu, na piasku, polach i bagnach. Mają dokładniejszy kształt: lewy i prawy but, podkowa, racice, łapa z pazurami, koleina z odciskami gwoździ, a wokół wyciśnięty brzeg. W mokrej ziemi stoi w nich woda. Ślady w ziemi znikają po ok. 3,5 dnia, w deszczu szybciej. Mieści się ich 14 tys. zamiast 7 tys.
- **Pogorzeliska** (`Battlefield.scorch`, `ScarMap`): pod płonącym domem i drzewem oraz pod ogniskiem ziemia czernieje. Są na niej popiół, węgle i osmalona trawa na brzegu, a w pęknięciach jeszcze przez jakiś czas świeci żar. Trawa odrasta przez kilka tygodni. Po wczytaniu zapisu ziemia pod ruinami jest od razu osmalona.
- **Odłamki** (`render/Debris.java`, `Chip.frag`): drzazgi z wyszczerbionymi końcami, grudy, krople i słoma mają własne kształty, cień na ziemi i koziołkują w locie. Leżą kilka do kilkunastu sekund zamiast 1-2.
- **Krew**: wokół plam są osobne krople różnej wielkości.
- To tylko wygląd. Znaczniki nie są zapisywane.

**Pogoda z bliska (update182)**

- **Deszcz** (`Precip.vert`, `Precip.frag`): 15 tys. kropel zamiast 9 tys., różnej wielkości, z jasną kroplą na czole smugi. Pada zasłonami, które przesuwają się z wiatrem.
- **Rozbryzgi** (`render/Splashes.java`, `Splash.frag`): z bliska krople rozpryskują się na ziemi i wodzie w koronę z kropelek i krąg. Powyżej wysokości widoku 48 nie są rysowane.
- **Śnieg**: 12 tys. płatków zamiast 7 tys. Z bliska widać sześcioramienne gwiazdki i zlepione kłaczki, które obracają się w locie.
- **Błyskawice** (`render/Bolt.java`): przy bliskim uderzeniu widać sam piorun z odgałęzieniami, świecący dokładnie tak długo jak dotychczasowy błysk. Błyski nie są jaśniejsze ani częstsze niż wcześniej. Piorun niczego nie niszczy. Wyłączenie efektów obrazu wyłącza też piorun.
- **Mgła nad wodą** (`Haze`, `mistBank` w `Smoke.frag`): długie, przesuwające się smugi zamiast kłębów jak z dymu.

**Efekty z bliska (update181)**

- **Ogień** (`Flame.frag`): płomień ma włókna gorącego gazu, które strzępią jego brzeg, niebieskawą, cieńszą nasadę i języki odrywające się u góry. Najdrobniejsze włókna są liczone tylko z bliska.
- **Żar i popiół** (`Flames.embers`): iskry nad ogniem są różnej wielkości, z cieńszym ogonem. Nad dużym pożarem wirują i opadają płatki popiołu.
- **Dym** (`Smoke.frag`): kłęby mają drobne zwoje z cieniem między nimi i ostrzejszy brzeg.
- **Iskry** (`render/Sparks.java`): błysk w miejscu zderzenia ostrzy, 7-14 iskier wzdłuż klingi zamiast 4-7 na wszystkie strony, białe na czole i pomarańczowe z tyłu. Odbijają się od ziemi.
- **Kurz** (`render/Dust.java`): kolor zależy od podłoża (piasek, ziemia, kamień), widać w nim ziarna, a po upadku lub zawaleniu się domu rozchodzi się po ziemi na boki.
- **Światło ognia** (`render/Glow.java`): krąg na ziemi jaśnieje łagodniej ku środkowi, a jego brzeg faluje razem z płomieniem.

**Teren z bliska (update180)**

- **Nowe rodzaje gruntu** (`render/GroundTiles.java`, `HerbMap`): kępy wysokiej trawy z cieniem u podstawy, koniczyna z główkami, piarg z kamieniami i głazami, błoto z odciskami kopyt i butów. Wyżej położony rodzaj zasłania niższy, więc granice przebiegają po źdźbłach i kamieniach.
- **Gdzie leżą** (`TerrainTexture.Painter.wild`): piarg pod stromymi zboczami i na skalistych wzgórzach, wysoka trawa przy bagnach, wrzosowiskach i skrajach lasów, błoto na bagnach, koniczyna płatami na łąkach. To tylko wygląd, bez wpływu na ruch i zbiory.
- **Malowane podłoże** (`TerrainTexture.DENSITY`): 8 zamiast 4 tekseli na jednostkę, więc ostrzejsze granice, bruzdy, drogi i brzegi. Przy stercie poniżej 1,8 GB zostają 4.
- **Woda** (`WaterMap`): drobne fale z nachyleniem i odblaskami słońca, piana jako siatka pęcherzyków na przyboju, brzegu i rzekach, wodorosty na dnie, dno falujące pod powierzchnią.
- **Naprawione**: ciemny, mokry pas przy brzegu zwężał się i znikał przy największym zbliżeniu, bo zależał od poziomu mipmapy. Teraz ma stałą szerokość (`Shoal`).

**Mapa świata i ekran tytułowy (update179)**

- **Mapa świata** (`ui/Chart.java`, `WorldMapArt`): rysowana jak na dawnych mapach, w rozmiarze, w jakim jest pokazywana (do 2048 zamiast 1024 pikseli). Szczyty ze śniegiem i cieniem po jednej stronie, pojedyncze drzewa, pagórki, linia brzegu z falami wzdłuż wybrzeża, róża wiatrów, statek i wąż morski. Papier ma włókna, plamy i zagięcia. Nazwy regionów są składane krojem interfejsu. Podgląd regionu na karcie używa tego samego rysunku.
- **Tło tytułu** (`ui/Dusk.java`): malowane w rozmiarze ekranu. Pięć pasm wzgórz oświetlonych od strony zachodu, śnieg na dalekich szczytach, lasy na grzbietach, niebo bez widocznych pasów koloru, klucz gęsi. Zamek ma okrągłe baszty, blanki, dachy z rzędami dachówek i bramę z kratą, obok stoi wioska z zapalonymi oknami. Świerki są rysowane gałąź po gałęzi.
- **Chmury** (`Dusk.clouds`): podświetlone od spodu, łączą się bez szwu przy przesuwaniu.
- **Napis tytułowy** (`TitleBanner.struck`): wypukły metal z książkowych wersalików, pod nim miecz. Gdy systemu czcionek nie ma, zostaje dawny napis z kresek.
- Ostatnie tło jest pamiętane (`TitleBackdrop.painted`), bo tytuł, mapa i ekran ładowania pokazują to samo.

**Ostry interfejs (update178)**

- **Litery** (`ui/Type.java`, `Letters.j3md`): wcześniej cały tekst był powiększeniem jednego obrazka z literami o wysokości 17 pikseli. Teraz każdy rozmiar ma własny obrazek, malowany z książkowego kroju zainstalowanego w systemie (na Windows Palatino Linotype, inaczej następny z listy `FACES`), z cienkim cieniem. Shader ustawia litery na całych pikselach. Rozmiar jest tak dobrany, żeby tekst nie był szerszy niż dotąd. Gdy systemu czcionek nie ma, zostaje stara czcionka silnika.
- **Ikony** (`ui/Relief.java`): rozkazy, wskaźniki i menu malowane w rozmiarze, w jakim są pokazywane, jako wypukły metal ze światłem z lewej góry i kolorem znaczenia (serce czerwone, żywność złota, broń stalowa).
- **Minimapa** (`Minimap.chart`): piksel mapy na piksel ekranu zamiast obrazka 128x128. Korony drzew, płycizny, linia brzegu, oczka wodne na bagnach, dokładniejsze drogi i cieniowanie. Dębowa rama ze złotą listwą. Widok kamery, znaczniki i kręgi rosną z ekranem.
- **Panele** (`UiStyle.board`, `framed`, `bevelled`): słoje drewna na dolnym i górnym pasku, przyciski z krawędzią, karta zaznaczenia w złotej ramce, paski wskaźników z połyskiem.
- **Rozmiar ekranu** (`UiStyle.fit`, `px`, `insets`): odstępy, ramki i kursor rosną z wysokością ekranu, punktem odniesienia jest 1080. Kursor na 4K ma 64 piksele zamiast 32.
- **Naprawione**: przy ekranie 16:10 najdłuższe nazwy rozkazów wychodziły poza przycisk. Teraz są składane mniejszą literą.

**Ruchome części budynków (update177)**

- **Koło młyna** (`Structures.millWheel`): osobny obrazek w 16 fazach dla każdego z 8 ustawień. Łopaty wynurzają się mokre i ociekają wodą, na rzece zostają kręgi i piana. W mroźną zimę koło staje w lodzie.
- **Brama palisady** (`palisadeGate`, `Walls.Ring.closed`): skrzydła obracają się na słupach w 9 fazach, w 1,3 s. Zamyka się na alarm jak dotąd, a rygiel zapada na końcu.
- **Studnia** (`WellSide`): w dzień kobieta przychodzi z domu z nosidłem, kręci korbą, spuszcza i wyciąga wiadro, po czym wraca z pełnymi cebrami. W alarm, nocą i w ulewę nikt nie przychodzi. Nowe `Figure.Item.PAILS` i `Figure.Anim.CRANK`. Studnia jest rysowana o 20% większa, żeby korba była na wysokości pasa.
- **Kuźnia**: w przerwie kowal hartuje żelazo w kadzi, z sykiem i kłębem pary.
- **Dźwięki** (`Sfx.Cue`): `MILL`, `WINCH`, `GATE`.
- To tylko wygląd: wodę noszą osoby spoza spisu mieszkańców, więc ludność i praca się nie zmieniają.
- **Pamięć**: 1535 MB pamięci karty (było 1507), `sprites.cache` 480 MB (było 470).

**Dźwięki z bliska (update176)**

- **Kroki** (`audio/Foley.java`): stopa słyszana w chwili, gdy dotyka ziemi. Inaczej brzmi trawa, bruk, śnieg, błoto, woda i deski mostu. U żołnierzy dochodzi szelest kolczugi. Marsz drużyny gracza nadal jest wspólnym tłem, więc jej kroki nie dublują się z nim.
- **Ładunki**: worek i drewno podnoszone oraz kładzione na ziemi.
- **Walka**: miecz wyciągany z pochwy na początku starcia, skrzypnięcie naciąganego łuku, ciało padające na ziemię (w kolczudze z brzękiem).
- **Oblężenie**: toczący się taran i drabina oparta o palisadę (wcześniej zwykłe tąpnięcie).
- **Otoczenie**: łopot sztandarów zależny od wiatru, zacumowane łodzie, osełka na kosie i na mieczu przy ognisku, trawa skubana przez owce, jelenie, konie i muły.
- **Zasięg**: drobne dźwięki cichną między zoomem 24 a 58. Upadki i taran słychać tak daleko jak walkę. Naraz gra najgłośniejszy dźwięk każdego rodzaju, z krótką przerwą.
- Zdarzenia zbiera `WorldSprites.drainHeard`. Obrazki się nie zmieniły, więc `sprites.cache` zostaje.

**Płynność ruchu (update175)**

- **Szesnaście kierunków** (`View.FINE`, `View.facing`): chód, noszenie i bieg ludzi, kłus i galop jeźdźców, chód i bieg zwierząt oraz wozy mają 16 widoków dookoła zamiast 8. Pozostałe ruchy mają 8. Kierunek połówkowy to numer 0-7 z dodaną ósemką.
- **Kurs z ruchu** (`world/Course.java`): rysowany kierunek wynika z drogi, którą postać naprawdę przeszła. Wcześniej ktoś idący 20 stopni w bok od jednego z ośmiu kierunków sunął bokiem, a na granicy dwóch kierunków obrazek migotał. To tylko rysunek: rozgrywka i zapis gry dalej używają `facing` 0-7.
- **Więcej klatek**: chód 24 zamiast 20, bieg dzieci 18 zamiast 12, praca i ciosy 24, druga odmiana pracy 20 zamiast 16, przerwa w pracy 28, upadki 17-19, schylanie się po ładunek 17 zamiast 12, wejście na palisadę 26 zamiast 14, jeździec i zwierzęta 16-20. Trafienia, parowanie i przejścia między ruchami też mają więcej klatek.
- **Zwierzęta** (`Posture`): schylanie głowy, skubanie, rozglądanie się i kładzenie się płyną, zamiast przeskakiwać o całą klatkę.
- **Pamięć**: 1507 MB pamięci karty na obrazki (było 1065), plik `sprites.cache` 470 MB (było 333). Wypiekanie trwa około 7,5 minuty na 2 rdzeniach (było 5). Próg pełnej gęstości to teraz 3,6 GB pamięci Javy, czyli komputer z około 15 GB RAM.

**Ptaki, łodzie, taran i sztandary (update174)**

- **Ptaki** (`Animals.plumage`, `feather`, `fan`): skrzydła i ogony z osobnych piór: lotki dłoni, lotki ramienia i pokrywy. Orzeł ma rozstawione palce lotek, hak dzioba i szpony, mewa czarne końce skrzydeł i czerwoną plamkę na dziobie, kaczor lusterko z białą obwódką i zakręcone pióra ogona. Szpaki, wrony i gołębie mają oczy, palce i złożone skrzydła.
- **Ryba**: łuski, plamki, skrzela i promienie w płetwach.
- **Sztandar** (`Structures.banner`, `flying`): gęstsza tkanina z drobną falą, złota lamówka, frędzle, miecz i korona haftowane po obu stronach, kółka na drzewcu i sznur z chwostami. Pole nadal ma kolor lorda.
- **Łodzie i barka** (`boat`): klepki na zakładkę z nitami, wręgi, deski na dnie, dulki, zwój liny. Łódź na brzegu ma wstawioną nową klepkę, młotek i wióry.
- **Taran** (`ram`): dach z zachodzących na siebie skór zszytych rzemieniem, koła z desek z obręczą, zastrzały i oploty, a na końcu belki żelazna głowa barana.
- **Drabina** (`ladder`): wiązane szczeble, sęki, żelazne haki i kolce.
- **Stos sygnałowy** (`beacon`): łupane kamienie, popiół, słup ze szczeblami i żelaznym koszem, chrust z gałązek, beczka smoły.

**Szybsze wypiekanie (update173)**

Na 2 rdzeniach pełne wypiekanie trwa około 5 minut zamiast 13. Obrazki są te same, z różnicą średnio 0,7 na 255.

- **Kolejka** (`Sprites`): obrazki bierze się po jednym ze wspólnej listy, od największych. Wcześniej wszystkie domy trafiały do jednego rdzenia, a reszta czekała.
- **Pamięć**: płótno domu zajmuje ponad 250 MB, więc duże obrazki rysuje naraz tylko tyle wątków, na ile starcza pamięci (`Job.room`).
- **Kończyny i ich cienie** (`Raster.capsule`, `splatCapsule`): liczone jednym wzorem zamiast setek kul.
- **Kolor raz** (`Raster.shade`): najpierw ustala się, co widać, a dopiero potem liczy kolor, światło i fakturę.
- **Strony atlasu** (`BlockCodec`, `Sprites.lay`): sprawdza się 14 najlepszych podziałów bloku zamiast 64, a obrazki układa się na stronie równolegle. Jakość spada o 0,06 dB.

**Teren (update172)**

- **Faktura gruntu** (`render/GroundTiles`): osiem rodzajów podłoża rysowanych raz przy wczytywaniu, w tle, na powtarzalnym kaflu 20×20 jednostek (2048×2048, około 100 pikseli na jednostkę): trawa ze źdźbłami i chwastami, ziemia z grudami i kamykami, piasek z falami i muszlami, popękana skała, bruk, ściółka z liśćmi i gałązkami, odcień liści, kwiaty. Shader nakłada je na malowaną mapę, więc kolory krajobrazu zostają te same.
- **Mapa podłoża** (`TerrainTexture.Painter.kinds`, `KindMap`): mówi shaderowi, gdzie jest trawa, ziemia, piasek i skała; reszta to ściółka.
- **Przejścia**: tam, gdzie spotykają się dwa podłoża, widać to, które w danym miejscu wystaje wyżej. Trawa wchodzi źdźbłami na ścieżkę i rośnie w spoinach bruku.
- **Brzegi**: linia wody ma ostrą krawędź, przy rzekach i jeziorach leżą otoczaki, a dno widać przez płytką wodę.
- **Urwiska**: płyty i spękania ułożone wzdłuż ściany, mech na półkach.
- **Śnieg**: cienka pokrywa leży między źdźbłami, a gruba ma zwianą skorupę.
- **Głazy i kopalnia** (`Structures.crag`, `boulder`, `mine`): łupane skały z płaskimi ścianami, porostami i mchem; kopalnia ma obudowę z belek, tory i wózek z rudą.
- Przy oddaleniu powyżej 170 faktura nie jest czytana. Dodatkowa pamięć karty około 50 MB.

**Domy rzemiosł, obóz, mury i wozy (update171)**

Wszystko w `Structures`.

- **Wspólne części**: `drum` (okrągłe rzeczy z klepek lub kamienia), `cask`, `bucket`, `sack`, `sheaf`, `sawnEnd` (słoje na ściętym pniu), `grindstone`, `axe`, `louvre`, `hoop`.
- **Spichlerz** (`granary`, `rick`): szkielet z belek, żaluzje, klepisko z cepem, snopy, brogi ze słomy w warstwach, przywiązane linami z kamieniami.
- **Dom rybaka** (`fishHouse`, `hung`, `mesh`): smołowane deski na zakładkę, ryby z ogonem, okiem i brzuchem, sieć z oczkami, korkami i ciężarkami, łódź z klepkami, wiosła, kosze na kraby, kotwica.
- **Dom myśliwego** (`lodge`, `stretched`): bale ze słojami uszczelnione gliną, czaszka jelenia z porożem, skóry rozpięte sznurkami w ramach, łuk i włócznie.
- **Tartak** (`sawmill`): piła z zębami w ramie, zastrzały, słoje na pniach, deski różnych odcieni, wióry, siekiera w pniu.
- **Kuźnia** (`smithy`): narożniki z ciosów, palenisko z osobnych węgli pod okapem, miechy, kowadło z młotkiem, podkowy i łańcuch na belce, miecze z jelcem, koło i szlifierka.
- **Studnia, pomnik, kapliczka, kram, targ, młyn, kamienny krąg, fort i ruina** także od nowa albo z nowymi detalami. Kamienie kręgu (`menhir`) są nieregularne, z porostami i mchem.
- **Obóz** (`tent`, `pavilion`, `shelter`): szwy, zęby na kolorowym pasie, zrolowane poły, odciągi ze śledziami, łata, posłanie, tarcza i hełm. Pawilon ma wybrzuszone płótno, frędzle, upiętą zasłonę i dywan. Szałas ma skóry z postrzępionym brzegiem i gałęzie z igłami.
- **Mury** (`stakes`, `palisadeGate`, `hewn`, `splinters`): ostrza ciosane siekierą, sęki, oploty na każdym palu, drzazgi po złamaniu, brama z okuciami, zastrzałami i ryglem.
- **Wóz** (`cart`): koła z dzwon i żelaznej obręczy, skrzynia z osobnych desek, wiadro i latarnia, dokładniejsze ładunki.
- Pamięć karty 1066 MB, plik `sprites.cache` 334 MB.

**Drzewa i uprawy (update170)**

- **Liście** (`Trees.leaf`, `mass`): korony są złożone z osobnych liści zamiast gładkich brył, z ciemnym wnętrzem i jasnym wierzchem.
- **Gatunki** (`Trees.broadleaf`, `conifer`): dąb, dzika czereśnia (wiosną kwitnie, jesienią czerwienieje), brzoza i buk, a wśród iglastych świerk z szyszkami i sosna. Gatunek wynika z wariantu drzewa, więc układ lasu się nie zmienia.
- **Kora i pień** (`furrowed`, `trunk`, `bough`, `twigs`): osobna kora dla dębu, czereśni, buka, sosny i brzozy, korzenie przy ziemi, konary i gałązki widoczne zimą.
- **Podszyt** (`underfoot`): trawa i paproć u stóp drzew, a jesienią także opadłe liście i muchomory.
- **Martwe drzewa** (`withered`, `snag`): odłamany pień z drzazgami i hubami.
- **Sad, krzewy, trzciny**: jabłoń z kwiatami i jabłkami, krzewy z liści, trzcina z wstęg z pałkami.
- **Uprawy** (`Crops`): zboże ze źdźbłami, ziarnistym kłosem, ośćmi oraz makami i chabrami; rzepa z karbowanymi liśćmi i fioletowo-białym korzeniem; len z pięciopłatkowymi kwiatami; gęstsze ściernisko i snop przewiązany powrósłem.
- Pamięć karty 1061 MB, plik `sprites.cache` 331 MB.

**Koń i zwierzęta (update169)**

- **Sierść i pióra** (`Mat.Grain`): `COAT` (krótka sierść), `DAPPLE` (jabłkowity siwy koń gracza), `SHAG` (kudły wilka i psa), `FEATHER` (pióra). Idą razem z ciałem, jak kolczuga.
- **Koń** (`Animals.saddled`, `tack`): łopatka, pierś, zad, żebra, stawy, ścięgna, szczotki na pęcinach i skarpetki; głowa z ganaszami, chrapami i okiem; grzywa z 18 pasm, ogon z 7.
- **Rząd koński**: czaprak ze złotym obszyciem i frędzlami, wysokie siodło z ćwiekami, strzemiona pod stopami lorda, napierśnik i podogonie z guzami, ogłowie z kółkiem wędzidła.
- **Inne zwierzęta**: owca z runem w kosmykach, jeleń z grzywą i koroną poroża, muł z towarem w koszach i kantarem, wilk z najeżonym karkiem, pies z kołnierzem i językiem, świnia ze szczeciną i łatami, drób z lotkami, sterówkami i palcami.
- **Nogi** (`Animals.legs`): mięśnie, stawy, racice albo palce.
- Ptaki w locie i na wodzie mają tylko nową fakturę piór. Pamięć karty 1058 MB.

**Budynki (update168)**

- **Gęstość** (`Sprites.SCALE`): budynki, drzewa i rzeczy mają 72 piksele na jednostkę zamiast 40. Najbliższy zoom pokazuje ich 39 na ekranie 1080p, 51 na 1440p i 77 na 4K. Przy małej pamięci Javy (poniżej 3,3 GB) zostaje 40.
- **Powierzchnie** (`Structures`): strzecha w warstwach z postrzępionym brzegiem, mchem i siwymi łatami; kamienie różnej długości i barwy ze spoiną i mchem przy ziemi; deski ze słojami, sękami i gwoździami; tynk z zaciekami, pęknięciami i miejscami odsłoniętą plecionką; łupek i gont (`slates`) z obsuniętymi płytkami. Wzór idzie wzdłuż ściany, więc jest równy także na domach stojących ukośnie.
- **Szkielet chaty** (`frame`): kwadratowe belki z kołkami w czterech układach zastrzałów. Środkowy słup nie przechodzi już przez drzwi.
- **Okna i drzwi**: szybki w ołowiu, ramy, parapety, okiennice z listwami, a przy drzwiach futryna, zawiasy, kołatka i kamienny stopień.
- **Dachy**: snopki na okapach i szczytach, kalenica przyszyta prętami leszczyny, wałki na narożach, końce płatwi pod szczytem, trawa i kwiaty na darni.
- **Przy domach**: beczki na deszczówkę, ławy, drewno na opał, drabina, koło od wozu, skrzynki z kwiatami, warkocze cebuli, bluszcz, a przy stodole wyciąg z liną i rozsypane siano.
- Domy rzemiosł, młyn, fort, ruina i studnia mają nowe powierzchnie i dachy.
- Pamięć karty 1055 MB, plik `sprites.cache` 327 MB.

**Wieśniacy (update167)**

- **Strój według zajęcia** (`Figure.trade`, `headwear`): rolnik ma słomkowy kapelusz i chustę na szyi, drwal skórzany kubrak i czapkę, myśliwy z łukiem kaptur z peleryną, rybak czerwoną czapkę i woskowany fartuch, kowal skórzany fartuch i opaskę, pasterz filcowy kapelusz, baranicę i torbę, a powołany pod broń przeszywanicę i skórzaną czapkę. O stroju decyduje to, co ma w ręku.
- **Druga para postaci** (`Body.NEIGHBOUR`, `MAID`): brodaty mężczyzna w czepcu i dziewczyna z warkoczami, wstążkami i koralami. Tak wygląda co drugi mieszkaniec (`Settlement.Villager.variant`). Mają osobne klatki dla najczęstszych prac, a przy pozostałych i pod bronią wyglądają jak pierwsza para (`Body.plain`).
- **Kobiety**: spódnica w fałdach, spod której wystaje halka, fartuch z haftem i kieszenią, sznurowany stanik, chusta zawiązana z tyłu.
- **Włosy i brody**: ciemne, jasne, rude i siwe, cztery rodzaje zarostu.
- **Narzędzia i ładunki**: motyka z tuleją i ostrzem, brodaty topór, worek ze szwem i wiązaniem, kłoda ze słojami i sękami, pleciony kosz z rybami, a u pasterza z serami i dzbanem mleka.
- Pamięć karty 960 MB, plik `sprites.cache` 290 MB. Próg pełnej gęstości to teraz 3,3 GB pamięci Javy.

**Ostrość postaci i detal żołnierzy (update166)**

- **Gęstość** (`Sprites.FIGURE_SCALE`): ludzie i zwierzęta mają 64 piksele na jednostkę modelu zamiast 32. Najbliższy zoom na ekranie 1080p pokazuje 66 pikseli na jednostkę, więc dotąd klatki były tam rozciągane dwukrotnie.
- **Faktura materiałów** (`Mat.Grain`): kółka kolczugi, pikowanie, fałdy tkaniny, włosy, skóra, słoje drewna, blacha. Liczona z miejsca na danej części ciała, więc porusza się razem z nią.
- **Żołnierz**: kolczy kaptur i spódnica, kapalin z nitami, grzbietem i paskiem pod brodą, naramienniki z dwóch blach, nałokietniki, rękawice z mankietami, buty z wywiniętą cholewą, dwudzielna tunika z krzyżem, pas z klamrą.
- **Lord**: płyty na goleniach i kolanach, hełm z koroną i policzkami, łańcuch, płaszcz w fałdach z futrem i złotym brzegiem, broda.
- **Broń**: tarcza w barwach z krzyżem, okuciem, nitami i umbem, miecz ze zbroczem i jelcem, włócznia z tuleją i liściastym grotem, łuk z owijką i rogowymi końcami, kołczan ze strzałami i paskiem.
- **Wszyscy**: twarz z oczami, brwiami, nosem, policzkami i ustami, dłonie z palcami zaciśniętymi na tym, co trzymają.
- **Pamięć**: 25 stron atlasu, 822 MB pamięci karty (było 262), plik `sprites.cache` 238 MB (było 89). Obrazy czekają na ułożenie spakowane (`Job.fold`), inaczej wypiekanie wymagałoby kilku gigabajtów.
- **Słabsze komputery**: gdy Java ma mniej niż 3,6 GB (domyślnie dostaje jedną czwartą pamięci RAM), postacie mają 36 pikseli na jednostkę. Ręcznie: `-Dsprites.figures=48`, zakres 24-96.

**Łodzie i broń pod śniegiem (update165)**

- **Łodzie przy brzegu** (`render/Landing.java`, `Structures.moored`, `hauled`): wolne kadłuby wioski (`Settlement.boats`) i łodzie rybaków, którzy są na lądzie. Dotąd nie było ich widać wcale. Jedne stoją na linie dziobem do brzegu, z wiosłami, siecią i czerpakiem, inne leżą na brzegu dnem do góry, na dwóch belkach, z garnkiem smoły.
- Gdy rybak wypływa, ostatnia łódź znika z miejsca, a gdy wraca, pojawia się znowu. Tylko wygląd: liczba łodzi i handel nimi bez zmian.
- **Śnieg na łodziach**: zbiera się jak na dachach (maska `WEATHERED`), od pierwszego opadu po roztopy. Zimą cumująca łódź prawie nie kołysze się w lodzie.
- **Stosy broni w obozie** (`camp:snow`, `Structures.armsStack`): śnieg narasta razem z namiotami, na rantach tarcz, węźle i ziemi pod włóczniami. Barwy rodu na tarczach zostają czytelne.
- Atlas: 8 stron (ósma 3606 z 4096 wierszy), pamięć karty 262 MB.

**Pasterze i rybacy (update164)**

- **Pasterz** (`Settlements.watch`, `WorldSprites.watching`): na warcie przy stadzie opiera się na kosturze, gwiżdże na psa albo siada i gra na fujarce (nie zimą i nie w ulewie). Przed końcem warty wstaje. Sposób losuje się na każdą wartę, poza generatorem świata.
- **Kostur** (`Figure.Item.CROOK`): zakrzywiony, wcześniej pasterz nosił włócznię z grotem. Do domu niesie kosz (mleko i ser), a nie upolowaną zwierzynę.
- **Pies** (`Dogs`): po gwizdnięciu rusza wokół stada, zamiast czekać.
- **Rybak na brzegu** (`Anim.WORK2`, `PAUSE`, `TAKE` dla `ROD`): zacina, wyciąga rybę i zdejmuje ją z haczyka, a w przerwie patrzy na wodę spod dłoni. W marszu żyłka jest nawinięta na wędkę.
- **Rybak w łodzi** (`WorldSprites.fishing`, `HAUL`, `LET_GO`, `STOW`, `SWIG`): na zmianę wędka i sieć wybierana przez burtę, a pomiędzy nimi łyk z bukłaka.
- **Dźwięki** (`Sfx.Cue.WHISTLE`, `PIPE`): gwizd i trzy frazy fujarki z dźwięków D E G A C, wspólnych dla wszystkich skal muzyki. Naraz gra jedna fujarka. Ryba i sieć pluskają i robią kręgi na wodzie.
- Usunięte arkusze kobiety z włócznią i mieczem: kobiet nie powołuje się pod broń. Atlas nadal ma 8 stron (ósma 3559 z 4096 wierszy), pamięć karty 262 MB.

**Lord w siodle (update163)**

- **Ciosy** (`Animals.Ride.CUT`, `CUT_NEAR`, `FLOW`, `FLOW_BACK`, `READY`): w dół po prawej stronie konia i w poprzek nad jego szyją, jeden płynnie w drugi, z opuszczeniem miecza z ramienia przed walką.
- **Reakcje** (`PARRY`, `BENT`, `LURCH`, `HIT`): zasłona tarczą, zgięcie po ciosie w korpus, rzut do przodu po ciosie z tyłu i odchylenie głowy. Wybór jak u pieszych (`Unit.taken`).
- **Koń w walce** (`Animals.WAR_HORSE`): drepcze w miejscu i rzuca łbem. Raniony jeździec: mniej więcej co trzeci raz koń rży, nie częściej niż co 3-8 s.
- **Śmierć w siodle** (`Figure.Anim.TUMBLE_LEFT`, `TUMBLE_RIGHT`, `Unit.unhorsed`): lord spada na bok, a koń ucieka.
- **Koń dęba** (`Animals.Ride.REAR`, `Mounts.salute`): po zdobyciu wioski albo zdjęciu oblężenia koń zwycięskiego lorda, jeśli jest do 34 jednostek od niej, staje dęba, a lord unosi miecz. Ruch lub walka przerywa to od razu.
- Tylko wygląd i dźwięk: siła i tempo ciosów bez zmian. Ósma strona atlasu ma 2773 z 4096 wierszy, pamięć karty 255 MB.

**Lżejszy atlas (update162)**

- **Cienie osobno** (`Sprites.packShadows`, `Frame.shadow*`): postać i jej cień miały wspólny prostokąt, w większości pusty. Teraz ciała są przycięte ciasno, a cienie leżą na własnych stronach w połowie rozmiaru, jednakowe tylko raz.
- **Pamięć karty**: 245 MB zamiast ok. 445 MB. Strony ciał: 8 zamiast 10 (ósma ma 1413 z 4096 wierszy), do tego jedna pełna i jedna mała strona cieni.
- **Formaty**: kolor w BC7 (bajt na piksel), maska barw i śniegu oraz cienie w RGTC1 (pół bajta). `BlockCodec.packMask` zastąpił `packPair`.
- **Mniej rysowania**: `FrameBatch` ma osobne siatki ciał i cieni, a cienie idą w jednym lub dwóch wywołaniach zamiast po jednym na stronę.
- Wygląd postaci się nie zmienił, brzegi cieni są odrobinę miększe. Karty bez BC7 działają jak dotąd, na stronach rozpakowanych.

**Dzieci i zwierzęta domowe (update161)**

- **Dzieci** (`render/Yard.java`, `Figure.Body.BOY`, `GIRL`): bawią się w berka, tańczą w kole, grają w kości, karmią kury, stoją i patrzą. Gdy przez wioskę przechodzi drużyna jej właściciela, przerywają zabawę i machają.
- **Bezpieczeństwo**: na alarm, przy pożarze, obcych wojskach, w nocy i w ulewie biegną do najbliższych drzwi i znikają z placu. Nic w świecie o nich nie wie: nie liczą się do ludności i nie można ich trafić.
- **Kury z kogutem, gęsi i świnie** (`Animals.poultry`, `Animals.pig`): dziobią, ryją, kładą się na noc, a przed biegnącym dzieckiem i psem uciekają, trzepocząc. Gęsi są tylko w wioskach nad wodą.
- Liczba zależy od ludności: dziecko na czterech dorosłych (do 6), do 6 kur, do 3 gęsi i 2 świń.
- **Dźwięki**: gdakanie, gęganie i chrząkanie dochodzą od konkretnego zwierzęcia (`Sfx.Cue.CLUCK`, `HONK`, `GRUNT`). Dzieci są nieme.

**Walka z bliska (update160)**

- **Cios za ciosem** (`Figure.Anim.FLOW`, `FLOW_BACK`): gdy po jednym ciosie idzie drugiego rodzaju, koniec pierwszego jest zamachem do następnego, bez powrotu do postawy. O tym, kiedy tak jest, mówi `Unit.flowing`.
- **Postawa** (`READY`): broń podnosi się przed walką i opada po niej, zamiast przeskakiwać.
- **Praca nóg**: walczący wchodzi w cios o ćwierć jednostki i cofa się z zasięgu, a między ciosami lekko się kołysze. Tylko w rysunku, pozycje w świecie się nie zmieniają.
- **Trafienia**: odrzucona głowa (`HIT`), zgięcie wpół (`BENT`), rzut do przodu po ciosie z tyłu (`LURCH`).
- **Upadki**: na lewy albo prawy bok po ciosie z flanki, a czasem i z przodu (`DEATH_LEFT`, `DEATH_RIGHT`, zapisywane w `Unit.onSide`). Upadek na twarz idzie teraz przez kolana.
- Zasady walki, obrażenia i tempo ciosów się nie zmieniły.

**Praca w wiosce (update159)**

- **Druga wersja pracy** (`Figure.Anim.WORK2`): pielenie motyką zamiast kopania, siekiera i cep z drugiego ramienia, drobne uderzenia młota z obracaniem żelaza, zbieranie obiema rękami.
- **Chwila wytchnienia** (`PAUSE`, trzy uderzenia): otarcie czoła, splunięcie w dłonie, ostrzenie kosy, rozprostowanie pleców. Po niej wieśniak zwykle zmienia sposób pracy. Kolejność wybiera `Unit.stroke`, inną dla każdego i za każdym razem.
- **Płynne wejście i wyjście** (`TAKE`): narzędzie schodzi z ramienia do pierwszego uderzenia i wraca po ostatnim.
- **Podnoszenie i odkładanie ładunku** (`LIFT`): przyklęk, chwyt, worek, kłoda, kosz albo zwierzyna na barki. Postać jest rysowana w miejscu, a potem dogania swoje położenie w świecie.
- Każdy pracuje we własnym tempie (0,9-1,1), a dźwięki narzędzi milkną na czas przerwy; słychać za to ostrzenie kosy.
- To tylko rysunek i dźwięk: plony, czas pracy i ekonomia się nie zmieniły.

**Ptaki i zwierzyna (update158)**

- **Mewy, kaczki i orły** (`render/Fowl.java`, rysunek `Animals.fowl`): każde trzymają się swojej okolicy i odzywają się stamtąd, gdzie są. Tylko dla oprawy, nie są zapisywane.
  - Mewy krążą nad brzegiem morza, lecą za łodzią rybacką i siadają na wodzie albo na plaży.
  - Kaczki pływają po jeziorach i spokojnych odcinkach rzek, nurkują ogonem do góry, zrywają się, gdy ktoś podejdzie, a na zimę odlatują.
  - Orzeł szybuje nad wzgórzami za dnia i przy dobrej pogodzie.
- **Ryk jelenia** (`Animals.roar`, `BeastSounds.roaring`): jesienią ryczy konkretny byk na mapie, z wyciągniętą szyją i parą z pyska, a po kilku sekundach odpowiada mu najbliższy rywal. Najczęściej w nocy i o świcie.
- Głosy mewy, kaczki, orła i jelenia zniknęły z `audio/Wildlife.java`, które odtwarzało je bez zwierzęcia. Kukułka, dzięcioł, skowronek, kruk i bąk nadal są tylko słyszane.

**Zima (update157)**

- **Ślady na śniegu** (`render/Footprints.java`, `Shaders/Print.*`): buty, kopyta, łapy i koleiny wozów. Zacienienie zagłębienia liczy karta, od strony słońca. Ślad zasypuje się w ok. 7 dni gry, w śnieżycy do 9 razy szybciej, a z odwilżą znika. Pierścień mieści 7000 śladów, najstarsze bledną, zanim zostaną nadpisane. Nie ma ich na wodzie, mostach i na wydeptanych drogach, gdzie leży błoto pośniegowe. Nie są zapisywane.
- **Para z ust** (`Dust.breathe`): zimą oraz w mroźne noce i poranki późnej jesieni, u ludzi i koni, przy zbliżeniu do 62. Pracujący i walczący oddychają częściej.
- **Śnieg na namiotach**: osobne klatki z namalowanym śniegiem (`Raster.snowed`), bo maska namiotu niesie barwy frakcji. Namiot bieleje podczas opadu, rozbity po opadzie zostaje czysty, a przy zwijaniu śnieg spada. Barwione płótno zostaje widoczne.
- **Śnieg na wozach**: zwykłą maską śniegu, jak dachy i drzewa.

**Muzyka (update156)**

- **Jeden temat gry** (`Music.THEME`, osiem taktów): tytuł, mapa i każda pora roku grają go własnym głosem i w swojej tonacji, rogi wojny i frazy zwycięstwa oraz straty wioski biorą z niego początek.
- **Dwa nowe utwory**: NIGHT (noc: sama harfa, potem temat na niskim flecie) i TENSION (niepokój: puls niskich smyczków i bęben jak serce), gdy widoczny wróg podchodzi do drużyny gracza albo wioska bije na alarm. Przyczajeni nie są zdradzani, rozejm wyłącza niepokój.
- **Miks regionu** liczy `audio/Score.java`, bez karty dźwiękowej: walka narasta szybko i opada wolno, bębny wchodzą na początku taktu, zmiana pory roku i nocy to przejście o równej mocy (5 s).
- **Pauzy**: po ok. 2,5 minuty spokoju muzyka milknie na końcu pętli na 35-60 s i wraca z tym samym tematem w nowym opracowaniu.
- **Pętle** składają wybrzmienie końca na początek, więc nic nie jest ucinane na styku.

**Szturm na palisadę (update155)**

- `render/Walls.java`: pierścień palisady z bramą i przerwami tam, gdzie ludzie wydeptali ścieżkę. Pale są wyższe i układają się wzdłuż muru (4 kierunki), brama zamyka się na alarm.
- Szturm: w miejscu przejścia staje drabina (do 9), ludzie kierują się do najbliższej i wspinają (`Figure.Anim.CLIMB`). Gdy drabiny nie ma, przeskakują sami.
- Taran na kołach pod dachem ze skór towarzyszy lordowi z co najmniej 6 ludźmi, jeśli palisada jest gotowa w 60%. Dojeżdża przed nim i po trzech uderzeniach zostaje wyłom. Lord nie wspina się: gdy taranu nie było, pale padają tam, gdzie wjeżdża.
- Połamane pale stoją z powrotem po minucie spokoju (czas gry 1x).
- To tylko obraz: palisada nadal działa jako pancerz obrońców i nikogo nie zatrzymuje, a położenie ludzi w świecie się nie zmienia.
- Dźwięk `Sfx.Cue.RAM`, przy wyłomie trzask, drzazgi i kurz.

**Obóz (update154)**

- `render/Camps.java`: wokół ogniska stają namioty żołnierskie (ok. jednego na czterech ludzi), okrągły pawilon lorda z proporcem, stos włóczni z tarczami, a przy ośmiu i więcej ludziach wóz z zapasami. Porucznicy nie mają pawilonu, banici mają szałasy ze skór. Nad ogniem wisi kocioł.
- Namioty stają po kolei (5 etapów), a po wymarszu są zwijane i zostaje dymiące palenisko na 45 s. Omijają wodę, domy, strome zbocza i gęsty las. To tylko obraz: niczego nie blokują i nie trafiają do zapisu.
- Nowe pozy `Figure.Anim`: WARM, EAT, LOUNGE, HONE, SLEEP. Kto co robi, zależy od miejsca w szeregu, a nocą trzech na czterech śpi pod płaszczem. RISE to siadanie i wstawanie, dotąd bez animacji.
- Dźwięk `Sfx.Cue.CANVAS`: płótno i wbijanie kołka.

**Dźwięk regionu (update153)**

- Nowe tła w `audio/Ambience.java`: PINES (wiatr w iglakach), HEIGHTS (gwizd wiatru na szczytach), BREAKERS (morze bijące o skały zamiast plaży), MEADOW (pszczoły i koniki polne wiosną i latem, za dnia).
- `audio/Wildlife.java`: głosy zależne od krainy, pory roku, dnia i pogody: kukułka, dzięcioł, skowronek, kruk, osypujące się kamienie, bąk, skrzypiący konar (mewy, orzeł, kaczki i jeleń od update158 mają własne zwierzęta). Dochodzą z tej strony ekranu, po której leży dana kraina, i milkną w pobliżu bitwy. To tylko dźwięk: ptaków tych nie widać, a ryk jelenia nie pochodzi od konkretnego jelenia na mapie.
- `BattleState.surveyPlace` rozpoznaje w widoku iglaki (`Vegetation.coniferShare`), wysokości, otwarte pola i skalisty brzeg.
- Echo: zgiełk bitwy wraca od zboczy (tło BATTLE_ROLL). Odbijają się też dźwięki ze środka ekranu, które dotąd echa nie miały, oraz kowadło, rżenie, kogut, kołatka, grzmot i większość nowych głosów. Echo nadal słychać tylko tam, gdzie w pobliżu są strome ściany.

**Wozy, ruch na targu, pomocnicy przy pracy (update152)**

- `world/Carts.java`: handlarz z wioski prowadzi muła z dwukołowym wozem. Na wozie widać ładunek: worki zboża, kłody, rudę albo runo, a w drodze powrotnej zapłatę. Koła obracają się zgodnie z przebytą drogą, wóz skręca za mułem. Tylko obraz: handel, tempo i rabunek liczą się jak dotąd, nic nie trafia do zapisu.
- `Structures.cart` (5 ładunków, 4 położenia koła, 8 kierunków), `Animals.mule(…, harness)`: muł w chomącie.
- `render/Bazaar.java`: sprzedawcy za straganami i kupujący, którzy podchodzą, oglądają, targują się i odchodzą z koszem. Działa na targach przy drogach (tłum rośnie z ruchem) i na straganach w zamożnych wioskach. W nocy i w ulewie jest pusto.
- Pomocnicy przy domu rzemiosła (`WorldSprites.helper`), gdy ktoś w nim pracuje: tracz przy koźle, chłopak przy miechu w rytm ognia kuźni, stary rybak naprawiający sieć, kobieta zbierająca słomę za cepem. W domu myśliwych nikogo nie ma.
- Nowe animacje `Figure.Anim`: OFFER, SAW, PUMP, MEND. Dźwięki: CART (skrzypienie osi), SAW (piłowanie).
- Atlas ma 8 stron zamiast 7 (ósma ma 604 z 4096 wierszy).

**Wsiadanie na konia, koń na łodzi (update151)**

- `Animals.Ride.MOUNT` i `Figure.mount`: 16 klatek wsiadania (stopa w strzemię, wybicie, noga nad zadem, siad). Odtworzone wstecz są zsiadaniem.
- `world/Mounts.java`: wezwany koń podbiega galopem i staje po prawej stronie lorda, a lord wsiada w 0,85 s (szybciej, gdy gra biegnie szybciej). Gdy oddział zdążył ruszyć, dogania go. Po zejściu podchodzi pieszo na swoje miejsce. W walce siada od razu, bez animacji.
- To nadal tylko obraz: położenie lorda w świecie się nie zmienia. `Captain.seenX/seenZ/raised` mówią, gdzie i jak wysoko go widać (figura, chorągiew, pasek zdrowia).
- `Structures.barge`: szeroka łódź. Lord wiosłuje na rufie, koń stoi przed nim i rozgląda się (`WorldSprites.inBarge`).
- Żołnierze i porucznicy przeprawiający się przez wodę wiosłują, zamiast siedzieć nieruchomo z bronią.
- Dźwięk `Sfx.Cue.SADDLE`: skrzypnięcie siodła, strzemię, przestąpienie konia.

**Pierwsze uruchomienie (update150)**

- Rysowanie i pakowanie atlasu trwa na 2 rdzeniach 78 s zamiast 279 s. Atlas jest identyczny ze starym co do bajtu.
- `render/bake/Raster.java`: płótna są trzymane między klatkami (jedno na wątek), a wszystkie fazy przeglądają tylko narysowaną część. Kule kończyny są najpierw rozstrzygane głębią, potem kolorowane. Cienie kul, elipsoid i trójkątów są liczone wierszami, z zapasem jednej próbki i dokładnym testem na końcu.
- `BlockCodec`: podziały bloku, które na pewno nie wygrają, odpadają na tanim oszacowaniu; druga linia pary nie jest liczona, gdy pierwsza sama jest za słaba.
- `Sprites`: wszystkie rdzenie z najniższym priorytetem (dotąd o jeden mniej), zapis `sprites.cache` w tle po wejściu do gry, postęp w `drawing()`, `progress()` i `percent()`.
- `ui/BakeBar.java`: pasek z procentami na ekranie tytułowym, tylko podczas rysowania. Menu działa cały czas.
- Wejście do regionu przed końcem rysowania nie zatrzymuje już obrazu: ekran ładowania pokazuje ten sam postęp i zmienia porady.

**Mgła nad wodą, tęcza, kałuże (update149)**

- `render/Haze.java`: o świcie nad rzekami, jeziorami i mokradłami leżą pasma mgły. Płyną z wiatrem, rzedną nad suchym lądem i znikają w pierwszej godzinie dnia. Pora pochodzi z `Daylight.haze`, a siła zależy od pory roku, wiatru i deszczu.
- `render/Rainbow.java`: po ustaniu deszczu, tylko w dzień i nie zawsze, na 48 s pojawia się tęcza. Stoi w jednym miejscu mapy.
- `Terrain.frag` (`m_Puddle`): kałuże w zagłębieniach płaskiego terenu, z odbiciem nieba i kręgami od deszczu. Wysychają wolniej niż błoto, w ok. minutę czasu rzeczywistego.
- Dźwięk: po deszczu kapie z drzew i okapów.

**Ślady bitwy (update148)**

- `render/Battlefield.java`: stratowana darń i krew jako tekstura 1024x1024 (`ScarMap` w `Terrain.frag`) oraz połamany sprzęt: tarcze, hełmy, drzewca, miecze. Ślady goją się z czasem: trawa wraca przez kilka tygodni gry, krew blednie, deszcz ją zmywa, a śnieg przykrywa wszystko.
- To tylko rysunek, bez zapisu. Broń do podniesienia to nadal `Remnants.Loot` i jest rysowana cała.
- Spod nóg walczących leci kurz z suchej ziemi, błoto z mokrej, a śnieg ze śniegu. Kurz niesie wiatr.
- `Conflict.Event`: zgon w walce ma teraz `armed`, wyposażenie i kierunek ciosu. Zmarli z głodu nie zostawiają krwi ani sprzętu.
- Ziemia wokół obozu też się wydeptuje.

**Noc w obozie i wiosce (update147)**

- `render/NightWatch.java`: w wioskach od 5 mieszkańców wieczorem płonie ognisko, przy którym siadają starsi, a nocą stróż z pochodnią obchodzi domy i stuka kołatką. To dekoracja, jak kramarze na targu: nie liczą się do ludności.
- `WorldSprites.torches`: nocą co czwarty żołnierz niesie pochodnię (bez łuczników i ukrytych), a wokół obozu stoją trzy wbite pochodnie. Najwyżej 44 pochodnie naraz.
- `render/Fireflies.java`: świetliki nad łąkami w suche letnie noce, najgęściej na mokradłach, nieliczne wiosną. Ich położenie wynika z czasu, nic nie jest przechowywane.

**Wierzchowce dowódców (update146)**

- `Animals.rider` i `Animals.horse`: koń na szkielecie zwierząt, jeździec wypalony razem z nim w jednej klatce (`Animals.Ride`: postój, kłus, galop, cięcie, trafienie). Górę ciała daje `Figure.ride`, z tymi samymi momentami ciosu co pieszo.
- `world/Mounts.java`: konno jeżdżą dowódcy band, poza porucznikami i bandytami. Koń gracza jest siwy, pozostałe gniade; czaprak ma barwy rodu. W obozie dowódca zsiada, a koń pasie się obok. Po śmierci dowódcy koń ucieka.
- Galop oznacza marsz forsowny albo ucieczkę rannego (`Warband.spurred`). To tylko rysunek: prędkość, zasięg i obrażenia są jak dawniej, nic nie trafia do zapisu.
- Dźwięki: kłus z brzękiem uzdy, galop, rżenie.

**Pory dnia: światło, cienie, okna (update145)**

- `render/Daylight.java`: światło ma własny rytm w czasie rzeczywistym (dzień 8 min, wieczór 100 s, noc 110 s, świt 80 s), bo doba gry trwa 8 sekund. Świat gry od niego nie zależy; pauza zatrzymuje je razem z grą.
- Obraz przyciemnia i barwi na końcu `DioramaFilter`. Wszystko, co świeci samo, jest rysowane jaśniej o `Daylight.blaze()`. Wyłączenie efektów obrazu przywraca stałe południe.
- `Sprite.vert` wydłuża i obraca wypalone cienie. `Frame.foot` mówi, jak szeroko rzecz stoi, żeby cień domu rósł od ściany, a nie od środka.
- `Sprites.panes` wylicza widoczne okna z modeli domów; `Glow.window` rysuje szybę, światło na ziemi (szersze na śniegu) i odbicie na mokrym gruncie.
- Dźwięki: świerszcze i puszczyk nocą, kogut i więcej ptaków o świcie, cykady tylko w dzień.

**Skompresowany atlas, ostrzejsze budynki (update144)**

- `render/bake/BlockCodec.java`: atlas jest zapisywany w formatach, które karta czyta wprost: BC7 (kolor) i RGTC2 (maski), razem z mipmapami. Zajmuje 2 bajty na piksel zamiast 6.
- `Sprites.fit` sprawdza możliwości karty. Gdy brakuje BC7 (OpenGL 4.2 lub `ARB_texture_compression_bptc`), atlas jest rozpakowywany i działa jak dawniej. To samo wymusza `-Dsprites.plain=true`, przydatne do porównań.
- Skompresowany atlas trafia też do `sprites.cache`, więc wczytuje się szybciej.
- `Sprites.SCALE` wzrosło z 22 do 40 pikseli na jednostkę: budynki, drzewa i przedmioty są ostre także przy największym zbliżeniu. Ludzie i zwierzęta zostają przy 32.

**Zwierzęta: chód, odpoczynek, psy (update143)**

- `render/bake/Animals.java`: owca, jeleń, wilk, muł i pies stoją na wspólnym szkielecie (`Build` + `Pose`). Chód na cztery takty, kłus wilka i psa, galop oraz skok jelenia. `Animals.ticks` wiąże tempo nóg z przebytą drogą, więc stopa na ziemi się nie ślizga; po zmianie długości kroku nie trzeba nic poprawiać gdzie indziej.
- `world/Posture.java`: płynne przejścia między staniem, skubaniem, rozglądaniem się, kładzeniem i snem. Tylko do rysowania, niezapisywane.
- `Fauna.settleDown`: najedzone zwierzę po dojściu na miejsce może się położyć na 1-3 dni. Podczas odpoczynku nie zjada trawy i wolniej głodnieje, inaczej stada wymierały.
- `world/Dogs.java`: pies w każdej wiosce od 4 mieszkańców. Chodzi z owczarzem, obiega stado, szczeka na wilka. Nie wpływa na świat i nie jest zapisywany.
- `audio/BeastSounds.java`: dzwonek muła zgrany z krokiem, tętent uciekających jeleni i owiec, beczenie jagniąt i odpowiedź owcy, szczekanie z miejsca, w którym stoi pies.

**Jeden wiatr, mokre brzegi, dym w deszczu (update142)**

- `render/Wind.java`: wspólny wiatr z kierunkiem (powoli się odchyla), siłą zależną od pogody i podmuchami wędrującymi po mapie. Korzystają z niego cienie chmur, mgła, trawa, drzewa, dym, płomienie, sztandary, liście, deszcz i śnieg. `gustAt` w Javie i w `Shaders/Clouds.glsllib` to ten sam wzór; zmiana jednego wymaga zmiany drugiego.
- Drogi chmur, podmuchów i opadu są sumowane w czasie, więc zmiana wiatru nie przerzuca ich skokiem.
- Podmuch marszczy i przyciemnia wodę, przechyla korony drzew i kolumny dymu; szum wiatru i liści narasta, gdy przechodzi przez środek widoku.
- Brzegi: wilgotny pas przy każdej wodzie; na plaży fala wbiega na piasek, zostawia pianę i mokry połysk. Rzeki nie mają fal (kanał alfa `FlowTexture`), lód zatrzymuje falę.
- Deszcz przybija dym do ziemi i rozrzedza dym z kominów; dym z pożaru jaśnieje od pary.

**Żniwa, cep i kowadło (update141)**
- **Żniwa widać na polu.** Wcześniej pole było zerowane w chwili, gdy rolnik wyruszał z domu, więc łan znikał, zanim ktoś do niego doszedł, i rzadko dojrzewał. Teraz plon rośnie do końca, a potem jest zbierany pokos po pokosie przez kilka dni (`Settlement.Field.cut`, `Settlements.tend`).
- Kosiarz idzie wzdłuż krawędzi stojącego łanu, tam i z powrotem. Kto dzieli z nim pole, zbiera za nim. Pszenicę się kosi, korzenie wykopuje, len zbiera ręcznie.
- Po żniwach zostaje ściernisko i mendle snopów, a zimą ściernisko pod śniegiem (`Crops.stubble`, `Crops.stook`).
- Wzrost i zbiór pól służą tylko do rysowania. Ilość jedzenia, którą rolnik przynosi, od nich nie zależy.
- **Nowe ruchy i narzędzia:** koszenie (`SCYTHE`), młócenie cepem z luźnym bijakiem (`FLAIL`) na klepisku przed spichlerzem, kucie młotem z rozżarzonym żelazem w kleszczach (`HAMMER`). Wcześniej młocarz machał motyką, a kowal siekierą. Zimą rolnik bez pola rąbie drewno pod domem.
- **Efekty zgrane z narzędziem:** iskry z kowadła, wióry spod siekiery, plewy spod cepa i kosy, grudki spod motyki (`WorkSounds.Ear.struck`). Stary, niezależny od ruchu dźwięk i iskry kowala usunięto.
- Nowy dźwięk kosy (`Sfx.Cue.MOW`).

**Światło ognia, narastający śnieg, odgłosy pracy (update140)**
- **Światło ognia na postaciach i budynkach:** ogniska, pożary domów i drzew, wici i kuźnia oświetlają ludzi, ściany i drzewa wokół, a nie tylko ziemię. Postać przodem do ognia nabiera jego barwy, stojąca tyłem ma świecącą krawędź od strony ognia. Światło migocze razem z płomieniem. `Glow` wybiera 8 najważniejszych ogni w kadrze, resztę liczy `Sprite.vert` i `Sprite.frag`.
- **Śnieg narasta i topnieje stopniowo** na dachach, drzewach, głazach, kamieniach, palisadach, pniakach i studniach: najpierw kalenice i półki, potem stoki, nie wszędzie o tej samej godzinie. Wcześniej dach stawał się biały w jednej chwili, a drzewa pierwszego dnia zimy.
- Śnieg nakłada shader. Wypiek zapisuje tylko, jak chętnie piksel zbiera śnieg (`Raster.weathered`, w kanale maski barw rodu). Takie obiekty trzeba rysować z kolorem `Sprites.SCENERY` albo jako rośliny, inaczej maska zostanie wzięta za barwę rodu.
- Osobne zimowe obrazki domów są zbędne, więc ostatnia strona atlasu zmalała o ok. 1/5 (ok. 25 MB pamięci karty mniej).
- **Odgłosy pracy (`audio/WorkSounds`):** motyka na polu, siekiera, kowadło, cep w stodole i nóż przy skórach i rybach. Każdy dźwięk pada w chwili, gdy narzędzie trafia w animacji, z miejsca, w którym stoi ten człowiek. Z wysoka słychać tylko najgłośniejsze.

**Walka, którą widać: ciosy, zasłony, upadki (update139)**
- **Cios trafia, gdy go słychać.** Wcześniej obrażenia i dźwięk przypadały na początek zamachu, a widoczne uderzenie ok. pół sekundy później. Teraz zamach biegnie w tempie wyliczonym z czasu do następnego ciosu (`Unit.strike`, `Unit.poise`), a strzała wylatuje w chwili zwolnienia cięciwy. Pomiar: 101 ciosów na 101 przypada w klatce uderzenia, przedtem żaden. Częstość i siła ciosów są bez zmian.
- **Drugi cios** (`Figure.Anim.ATTACK2`), ok. 2 na 5: cięcie na odlew mieczem, pchnięcie włócznią znad głowy, lewa pięść.
- **Zasłona** (`PARRY`), gdy cios chybia: tarczą, klingą, drzewcem albo przedramionami. **Zachwianie** (`HIT`) po trafieniu. Oba ruchy ustępują własnemu ciosowi postaci, żeby zawsze było go widać (`Unit.showsReaction`).
- **Upadek w kierunku ciosu:** trafiony od przodu pada na plecy (`DEATH_BACK`), od tyłu na twarz. Odrzut liczy się od napastnika, a nie od tego, z kim postać walczyła.
- **Poprawka tułowia:** przy cięciu, pchnięciu, rąbaniu, strzale i w marszu barki skręcały się w złą stronę. Teraz bark idzie za ręką z bronią, a łucznik stoi bokiem do celu.
- **Dźwięk zgodny z obrazem:** odbity cios dzwoni o stal lub stuka o tarczę, celny brzmi głucho z brzękiem kolczugi (`Sfx.Cue.WOUND`). Iskry i drzazgi lecą głównie z odbitych ciosów.
- Atlas ma 5 stron zamiast 4 (ok. 130 MB więcej pamięci karty graficznej), a pierwsze wypiekanie trwa o ok. 15% dłużej.

**Drzewa padają, woda żyje, strzały zostają (update138)**
- Kierunek od update138: mechanik jest dość, kolejne aktualizacje skupiają się na grafice, animacji i dźwięku.
- **Padające drzewa:** ścięte i spróchniałe drzewo drży, przechyla się coraz szybciej, uderza o ziemię, odbija się i po chwili znika (`render/TreeFall.java`, zdarzenia z `Vegetation.drainToppled`). Pada w dół stoku. Wzdłuż pnia unosi się kurz i lecą drzazgi, a dźwięk trafia w uderzenie (1,5 s).
- **Woda:** `render/Ripples.java` z shaderem `Ripple` rysuje kręgi od wyskakujących ryb, spławików, wioseł, brodzących ludzi i strzał oraz pianę za płynącą łodzią. Łodzie kołyszą się na fali, mocniej na wietrze. Stoją na poziomie wody rzeki lub jeziora, a nie zawsze na poziomie morza (`SettlementMesh.surface`).
- **Strzały:** są modelem 3D obróconym dokładnie wzdłuż lotu (wcześniej 32 kierunki). Chybione zostają wbite w ziemię na 45 s, najwyżej 260 naraz (`ProjectileMesh`).
- **Koniec płaskich obrazków:** ryby, gołąb pocztowy, dalekie stada ptaków, pniaki i kości są wypiekane z modeli 3D jak reszta świata. W `SpriteFactory` został tylko pierścień zaznaczenia.
- **Poprawka cieniowania lasu:** gra liczyła odcień każdego drzewa (żywotność, cień zbocza), ale shader go pomijał. Teraz drzewa w cieniu góry są ciemniejsze, a sąsiednie różnią się lekko jasnością i barwą (`VegetationMesh.shade`, `SWAY` w `Sprite.frag`).
- **Burza:** w ulewie co kilkanaście-kilkadziesiąt sekund błyska i grzmi (`render/Storm.java`). Grzmot przychodzi po 0,25-3,85 s, z trzaskiem z bliska lub samym pomrukiem z daleka. Błysk rozjaśnia obraz najwyżej o ok. 1/3 i nie częściej niż co 9 s, żeby nie migotał. Wyłącza go F7.
- **Nowe dźwięki (`Sfx`):** cios w tarczę (`SHIELD`, częsty przy włóczniach), wbicie strzały (`ARROW_HIT`), padające drzewo (`TREE_FALL`), woda na ogniu (`HISS`), grzmoty (`THUNDER`, `THUNDER_FAR`) i wiosło (`OAR`).
- `FrameBatch.add` ma parametr `roll` (obrót obrazka wokół stopy). Atlas ma nadal 4 strony; sprite'y wypiekają się od nowa przy pierwszym uruchomieniu.

**Oblężenia, które się kończą: błąd P1 (update137)**
- Przyczyna główna: handlarz (`Villager.tradeTo`) był liczony w `Settlement.defenders()`, ale `Conflict.mobilise` go pomijał. Na alarm chował się z kobietami i nie mógł dokończyć podróży, więc wioska miała na zawsze „jednego obrońcę”, którego nikt nie mógł pokonać.
- Teraz powoływanie i liczenie obrońców używa jednej reguły, `Settlement.callable`. Handlarz w zasięgu wioski (promień + `MUSTER_REACH` 20) oddaje ładunek do magazynu (`Settlements.callOff`) i staje do walki. Handlarz w drodze nie liczy się jako obrońca.
- Pospolite ruszenie wraca do wioski trasą (`walkRouted`), a nie po linii prostej. Wcześniej ludzie po drugiej stronie zatoki chodzili po brzegu do końca oblężenia.
- Pościg przez wodę: po `CHASE_DAYS` (1,2 dnia) bez ciosu, gdy między walczącymi nie ma suchej drogi, obie strony odpuszczają na `CHASE_OFF_DAYS` (0,8 dnia).
- Kapitan, który stoi we wsi `STANDOFF_DAYS` (2,5 dnia) bez zadanego i otrzymanego ciosu, zajmuje ją (`Settlement.standoff`). Reguły dotyczą tak samo gracza, rywali i band.
- Pomiar (8 regionów na kampanię × 12 kampanii × 320 dni, 1497 oblężeń): najdłuższe trwa 9,5 dnia, 99% kończy się w ok. 6 dni. Przed poprawką zdarzały się oblężenia po 20–45 dni.
- Skutek uboczny: przy biernym graczu rywale trzymają w 60. dniu ok. 90–93% wiosek zamiast ok. 82–84%, bo ich wyprawy nie utykają.

**Rywale: ocena obrony wioski (update125)**
- `Rival.defence(s)` liczy obronę wioski w ludziach: mężczyźni zdolni do walki, plus połowa za każdego, dla którego jest broń w magazynie wioski, a całość razy do 1,8 za ukończoną palisadę.
- Wartość ta decyduje, czy rywal w ogóle spróbuje ataku (próg: 1,6 × siła oddziału + 2) i jak bardzo wioska jest dla niego ryzykowna.
- Wcześniej palisada tylko zniechęcała, a nie odstraszała: 6 obrońców za palisadą z magazynem włóczni wyglądało dla 5-osobowego oddziału jak 6 ludzi w otwartej wsi. Teraz wychodzi 16,2 i taki oddział odpuszcza.

**UI**
- Lista klawiszy (F2), update121: stopka „F2, ? lub Esc zamyka” trafia zawsze pod dłuższą kolumnę. W update120 nachodziła na ostatni wiersz po dodaniu klawisza V. Pod listą jest teraz ciemna plansza, więc kronika i pole nie prześwitują przez tekst.
- Pasek sił (update100, `ForceBar`). Gdy drużyna gracza walczy, u góry ekranu pojawia się pasek podzielony w barwach obu stron według liczby ludzi, którzy jeszcze stoją. Po lewej jest „Ty” i liczba twoich ludzi, po prawej liczba i nazwa wroga: imię wodza albo nazwa wioski, której milicja się broni.
  - Przeciwnikiem jest ta strona, z którą walczy większość twoich ludzi.
  - Pasek przesuwa się płynnie i zostaje jeszcze ok. 3,5 s po ostatnim ciosie, więc widać też, jak walka się skończyła.
- Karta zaznaczenia ze wskaźnikami (update83). Pod nagłówkiem w kolorze frakcji są paski z ikoną i opisem. Kolor paska przechodzi od czerwieni przez bursztyn do zieleni (`Picker.Gauge`, `StatsPanel.GaugeRow`, ikony `StatIcons`).
  - wioska: lojalność, mieszkańcy (pasek niebieski, względem miejsc), żywność (pełny przy zapasie na ucztę), palisada;
  - wódz: zdrowie, morale drużyny, żywność (pełny przy 20 dniach racji);
  - żołnierz: zdrowie, morale, lojalność;
  - wieśniak: zdrowie;
  - owca, wilk i jeleń: głód i trawa.
  Te liczby nie powtarzają się już w tekście pod paskami. Nagłówek karty wioski pokazuje jej nazwę, a karty wodza jego imię, jeśli je ma.
- Ikony przy wszystkich wierszach karty (update84). Każdy wiersz ma własny piktogram: tarcza przy władzy, młot przy specjalności i budowach, kłody przy drewnie, łódź, kowadło przy żelazie i warsztacie, miecz przy broni i wyposażeniu, ludzie przy zajęciach, klepsydra przy wieku, gwiazda przy weteranach, worek przy ładunku, drzewo, góra i trawa przy terenie, moneta i ślady przy kupcu. Wiersze bez ikony są wyrównane z resztą. Wiersz oznacza ikonę znacznikiem `Picker.ICON_MARK`, a `StatsPanel` rysuje każdy wiersz jako osobną etykietę.
- Dymki przy paskach: po najechaniu kursorem na pasek obok karty pojawia się opis, co pasek mierzy i kiedy jest pełny, np. że przy morale poniżej jednej piątej żołnierz ucieka z walki, a przy lojalności wsi równej zeru wieś się buntuje (klucze `hint.*`, 10 języków).
- Ikony rozkazów (update80): każdy przycisk panelu rozkazów ma piktogram z lewej strony, a jego nazwa stoi tuż za nim (`CommandIcons`, Java2D, jasny tusz z ciemną obwódką czytelny w każdym motywie). Przykłady: namiot przy obozie, snop przy żywności, waga przy handlu, gołąb przy gołębiu pocztowym, chorągiew przy „Trzymaj”, skrzyżowane miecze przy postawie agresywnej, korona przy awansie, zwój przy wiadomościach, zawracająca strzałka przy odwrocie.
- Panel rozkazów, karta armii z uzbrojeniem i minimapa z ikonami wodzów.
- Pomoc klawiszy (F2) i ekran podsumowania zwycięstwa.
- Tłumaczenia w 10 językach: en, pl, de, fr, es, cs, sv, it, hu, pt. Pliki są w ASCII.

---

## 2. Zidentyfikowane problemy

| # | Problem | Waga | Status |
|---|---------|------|--------|
| P1 | Zawieszone oblężenie: rywal przez 20+ dni oblegał tę samą wioskę. Przyczyna: handlarz liczony jako obrońca, choć nigdy niepowoływany, oraz ludzie odcięci wodą. Pilnuje tego `gradlew siegeEndTest`. | średnia | naprawione (update137) |
| P2 | Mosty: tylko 11 osad na 25 regionów ma dogodne miejsce (rzeka w zasięgu promień+55, z dala od brodów). `BalanceTest` za 200 dni: C1 1 most, G1 3, E1 2, B2 0. | niska | ok, obserwować |
| P3 | Most nie był rysowany na minimapie. Od update65 jest rysowany jako ciemne deski wzdłuż przęsła. | niska | naprawione |
| P7 | Drzewa stojące na trasie drogi poprowadzonej później (po moście) nie znikają. Roślinność omija drogi tylko przy sadzeniu. | niska | otwarty |
| P9 | Regiony z dużą ilością mokradeł (np. G1, ok. 16%) mają mniej wiosek (7 zamiast 9), bo osady nie powstają na bagnie. | niska | do obserwacji |
| P8 | Długie trasy (>60 jednostek) zawsze liczą A*, nawet gdy prosta jest wolna, żeby móc wybrać drogę. Koszt ok. 0.1–14 ms na trasę, w testach bez odczuwalnego spowolnienia. | niska | do obserwacji |
| P4 | `BalanceTest`: w regionach OUTLAWS (G1, E1) minimalna lojalność spada do 0.00–0.18. Bandy mogą być za silne. | średnia | do obserwacji |
| P5 | Zapasy żywności w dużych regionach (G1) przekraczają 2000, mimo limitu spichlerza dla osady (sumarycznie). | niska | do obserwacji |
| P6 | Ostrzeżenie `inStream parameter is null` w testach bez dźwięku jest nieszkodliwe. | – | znane |
| P12 | Region mógł powstać bez wiosek albo z jedną, przez co 75% do zwycięstwa było nieosiągalne. W skanie 24 kampanii × 100 regionów 212 regionów miało mniej niż połowę zaplanowanych wiosek, a jeden (kampania 21, region 79) nie miał żadnej. Od update95 rozmieszczanie ma dwa dodatkowe, łagodniejsze przejścia: wyższe i bardziej strome miejsca, mniejsze odstępy, mniejsze wioski. Po poprawce żaden region w tym samym skanie nie ma mniej niż połowy, a każdy ma co najmniej 3 wioski. `Region.conquest` przy braku osad zwraca 100%. | wysoka | naprawione |
| P10 | Muł kupca w marszu nie ruszał nogami i co chwilę opuszczał łeb (zgłoszenie gracza). Przyczyna: zbyt duży próg ruchu, przez który klatki marszu przeplatały się z pasieniem. | niska | naprawione (update74) |
| P11 | Żołnierze z płaszczem wyglądali tak samo jak ci bez niego (zgłoszenie gracza). | niska | naprawione (update74) |

---

## 3. Planowane funkcjonalności (backlog)

Priorytety według briefu: 1 świat, 2 osady/ekonomia, 3 NPC, 4 frakcje/AI, 5 opcje gracza, 6 grafika, 7 optymalizacja. Od update130 wszystkie obszary są traktowane na równi.

**Świat**
- [x] Mokradła i bagna: spowalniają marsz, dają trzcinę i choroby (update52).
- [x] Zasadzki w trzcinie: rywal i bandy chowają się w szuwarach (update65).
- [x] Grobla: wieś kładzie groblę z bali tam, gdzie droga prowadzi przez bagno (update66).
- [x] Drogi między wioskami omijające rzeki i prowadzące przez brody i mosty (update49).
- [ ] Wyspy na rzekach i rozlewiska.
- [x] Jeziora śródlądowe (update63).
- [x] Ryby i łodzie na jeziorach (update64).
- [x] Pasterze i wełna (update55).
- [x] Wełna w handlu karawan (update60).

**Osady i ekonomia**
- [x] Specjalizacja wiosek: rybacka, górnicza, rolnicza, myśliwska, drwali, z wpływem na handel (update50).
- [x] Specjalizacja wpływa na rekrutację: górnicy z mieczami, myśliwi z łukami (update51).
- [x] Ikona specjalizacji przy wiosce na mapie (update51).
- [ ] Ikona specjalizacji na minimapie.
- [ ] Ryby w rzekach, nie tylko w morzu, i łodzie rzeczne.
- [x] Młyn wodny przy rzece jako bonus do żywności (update65).

**NPC**
- [x] Wędrowni kupcy na drogach: handel, napady band i rywali, eskorta gracza (update67).
- [ ] Wieśniacy przechodzą mostem na pola i do lasów po drugiej stronie rzeki (widoczne codzienne przeprawy).
- [x] Rybacy na brzegu rzeki. Brzegi rzek od dawna są łowiskami: w 17 wioskach rybacy łowią wyłącznie z brzegu rzeki (sprawdzone w update66).
- [x] Mieszkańcy uciekają do gródka lub lasu przy napadzie (update62).
- [x] Dożynki we wsi jesienią (update62).

**Frakcje i AI**
- [x] Palenie mostów przez wycofującą się armię i odbudowa przez wieś (update60).
- [ ] Rywal wybiera bród do natarcia, unika ataku przez bród na broniony brzeg i szuka innej przeprawy.
- [x] Naprawić P1 (zawieszone oblężenie) (update137).

**Opcje gracza**
- [x] Odbudowa ruin przez gracza na własny gródek (update58).
- [x] Rozkaz „Spal most” dla gracza (klawisz X, update60).
- [ ] Rozkaz „Broń przeprawy” dla gracza.
- [x] Zlecenie wiosce budowy mostu, grobli lub młyna w zamian za żywność (update66).

**Grafika i dźwięk**
- [x] Końcowy przebieg obrazu: tilt-shift, korekcja barw, FXAA, F7 (update68).
- [x] Szczegóły gruntu z bliska, wrzos bez schodków (update68).
- [x] Deszcz i śnieg liczone na karcie graficznej (update90). `Precipitation` buduje siatkę raz: 9000 kropli i 7000 płatków, każdy to kilka liczb losowych. Położenie z czasu, opadanie, wiatr i zawijanie w pudle wokół kamery liczy `Shaders/Precip.vert`.
  - Pudło stoi w świecie, nie na ekranie, więc krople nie przesuwają się z kamerą. Jego rozmiar i grubość kropli rosną z oddaleniem.
  - O ulewie decyduje to, ile cząstek jest rysowanych. Przy mżawce kilka na dziesięć, przy ulewie wszystkie, a siatki nigdy nie trzeba przebudowywać.
  - Krople to smugi wzdłuż kierunku lotu. Płatki są okrągłe, różnej wielkości i każdy waha się po swojemu. Wiatr znosi je mocniej w czasie zawiei.
  - Zastępuje to ok. 520 cząstek, z których co klatkę na nowo budowano siatkę na procesorze (`WeatherMesh` usunięty, `Weather` nie trzyma już cząstek).
  - Kałuże na wydeptanych drogach po deszczu mają kręgi od spadających kropli, dopóki pada.
- [x] Szron i zaspy (update92).
  - Szron: pod koniec jesieni i zimą tam, gdzie śnieg leży cienko, trawa bieleje w łatach. Drobne, ziarniste kryształki odróżniają szron od mgły (`Frost` w `Terrain.frag`, siła z pory roku w `BattleState.frost`).
  - Zaspy: kanał B `TrackTexture` niesie osłonę od wiatru, odświeżaną co 6 s. Za każdą chatą ciągnie się język zaspy z wiatrem, wokół ścian leży niższy wał, a wzdłuż palisady grzbiet po obu stronach pali.
  - Śnieg leży tam najpierw i najdłużej. Przy pierwszym śniegu i w odwilży widać białe zaspy pod chatami na tle oszronionej trawy, a pod pełną pokrywą stok zaspy ma lekki niebieski cień.
- [x] Mokre place wiosek (update91). Tekstura śladów (`TrackTexture`) niesie w kanale G bruk placów, odczytywany z `VillageMask.paving` co 6 s. W kanale R jak dotąd jest wydeptanie.
  - Po deszczu kocie łby ciemnieją i lśnią, a między nimi zbierają się kałuże z odbiciem nieba. Gdy pada, w kałużach rozchodzą się kręgi (wspólna funkcja `rainRings`).
  - W ulewie, przy bliskim widoku, krople rozpryskują się na ziemi drobnymi, białymi błyskami, za każdym razem w innym miejscu.
- [x] Miękkie cienie rzucane przez wzgórza i urwiska (update89). `TerrainTexture.Shadows` liczy je raz na mapę: z co drugiego wierzchołka prowadzi promień ku słońcu ponad wysokościami terenu.
  - Krawędź cienia jest ostra u stóp skały i rozmywa się dalej od niej.
  - Kierunek światła jest ten sam, ale słońce dla cieni stoi niżej (ok. 35° zamiast 60°). Przy wysokim słońcu cień rzucałaby tylko pionowa ściana; tak zbocze kładzie cień w dolinę.
  - W cieniu znika tylko słońce, nie światło nieba, więc ziemia ciemnieje i chłodnieje, ale nie czernieje.
  - Drzewa i krzewy w cieniu są przyciemnione tym samym cieniem (`TerrainTexture.sunlight`), żeby nie świeciły na tle zacienionej ziemi.
  - Koszt: ok. 25 ms na mapę przy pierwszym malowaniu terenu.
- [ ] Pora dnia (złote światło rano i wieczorem, mgła poranna). Wstrzymane: doba trwa 8 s przy prędkości ×1, więc światło migałoby co kilka sekund.
- [x] Rzeki: gładkie brzegi, łagodne koryto i brody, nurt w shaderze, rozlewiska jak woda (update69).
- [x] Morze i jeziora: przybój, odbicia chmur (update70).
- [x] Mgła przy ziemi zależna od pory roku i deszczu (update70).
- [x] Wiatr: kołyszące się drzewa, fale na łąkach (update72).
- [ ] Gęstszy deszcz i zamieć, kałuże na placach.
- [x] Błysk przy trafieniu i kurz w miejscu starcia (update73).
- [x] Okruchy walki (update97). `Debris` to drobne, koziołkujące płatki, mieszane z tłem zamiast dodawane jak iskry, więc są widoczne także na jasnym podłożu. Lecą łukiem, odbijają się raz, chwilę leżą i znikają.
  - Cios włócznią: drzazgi drzewca i krawędzi tarczy, czasem iskra.
  - Cios mieczem: iskry jak dotąd, a w co trzecim ciosie także drzazgi z tarczy.
  - Strzała: trafiona łamie się w drzazgi; chybiona wyrzuca ziemię, błoto, śnieg albo bryzgi wody, zależnie od podłoża (nowe zdarzenie `Conflict.EventKind.IMPACT`).
  - Upadek zabitego: grudy ziemi, błoto, śnieg albo plusk, obok dotychczasowego kurzu.
- [x] Odrzut i upadek (update96). Trafiony cofa się o pół kroku od przeciwnika, lekko ugina i w ok. 0,3 s wraca na miejsce. Zabity pada w tył, ok. 0,9 m od miejsca, w którym stał. To wyłącznie rysunek: pozycja w walce się nie zmienia (`Unit.recoilX/Z`, `Unit.recoil`, `WorldSprites.figure`).
- [x] Cykady latem na wzór nagrania (update73).
- [x] Płaszcze widoczne na żołnierzach, smugi strzał (update74).
- [x] Obrys zaznaczonego oddziału gracza (update75).
- [x] Ogień i dym przy pożarach: płomienie, słupy dymu, iskry, łuna, trzask (update76).
- [x] Dźwięk miejsca: przybój, rzeka, las, żaby, wieś według kadru (update71).
- [x] Panorama pętli otoczenia i bitwy (update75).
- [x] Echo w dolinach i przy klifach (update87).
- [x] Muzyka pór roku z warstwą wojenną w tym samym takcie (update78).
- [x] Most na minimapie (update65).

**Optymalizacja**
- [x] Pomiar i optymalizacja pętli gry (update79). Profil JFR w teście `PerfRun` (region G1, szybkość ×40, 2200 klatek): średni czas `update` spadł z 2,84 ms do ok. 2,0 ms, czyli o ok. 28%.
  - Odświeżanie lasu: kilka brudnych kawałków przebudowuje się w jednym przejściu po roślinach zamiast jednego przejścia na kawałek. Kawałki w kadrze mają pierwszeństwo, a niewidoczne czekają po jednym co pół sekundy. Koszt spadł z 80 do 7 próbek.
  - Sprite'y świata są budowane tylko dla tego, co w kadrze z zapasem: wioski, ich mieszkańcy, oddziały, kupcy, polegli, głazy, miejsca. Koszt spadł z 48 do 10 próbek.
  - Szukanie trasy grobli: wieś, która nie znalazła bagna na swoich drogach, szuka ponownie dopiero po 30 dniach. Koszt spadł z 31 do 6 próbek.
  - Udział mokradeł jest liczony raz i zapamiętywany do czasu położenia grobli.
- [x] Szybsze szukanie tras (update88). W teście `RouteBench` (3000 losowych tras, region G1) trasa liczy się średnio w ok. 0,45 ms zamiast ok. 1,0 ms, czyli ponad 2 razy szybciej. W całej grze (`PerfRun`, szybkość ×10) czas `update` spadł o 5–9% (G1: 1,23 → 1,12 ms; C1: 0,86 → 0,81 ms).
  - Cel nieosiągalny (w wodzie albo na innym brzegu) nie zalewa już przeszukiwaniem całego lądu. Najbliższa mu komórka na lądzie wędrowca jest znajdowana z etykiet lądów i to ona staje się celem, z tym samym wynikiem co wcześniej.
  - Kolejka otwartych komórek to prosty kopiec liczb `long` (priorytet i komórka w jednej liczbie), używany ponownie między wyszukiwaniami, zamiast `PriorityQueue` z nową tablicą przy każdym wstawieniu.
  - Pamięć tras dla wieśniaków sprawdziłem i odrzuciłem: nawet bez czyszczenia tylko 15% tras się powtarzało, bo wędrowcy ruszają z różnych komórek, a przy każdej zmianie terenu pamięć i tak trzeba by czyścić (w grze trafień było 2–3%).
- [x] `Pathfinder.refresh(x, z, r)` przelicza tylko okno wokół mostu przy budowie i spaleniu (update65).
- [x] Koszt terenu w `Pathfinder` jest liczony raz dla całej siatki (update61).
- [x] Tekstura terenu: wolne szumy na rzadszej siatce, 1.6 s → 1.3 s na 2 rdzeniach (update64). Dalszy zysk dałoby przeniesienie szumu przesunięcia granic.

---

## 4. Zrealizowane etapy

| Iteracja | Zakres |
|----------|--------|
| update128 | Dym rysowany shaderem: rwące się, obracające się kłęby, podświetlone przez ogień; naprawdę czarny dym nad pożarami; bez szarpnięć przy zmianie wiatru. |
| update129 | Światło i ruch całej sceny: blask ognia i wody (HDR + bloom), cień w zakamarkach, gęstsze animacje ludzi i zwierząt, płynny obrót, kurz z shadera. |
| update130 | Wici: stosy sygnałowe na wzgórzach, które układają wieśniacy, zapala straż, a rozrzucają rywale i gracz; zwoływanie poruczników ogniem; siła obrony na karcie wioski. |
| update131 | Walka o przeprawy: rozkaz obrony brodu i mostu, szereg na brzegu, rywale szukający obejścia, cło od handlarzy, słupki przy brodach, dokończone ruchy postaci. |
| update132 | Żywe szlaki handlowe: handlarze omijający cło, targi przy uczęszczanych drogach, łupienie targów, cło zależne od postawy; dokończone kroki zwierząt i poprawiona poświata ognia. |
| update133 | Patrole po wioskach i targach (U), wypady rywali na niestrzeżone targi, handlarze przystający przy kramach, gwar targu. |
| update134 | Domy rzemiosła: spichlerz, dom rybacki, dom myśliwski, tartak i kuźnia odróżniają osady i dają im korzyści; dobrobyt przy targu, trasa patrolu na minimapie. Paczka zawiera też zmiany z update132. |
| update135 | Domy zależne od okolicy (szachulec, kamień, trzcina, bale), ludzie pracujący przy domach rzemiosła, broń na zamówienie dla gracza i rywali. |
| update136 | Sady przy wioskach, wypady palące domy rzemiosła (gracz i rywale), gaszenie pożarów wiadrami, atlas mniejszy o stronę. |
| update137 | Naprawa P1: oblężenia nie zawieszają się na handlarzu ani na ludziach odciętych wodą, test `siegeEndTest`. |
| update138 | Padające drzewa, kręgi i piana na wodzie, kołyszące się łodzie, wbite strzały, modele 3D ryb, ptaków, pniaków i kości, odcienie drzew, burza z piorunami, 7 nowych dźwięków. |
| update139 | Animacja walki: cios zgrany z dźwiękiem, drugi rodzaj ciosu, zasłony, zachwianie, upadek na plecy lub twarz, poprawiony skręt tułowia, dźwięk trafienia. |
| update140 | Światło ognia na ludziach, ścianach i drzewach, śnieg narastający stopniowo, odgłosy pracy zgrane z animacją, mniejszy atlas. |
| update141 | Prawdziwe żniwa na polach, ściernisko i snopy, animacje kosy, cepa i kowala, iskry, wióry i plewy zgrane z ruchem. |
| update142 | Wspólny wiatr z podmuchami dla chmur, roślin, dymu, opadów i dźwięku, mokre brzegi z falą, dym reagujący na deszcz. |
| update143 | Nowe animacje zwierząt (chód, galop, skubanie, kładzenie się, sen), psy w wioskach i przy owczarzu, dźwięki zwierząt z ich miejsca. |
| update144 | Atlas skompresowany do BC7 i RGTC2, dużo mniejsze zużycie pamięci karty, ostrzejsze budynki i drzewa. |
| update145 | Wieczór, księżycowa noc i świt, długie cienie, światło w oknach, dźwięki nocy i poranka. |
| update146 | Dowódcy jeżdżą konno: kłus, galop, walka z siodła, konie przy obozie i uciekające po śmierci pana. |
| update147 | Noc: ogniska i stróże w wioskach, pochodnie wojska i obozów, świetliki. |
| update148 | Ślady bitwy: stratowana ziemia, krew, połamany sprzęt; kurz, błoto i śnieg zależnie od pogody. |
| update149 | Poranna mgła nad wodą, tęcza po deszczu, kałuże na polach, kapanie z drzew. |
| update150 | Pierwsze uruchomienie ok. 3,5 raza krótsze przy identycznym atlasie, pasek postępu w menu i na ekranie ładowania. |
| update151 | Animacja wsiadania na konia i zsiadania, koń z lordem na łodzi, wiosłujący żołnierze, dźwięk siodła. |
| update152 | Wozy handlarzy z widocznym ładunkiem, kupujący przy straganach, pomocnicy rzemieślników, dźwięki wozu i piły. |
| update153 | Osobne tła iglaków, szczytów, skalistego brzegu i łąk, 11 głosów zależnych od krainy i pory roku, echo bitwy w dolinach. |
| update154 | Namioty, pawilon lorda, stos broni i kocioł w obozie, pięć nowych póz przy ogniu, siadanie i wstawanie, zwijanie obozu. |
| update155 | Taran, drabiny i wspinaczka przy szturmie, wyłomy w palisadzie, brama, wyższe pale ustawione wzdłuż muru. |
| update156 | Wspólny temat muzyczny, muzyka nocy i niepokoju, płynne przejścia między spokojem a bitwą, pauzy, pętle bez ucięć. |
| update157 | Zima: ślady butów, kopyt i kół na śniegu, para z ust, śnieg na namiotach i wozach. |
| update158 | Widoczne mewy, kaczki i orły z własnymi głosami, ryk konkretnego jelenia na jesieni. |
| update159 | Praca w wiosce: drugi sposób pracy, przerwy, sięganie po narzędzie, podnoszenie i odkładanie ładunku. |
| update160 | Walka z bliska: ciosy przechodzące jeden w drugi, postawa, praca nóg, nowe reakcje na trafienie i upadki na bok. |
| update161 | Dzieci bawiące się na placu, kury, gęsi i świnie z własnymi głosami. |
| update162 | Atlas o 45% mniejszy w pamięci karty: cienie na własnych stronach, ciaśniejsze klatki, mniej wywołań rysowania. |
| update163 | Lord w siodle: dwa ciosy płynnie po sobie, zasłona i reakcje na trafienia, żywy koń w walce, upadek z konia, koń dęba po zwycięstwie. |
| update164 | Pasterze z kosturem, gwizdem na psa i fujarką; rybacy wyciągają ryby i sieci, z przerwami. |
| update165 | Łodzie cumujące i wyciągnięte na brzeg, śnieg na nich i na stosach broni w obozie. |
| update166 | Postacie dwa razy gęstsze, faktura materiałów, twarze i dłonie, nowe uzbrojenie żołnierzy i lorda. |
| update167 | Wieśniacy w strojach swoich zajęć, druga para postaci, fryzury i brody, dokładniejsze narzędzia i ładunki. |
| update168 | Budynki prawie dwa razy gęstsze, nowe powierzchnie, szkielety, okna, dachy i drobiazgi przy ścianach. |
| update169 | Koń z mięśniami, grzywą i rzędem, sierść i pióra, dokładniejsze zwierzęta hodowlane i dzikie. |
| update170 | Drzewa z osobnych liści w sześciu gatunkach, kora, konary i podszyt, dokładniejsze zboże, rzepa i len. |
| update171 | Dokładne domy rzemiosł, namioty, palisada i brama, wozy, studnia, pomnik, kramy, młyn, kamienny krąg i fort. |
| update172 | Szczegółowy teren: źdźbła, kamyki, bruk, ściółka, skały i otoczaki na brzegach; głazy i kopalnia od nowa. |
| update173 | Pierwsze wypiekanie grafiki około 2,5 raza szybsze. |
| update174 | Ptaki z osobnych piór, haftowane sztandary, dokładne łodzie, taran, drabiny i stos sygnałowy. |
| update175 | Płynniejszy ruch: 16 kierunków w chodzie i jeździe, kurs z przebytej drogi, więcej klatek. |
| update176 | 19 nowych dźwięków z bliska: kroki na sześciu podłożach, ładunki, broń, upadki, taran, sztandary, łodzie. |
| update177 | Obracające się koło młyna, brama na zawiasach, kobiety noszące wodę ze studni, hartowanie w kuźni. |
| update178 | Ostry interfejs w każdej rozdzielczości: litery, wypukłe ikony, dokładna minimapa, drewniane panele, większy kursor. |
| update179 | Mapa świata rysowana jak dawne mapy, nowe tło tytułu z zamkiem i wioską, wypukły napis tytułowy. |
| update180 | Teren z bliska: kępy trawy, koniczyna, piarg i błoto, dwa razy gęściej malowane podłoże, fale i piana na wodzie. |
| update181 | Efekty z bliska: włókna i odrywające się języki ognia, popiół, zwoje dymu, iskry z błyskiem i odbiciem, kurz w kolorze podłoża. |
| update182 | Pogoda z bliska: zasłony deszczu, rozbryzgi kropel, płatki śniegu z kształtem, widoczne pioruny, smugi mgły nad wodą. |
| update183 | Pobojowisko i ślady: odciski w błocie i piasku, osmalona ziemia z żarem i popiołem, odłamki z kształtem i cieniem. |
| update184 | Falujące zboże, ruch gałęzi i liści, rośliny rozchylane przez idących, kilwater za łodziami i brodzącymi. |
| update185 | Ruiny według rodzaju zabudowy i rzemiosła, 10 rodzajów porzuconego sprzętu na pobojowisku. Jednorazowe przeliczenie sprite'ów. |
| update186 | Domy płoną i są odbudowywane w etapach: dach, krokwie, ściany, rusztowanie i cieśle. Jednorazowe przeliczenie sprite'ów. |
| update187 | Dźwięki: pożar, walące się dachy i ściany, zgliszcza, ciosanie belek, deszcz na dachach i wodzie, szum zboża, żelazo na pobojowisku. |
| update188 | Zwierzęta otrząsają się, grzebią kopytem, drapią się, przeciągają i skubią bok, widać pracę szczęki. Jednorazowe przeliczenie sprite'ów. |
| update189 | Stojący ludzie przestępują z nogi na nogę, rozglądają się, poprawiają broń, przeciągają się i grzeją dłonie na mrozie. Jednorazowe przeliczenie sprite'ów. |
| update190 | Otwierane drzwi, domownicy na progu, okiennice zamykane na noc i przed burzą, pranie na sznurach. Jednorazowe przeliczenie sprite'ów. |
| update191 | Motyle nad kwiatami, ważki i nartniki nad wodą, ule z pszczołami przy sadach, płatki z kwitnących drzew. |
| update192 | Sople na okapach, śnieżki, bałwan i ślizgawka. Jednorazowe przeliczenie sprite'ów. |
| update193 | Dożynki: grajkowie z melodią, tańce w parach i w łańcuchu, stoły, wieniec i lampiony. Jednorazowe przeliczenie sprite'ów. |
| update194 | Osady zawsze na płaskowyżach. Dawne miejsca z bliska: pielgrzymi i świece, kruki i nietoperze, mgła i światła w kręgu. Jednorazowe przeliczenie sprite'ów. |
| update195 | Mosty i groble z bliska: słoje, kora i lina, woda przy palach, widoczna budowa mostu, zwęglone pale po pożarze. |
| update196 | Budowa z bliska: młyny i groble rosną etapami, cieśle przy robocie, stosy drewna, kozły i wióry. |
| update197 | Rzeki z bliska: bystrza, wodospady z mgiełką i szumem, kamienie w nurcie, powalone drzewa. |
| update198 | Cmentarze przy osadach: groby po zmarłych mieszkańcach, pogrzeby z dzwonem, lampki i odwiedzający. |
| update199 | Przystań z bliska: pomosty, beczki, kosze z rybami, sieci na żerdziach, wędkarz, mewy na palach. |
| update200 | Drogi z bliska: drogowskazy na rozstajach, kamienie graniczne, płoty i bramy przy wjazdach, deski na mokrych odcinkach. |
| update201 | Lasy z bliska: paprocie, grzyby, omszałe pnie, dymiący mielerz ze smolarzem. |
| update202 | Pastwiska z bliska: zagroda z owcami, kamienny szałas, pasterz z fujarką, poidło, sterty siana zależne od pory roku. |
| update203 | Wiatraki z bliska: skrzydła kręcące się z wiatrem, budynek obracany dyszlem, młynarz z workami, ruchomy cień, dźwięk skrzydeł. |
| update204 | Kopalnie z bliska: skały i wejście w 3D, wózek na szynach, szyb z kołowrotem, dymarka z miechem; większe wiatraki i szałasy. |
| update205 | Proporcje i cienie: większe mielerze, cmentarze, drogowskazy, płoty i pomosty, miękkie cienie pod nimi. |
| update206 | Obejścia chat: ogródki z warzywami zależne od pory roku, drewutnie, kurniki, beczki na deszczówkę, domownik przy pracy. |
| update207 | Skały z bliska: głazy w 3D, rumowiska pod stromymi zboczami, kopczyki kamieni na szczytach i przy drogach. |
| update208 | Obóz z bliska: zaostrzone paliki, proporce przy wejściu, stojaki z włóczniami i tarczami, skrzynie, stół, drewno. |
| update209 | Wybrzeże z bliska: skały w morzu z falującą pianą i mewami, wodorosty, muszle, wyrzucone pnie, wraki łodzi. |
| update210 | Mokradła z bliska: pałki wodne, turzyca, lilie, spróchniałe pnie, martwe drzewa, błędne ogniki nocą. |
| update211 | Gródek z bliska: palisada, brama, dom załogi i kamienna wieża w 3D, budowa etapami, wartownik i ogień na wieży. |
| update212 | Kapliczka, kamienny krąg i stos sygnałowy w 3D i w ludzkiej skali, stos rosnący po kłodzie, pielgrzymi omijający świece. |
| update213 | Studnia z ruchomym kołowrotem, pomnik i stragany w 3D i w ludzkiej skali, trzy rodzaje towaru. |
| update214 | Palisada, brama przy drodze, podnoszone drabiny, taran i przewracające się pale w 3D i w ludzkiej skali. |
| update215 | Młyn wodny z kołem w korycie, łodzie rybackie i żołnierskie, szeroka łódź lorda i przystań w 3D i w ludzkiej skali. |
| update216 | Namioty, szałasy banitów, kozły z bronią i wozy z ładunkiem w 3D i w ludzkiej skali, płynne rozbijanie obozu. |
| update217 | Ognisko z kociołkiem, stos dożynkowy, stoły, wieniec i girlanda w 3D i w ludzkiej skali, biesiada omija szopy i płoty. |
| update218 | Chaty wieśniaków w 3D, wyższe o 45%, cztery style, ruchome drzwi i okiennice, pożar i odbudowa po kawałku. |
| update219 | Chaty długie i stodoły w 3D, otwierane wrota, lukarna z sianem, dym z chat długich. |
| update220 | Warsztaty w 3D: spichlerz, dom rybacki, dom łowiecki, tartak i kuźnia; poprawione szyby. |
| update221 | Prostsze bryły budynków na oddalenie, teren w kaflach: o 33-48% mniej trójkątów w kadrze. |
| update222 | Pola w 3D: łany zboża i lnu, rzepa, kapusta, ścierniska i mendle; falują na wietrze i rozstępują się przed ludźmi. |
| update223 | Sady w 3D: kwitnące jabłonie, owoce znikające podczas zbiorów, drabina i kosze. |
| update224 | Las w 3D: osiem rodzajów drzew w czterech porach roku, 1,6 raza wyższych; plik `CLAUDE.md`. |
| update225 | Krzewy i trzciny w 3D; cała roślinność jest teraz bryłami. |
| update226 | Owce i świnie w 3D: pierwsze animowane bryły. |
| update227 | Jelenie, wilki i psy w 3D. |
| update228 | Konie, muły i wodzowie w 3D; mniejszy atlas sprite'ów. |
| update229 | Wszyscy ludzie w 3D; atlas sprite'ów cztery razy mniejszy. |
| update230 | Koniec sprite'ów: cała gra jest w 3D i niczego nie generuje przy starcie. |
| update231 | Prawdziwe cienie wszystkiego, co stoi i chodzi; usunięty stary kod malujący domy, drzewa i uprawy. |
| update232 | Odbicia w wodzie, nocą także smugi światła od ognia. |
| update233 | Wybór jakości grafiki, licznik klatek (F8), lżejsze cienie i odbicia. |
| update234 | Koniec zacięć przy przybliżaniu; czysty obraz pod menu. |
| update235 | Ubrania ludzi jako ciągła tkanina z fałdami. |
| update236 | Konie i muły z jednej gładkiej skóry, grzywa i ogon w pasmach. |
| update237 | Owce, świnie, jelenie, wilki i psy z jednej gładkiej skóry. |
| **update238** | Łąki w 3D: kępy trawy i kwiaty, które kołyszą się na wietrze i rozchylają pod nogami. |
| update127 | Falowanie gorącego powietrza, żar z shadera ognia, płynne rozpalanie i dogasanie, wiatr w płomieniach; poprawka: ogień nie prześwituje przez wzgórza i domy. |
| update126 | Ogień rysowany shaderem: płonące dachy, drzewa, mosty i ogniska jako płynnie liżące płomienie zamiast wypiekanych klatek. |
| update125 | Rywal ocenia obronę wioski z bronią z magazynu i palisadą (`Rival.defence`); obwarowanej, uzbrojonej wioski nie atakuje zbyt słabym oddziałem. |
| update124 | Test headless wyboru ofiary przez rywala (`gradlew rivalChoiceTest`): pamięć porażki, gorączka, rozejm. |
| update123 | Pamięć porażki: odparty ród przez 4 dni omija wioskę gracza; wiersz na karcie wioski. |
| update122 | Wdzięczność po odsieczy: przez 6 dni rekrutacja w wiosce bez utraty lojalności; wiersz na karcie wioski. |
| update121 | Odsiecz: obroniona wioska gracza +0,12 lojalności, chorągwie, wiwaty i podziękowanie; poprawki listy klawiszy (stopka, ciemna plansza). |
| update120 | Rozkaz „Na pomoc” (V): drużyna rusza bronić dzwoniącej wioski gracza i atakuje napastnika. |
| update119 | Alarm wioski gracza: czerwony pierścień na minimapie przy każdym uderzeniu i wpis w kronice z nazwą napastnika. |
| update118 | Znaczniki alarmu na krawędzi ekranu dla dzwoniących wiosek gracza poza kadrem; kliknięcie przenosi kamerę. |
| update117 | Dzwony alarmowe: zaatakowana wioska bije w dzwon, coraz szybciej, gdy zbiera się milicja; słyszany z daleka i z kierunku wioski. |
| update116 | Fraza straty: ciemne, molowe cztery takty, gdy gracz traci wioskę (zdobycie, przejęcie, bunt). |
| update115 | Fraza zwycięstwa: po zdobyciu wioski cztery jasne, durowe takty na kresce taktowej muzyki pola. |
| update114 | Muzyka mapy: bęben, lutnia i rogi dochodzą z postępem kampanii (2/6/15 regionów). |
| update113 | Dźwięk przelotu: wiatr na wysokości przechodzi w odgłosy ziemi przy opadaniu kamery. |
| update112 | Przelot na starcie: nazwy wiosek w barwach właścicieli unoszą się nad mapą i gasną przy lądowaniu kamery. |
| update111 | Przelot kamery nad regionem na starcie bitwy (pomijany); poprawka NPE przy strzale myśliwego. |
| update110 | Ekran ładowania: 12 porad z rozgrywki w 10 językach, zmienianych co 4,5 s. |
| update109 | Ładowanie zapisanej bitwy: na desce data z zapisu, podbój, wioski gracza i stan drużyny. |
| update108 | Ładowanie: tekstura terenu malowana pasami po klatce, pasek postępu rośnie płynnie, 6 etapów z własnymi napisami. |
| update107 | Ekran ładowania bitwy: deska z nazwą regionu, miniaturą i cechami, pasek postępu i nazwa etapu; budowa regionu w 4 etapach po klatce. |
| update106 | Mapa świata: karta regionu z miniaturą terenu, liczbą wiosek i rywali, trudnością, udziałem terenu i opisem cech. |
| update105 | Mapa świata: nowo otwarte regiony wyłaniają się płatami spod mgły, sepia przechodzi w kolor, podmuch wiatru. |
| update104 | Po zwycięstwie drużyna odmaszerowuje kolumną (kamera za nią), a na mapie świata chorągiew spada na zdobyte pole z bębnem i kurzem. |
| update103 | Wkroczenie do regionu: drużyna wchodzi kolumną od strony, z której przyszła na mapie świata, i rozbija obóz na miejscu. |
| update102 | Mapa świata: animowany przemarsz chorągiewki z kropkowanym szlakiem przed bitwą, róg i bęben, kliknięcie pomija. |
| update101 | Zdobycie wioski: chorągiew wjeżdżająca na maszt, proporce na dachach przez 25 s, krótki zew rogów `CAPTURE` dla gracza. |
| update100 | Pasek sił u góry ekranu w czasie walki drużyny gracza (`ForceBar`): ludzie stojący po obu stronach w barwach frakcji, imię wodza lub nazwa wioski wroga. |
| update99 | Broń i żywność na ziemi nie są zbierane samoczynnie. Prawy klik wysyła wodza, który podnosi przedmiot (`Warband.orderFetch/fetching`); wieśniacy znoszą tylko drewno. |
| update98 | Muzyka bitwy narasta w trzech stopniach: nowa warstwa `FRAY` (wielkie bębny, rogi, talerz) dochodzi przy zaciętej walce. |
| update97 | Okruchy walki (`Debris`): drzazgi z włóczni i tarcz, grudy ziemi, błoto, śnieg i bryzgi wody przy chybionych strzałach i upadkach (`Conflict.Event.weapon`, `EventKind.IMPACT`). |
| update96 | Odrzut po trafieniu (krok w tył od przeciwnika, lekkie ugięcie, powrót w ok. 0,3 s) i upadek w tył po śmiertelnym ciosie (`Unit.recoil*`, `WorldSprites.figure`). |
| update95 | Odgłos marszu zależny od podłoża (trawa, błoto, bruk/most, śnieg, bród). Poprawka: region bez wiosek lub z jedną wioską (kolejne, łagodniejsze przejścia rozmieszczania osad; `Region.conquest` przy braku osad zwraca 100%). |
| update94 | Pogłos w gęstym lesie: krótki, miękki ogon dźwięków zależny od gęstości lasu wokół słuchacza (`Sfx.setForest`, `Sfx.woods`). |
| update93 | Zimą rolnicy łowią ryby, polują lub rąbią drewno zamiast siedzieć w domu, a wiosną wracają na pola; kilku rolników na jednym polu pracuje obok siebie, a rybacy na brzegu rozchodzą się po różnych miejscach. |
| update92 | Szron na trawie późną jesienią i przy cienkim śniegu, zaspy nawiane pod chaty i wzdłuż palisady (osłona od wiatru w kanale B `TrackTexture`). |
| update91 | Kałuże na brukowanych placach wiosek (bruk w kanale G `TrackTexture`), mokry, lśniący bruk, rozbryzgi kropli na ziemi w ulewie. |
| update90 | Deszcz i śnieg na karcie graficznej (`Precipitation`, `Precip.vert/frag`): ulewa jako gęsta zasłona smug, śnieżyca jako wir płatków, gęstość z natężenia, bez przebudowy siatki co klatkę; kręgi od kropli w kałużach. |
| update89 | Miękkie cienie rzucane przez wzgórza i urwiska, wypiekane w teksturze terenu (`TerrainTexture.Shadows`); drzewa w cieniu przyciemnione (`TerrainTexture.sunlight`). |
| update88 | Szybsze szukanie tras: nieosiągalny cel zamieniany na najbliższą osiągalną komórkę zamiast zalewania lądu, kopiec liczb `long` zamiast `PriorityQueue` (`Pathfinder`, trasa ok. 2 razy szybciej). |
| update87 | Echo od zboczy i klifów: pomiar ścian wokół słuchacza (`Echoes.survey`), opóźnione, stłumione odbicia głośnych dźwięków z kierunku ściany, podwójne odbicie w dolinach (`Sfx.setEcho`, `Sfx.update`, `Sfx.wet`). |
| update86 | Menu tytułowe i menu pauzy na dębowej desce (`MenuPlaque`) z ikonami przy przyciskach (nowe ikony `StatIcons`: róg, nuta, drzwi, księga, strzałki). |
| update85 | Mapa świata z ruchem morza, cieniami chmur i płynącą mgłą nad nieznanymi regionami (shader `WorldMap.frag`); mgła w dolinach na ekranie tytułowym (`TitleMist.frag`). |
| update84 | Ikony przy wszystkich wierszach karty zaznaczenia (`StatIcons`: tarcza, miecz, kowadło, łódź, zwój, gwiazda i in.) oraz dymki z opisem po najechaniu na pasek. |
| update83 | Karta zaznaczenia ze wskaźnikami: ikony i kolorowe paski zdrowia, lojalności, morale, żywności, mieszkańców i palisady; nazwa wioski i imię wodza w nagłówku. |
| update82 | Suknie wieśniaczek do kostek: spod rąbka widać tylko buty, nie łydki; na siedząco suknia i fartuch na kolanach. |
| update81 | Ostrzejsze postacie: większa skala ludzi i zwierząt, ciemny kontur przy wypiekaniu, twardsze światło, ujemne przesunięcie mipmap w `Sprite.frag`, szersze odstępy w szyku. |
| update80 | Ikony w panelu rozkazów (`CommandIcons`, `IconComponent` w przyciskach, nazwa wyrównana do lewej za ikoną). |
| update79 | Optymalizacja: wspólna przebudowa kawałków lasu i pierwszeństwo kadru (`VegetationMesh.rebuild(int[]...)`), pomijanie sprite'ów poza kadrem (`WorldSprites.setView`), rzadsze szukanie grobli (`causewayLooked`), zapamiętany `marshShare`. Test wydajności `PerfRun`. |
| update78 | Muzyka pór roku: `Music.Track.SPRING/AUTUMN/WINTER`, tryby miksolidyjski i eolski, nowe partie (`slowLute`, `bells`, `slowMelody`, `melodyAt`), `Soundtrack.setSeason` z przejściem i komponowaniem na żądanie. (Zawartość update76 trafiła do repozytorium jako „update77”.) |
| update76 | Pożary: płomienie z migotaniem, słupy dymu przed dachem (`WorldSprites.flames`), unoszone wiatrem żarzące się iskry (`Sparks.ember`), mocniejsza łuna, trzask ognia przy płonących domach (`Ambience` pętla CAMP). |
| update75 | Obrys zaznaczonego oddziału (`Sprite.frag`, `Texel`, powiększone quady), panorama pętli otoczenia i bitwy (`Ambience.setPlacePans/setBattlePan`, pozycjonowane pętle, `Sfx.listener()`). |
| update74 | Poprawki od gracza: muł kupca przebiera nogami w marszu i nie pochyla łba co chwilę (`Pedlars.followMule`, `muleStill`), płaszcze widoczne na żołnierzach (`Figure.Body.CLOAKED`, `CLOTH_WOOL`). Smugi strzał (`ProjectileMesh`). |
| update73 | Cykady od nowa, według nagrania terenowego: wspólny takt ok. 6 Hz, kliknięcia ok. 200 Hz, rezonatory 2,7–6 kHz (`Ambience.cicadas`, `Cicada`, `Ring`). Błysk trafionej postaci (`Unit.flash`, `Sprite.frag`), kurz w miejscu starcia. |
| update72 | Wiatr: kołysanie roślin w shaderze sprite'ów (`SWAY`, `TexCoord2`, `Sprites.setWind`), fale wiatru na łąkach. Rozmycie tilt-shift ograniczone do wąskiego paska przy krawędziach (uwaga gracza). |
| update71 | Dźwięk miejsca: pętle `SURF`, `RIVER`, `LEAVES`, `FROGS`, `VILLAGE` w `Ambience`, `setPlace`, badanie kadru w `BattleState.surveyPlace`, dźwięki wsi (topór, młotek, nowy `BARK`). |
| update70 | Woda III i atmosfera: przybój morza i jezior, odbicia chmur na wodzie, mgła przy ziemi dla terenu i sprite'ów (`mist`, uniform `Mist`, `Sprites.setClouds(time, clouds, mist)`), mgła według pory roku i wilgoci. |
| update69 | Woda II: gładkie linie brzegowe rzek (`waterLevelAt`, `riverSurface`, `groundAt`), ciągły profil koryta i zboczy doliny (`Rivers.cut`), łagodne i suche brody (`placeFords`), nurt rzek (`riverFlow`, `FlowTexture`, `HAS_FLOW`), nowy wygląd rozlewisk. |
| update68 | Oprawa I: `DioramaFilter` (tilt-shift wg głębi, wyostrzenie, korekcja barw pór roku i deszczu), FXAA, klawisz F7. Ziarno i rzeźba gruntu z bliska, kępy i kwiaty wrzosu w shaderze terenu. Dwuliniowe `moorAt` (koniec schodków na wrzosowiskach). |
| update67 | Wędrowni kupcy: `Pedlars` (przybycie, trasa, handel w wioskach, napady, eskorta, odejście), sprite muła jucznego (`Animals.mule`), postać kupca w `WorldSprites`, karta `Picker.Kind.PEDLAR`, minimapa, komunikaty, zakup mieczy klawiszem T, cele band (`Bandits`) i głodnych rywali (`Rival.robPedlar`), `Warband.receiveArms`. |
| update66 | Groble przez bagna (`Roads.causewayRoute/layCauseway`, `BattleMap.buildCauseway/causeways`, `Settlements.causeways`, bale w `BridgeMesh`, minimapa, komunikaty). Błotnista droga przez bagno (`Unit`, `Pathfinder`). Zlecenia budowy w panelu handlu (`Settlements.works/commission`, `Warband.WORKS_PRICE`). Postęp budów na karcie wsi. Ochrona przed otwarciem panelu handlu poza zasięgiem. |
| update65 | Młyny wodne (`Settlements.mills`, `millSite`, `BattleMap.riverPointNear`, `Structures.mill`, karta, komunikat), zbiory ×1.2. Zasadzki i kryjówki band w trzcinie (`Concealment.cover`). Mosty na minimapie. Okienkowe `Pathfinder.refresh` przy mostach. |
| update64 | Życie na jeziorach: `BattleMap.isLake/isFishingWater`, łodzie rybackie i wyskakujące ryby na jeziorach. Optymalizacja tekstury terenu: wolne szumy liczone na siatce co pół jednostki, ok. 20% szybciej. |
| update63 | Jeziora: wypełnianie zagłębień algorytmem priority-flood, wybór głębokich i dużych zagłębień w głębi lądu, płaskie dno, woda w `riverDepth`, komunikat startowy. Mokradła liczone przed jeziorami. |
| update62 | Zachowania mieszkańców: kryjówka przy napadzie (`Settlements.chooseRefuge`, `Settlement.refuge*`), mniejsze łupy band, dożynki (`Settlements.feasts`, ognisko w `WorldSprites`), komunikaty. |
| update61 | Optymalizacja: koszt kroku w `Pathfinder` liczony raz dla całej siatki i odświeżany tylko po zmianie lasu, wody, dróg lub mostów, przez co trasy liczą się ok. 2× szybciej. Szczątki rysowane najwyżej raz na sekundę. Szybsza podłoga w szumie tekstury terenu. Poprawki: płonący most odliczał czas o połowę za wolno, a gracz mógł zaczynać grę w ruinach i dostawać gródek za darmo. |
| update60 | Palenie mostów: `BattleMap.bridgeNear/burnBridge`, `Region.burnBridge`, `Rival.burnBehind`, klawisz X, dym i ogień, komunikaty. Wełna w karawanach (ładunek 4) i zakup płaszczy w `TradePanel`. |
| update59 | Wylewy rzek: `Floods`, `BattleMap.floodPlain/floodAt/fordDrowned/onBridge`, koszt tras, spowolnienie, gnicie pól, `FloodTexture` i `HAS_FLOOD` w `Terrain.frag`, komunikaty. |
| update58 | Gródki: odbudowa ruin (`Region.fortify`), `Landmarks.Site.owner/work`, premie w obronie, leczenie i lojalności, AI rywali `seizeFort` i obóz w gródku, duszek `Structures.fort`, sztandar, karta, minimapa i komunikaty. |
| update57 | Ukrycie w lesie: `Concealment`, flaga `Unit.hidden`, pomijanie ukrytych w renderze, minimapie, paskach zdrowia i `Picker`, ostrzeżenie „wróg w lesie”, rywale nie widzą ukrytego gracza. |
| update56 | Osłona lasu (`Vegetation.coverAt`, `BattleMap.coverAt/going`): spowolnienie, koszt tras, łuki, atak z lasu, zasadzki rywala i kryjówki band w lesie, karta terenu. |
| update55 | Pasterze (`Job.SHEPHERD`): wybór pasterza, stróżowanie stada przed wilkami i myśliwymi, mleko i wełna. Wełniane płaszcze żołnierzy (`Soldier.cloak`) łagodzą zimę. Na karcie wioski jest wełna, na karcie armii płaszcze, a karta terenu pokazuje mokradło i wrzosowisko. |
| update54 | Wrzosowiska i głazy: generator `Moors`, tekstura, roślinność, pastwiska, wolniejsze pola, sprite'y głazów, minimapa, komunikat startowy. |
| update53 | Dawne miejsca (`Landmarks`): ruiny, kamienne kręgi i kapliczki z rozmieszczeniem, efektami w walce, morale i lojalności, AI broniącym się w ruinach, duszkami, kartą w `Picker`, komunikatami i minimapą. |
| update52 | Mokradła: generator `Marshes`, spowolnienie marszu, koszty w `Pathfinder` i `Roads`, trzcina (`Vegetation.Species.REED` i sprite w `Trees`), gorączka bagienna, tańsze domy dzięki trzcinie, kara w walce w bagnie, tekstura terenu, minimapa, komunikat startowy. |
| update51 | Pobór zależny od fachu (`Warband.tradeWeapon`), wyższy limit poboru w wioskach rolniczych, opis na karcie wioski, tabliczki fachu w `VillageMarkers`. |
| update50 | Specjalizacja wiosek (`Settlement.Craft`): rejestr produkcji, wybór fachu względem regionu z histerezą i wygasaniem, +20% plonu, preferencje zawodów, karawany drewna i żelaza za żywność, nowe komunikaty. Rywale cenią wioski górnicze. Poprawka: nosiciel żywności zawrócony przez wojnę oddawał ładunek jako drewno. |
| update49 | Sieć dróg (`Roads`): drzewo rozpinające wiosek z dodatkowymi połączeniami, A* z kosztem wzniesień i rabatem za istniejącą drogę (powstają trakty), wygładzone łuki. Drogi to trwałe zużycie w `Tracks`. `Pathfinder` preferuje drogi i trzyma się ich na zakrętach. Nowy most dostaje drogę wieś–most–druga strona. Roślinność omija drogi, a minimapa je rysuje. Plan rozwoju przeniesiony do `README.md`. |
| update48 | Brody jako teren obronny (modyfikatory trafienia i obrażeń). Wieśniacy budują mosty: odkładają 1.5 drewna dziennie do puli 20. Most to model 3D z pomostem nad niezmienionym terenem, komunikatem, pingiem na minimapie i dźwiękiem młotka. Pathfinder odświeża się po moście. AI rywala broni przeprawy, gdy jest słabszy. |
| update47 | Rzeki z nazwami, brodami, łąkami nadrzecznymi i płytkim korytem na własnym poziomie. |
| update46 | Karta armii z informacją o uzbrojeniu. |
| update45 | Ikony wodzów na minimapie jako postacie w kolorze frakcji. |
| update44 | Obwódki stanu wiosek na minimapie. |
| update43 | Znaczniki stanu wiosek na mapie (`VillageMarkers`). |
| update42 | Pożary (`Wildfire`), podsumowanie zwycięstwa, rywale wykorzystujący cechy regionu, balans. |
| update41 | Cechy regionów (`RegionTraits`): wpływ na pogodę, faunę, bandy i surowce. |
| update40 | Wieśniacy zabijający zwierzęta nożem podchodzą blisko i robią to szybciej. |
| update39 | Ekran klawiszologii (`KeysHelp`). |
| update38 | Bardziej szczegółowe figury i 16 klatek animacji. |
| update37 | Poświata ognisk i okien (`Glow`). |
| update36 | Ekonomia osad: broń, handel. |
| update35 | Pogoda w shaderze terenu, AI rywala. |
| update34 | Maska wioski (bruk, pola) w shaderze. |
| update33 | Ambient dźwiękowy, poprawa zachowań wieśniaków przy ognisku. |
| update32 | Ślady i wydeptane ścieżki w terenie, chód żołnierzy w kolumnie. |
| update31 | Miękki dym (`Smoke`), nowe dźwięki walki. |
| update30 | Ścieżki (`Tracks`), znaczniki rozkazów, dźwięki kliknięć. |
| update29 | Poprawki mapy świata i ekonomii wiosek. |
| update28 | Grafika tytułowa, chmury, pył, iskry, paski zdrowia. |
| update9–27 | Fundamenty: mapa świata, regiony, osady, armie, walka, rywale, zapis gry, tłumaczenia. |

---

## 5. Kolejne zadania rozwojowe (następna iteracja)

Od update138 priorytetem jest oprawa: grafika, animacja i dźwięk. Nowe mechaniki są wstrzymane.

Od update166 najważniejsze są złożoność, detal, dokładność i ostrość modeli.

Wzorem szczegółowości jest Age of Empires 2.

1. **Wrzosowiska i torfowiska w 3D**: krzewinki wrzosu i kępy turzycy w miejsce samej malowanej ziemi.

---

## Testy (headless, katalog `build/test`)

- `SaveTest`: zapis i odczyt stanu.
- `SiegeEndTest` (update137), w repo: `src/test/java/com/crownandblade/world/SiegeEndTest.java`, uruchamiany przez `gradlew siegeEndTest`. Sprawdza handlarza w domu i w drodze, człowieka odciętego od wioski, zwrot ładunku do magazynu oraz trzy regiony po 200 dni (żadne oblężenie dłuższe niż 14 dni). Na kodzie z update136 zawodzi 6 z 7 przypadków.
- `RivalChoiceTest` (update124), w repo: `src/test/java/com/crownandblade/world/RivalChoiceTest.java`, uruchamiany przez `gradlew rivalChoiceTest` (bez frameworka testowego; wypisuje przypadki i kończy się kodem 1 przy błędzie). Sprawdza wybór ofiary przez rywala w przygotowanym regionie: silny, najedzony rywal, jedna słaba wioska gracza, armia gracza daleko. Przypadki:
  - zwykła ofiara → atak;
  - pamięć porażki tego rodu → brak ataku;
  - pamięć porażki wygasła → atak;
  - pamięć porażki innego rodu → atak;
  - gorączka w wiosce → brak ataku;
  - rozejm z graczem → brak ataku;
  - (update125) pełna wioska przeciw 5-osobowej drużynie: otwarta → atak, z palisadą i uzbrojona → brak ataku.
- `MarchInTest` (update103): drużyna startuje od strony podejścia i dochodzi do obozu w regionach 0, 1, 5, 6, 12.
- `HeadlessAudio`: pełna symulacja bez dźwięku.
- `RivalTest3`: postęp rywala.
- `BalanceTest -Ddays=N <regiony>`: balans ekonomii, zdarzeń i mostów.
- `FordTest`: trasy przez bród.
- `HoldTest -Dregion=N` (update48): słabszy rywal zajmuje własny brzeg przeprawy.
- `SiteCount`: ile osad ma miejsce na most.
- `BridgeRoute`: trasa przez rzekę przed mostem i po nim (116 → 26 jednostek).
- `BridgeDbg -Ddays=N <region>`: drewno i postęp mostu w osadach.
- `RoadTest -Dn=N` (update49): drogi w regionach, czas budowy i udział drogi w najdłuższej trasie.
- `RoadPic -Dregion=N`: obrazek PNG mapy z drogami i trasą.
- `BridgeRoad -Dregion=N`: droga przez nowy most.
- `PerfRun -Dspeedups=N -Dframes=N -Dregion=N` (update79): gra bez okna. Mierzy średni czas klatki od klatki 300; razem z `-XX:StartFlightRecording` daje profil JFR.
- `MusicDump` (update78): komponuje każdy utwór, podaje długość, poziom i czas.
- `BedDump` (update71): syntezuje każdą pętlę otoczenia, podaje głośność, szczyt i szew pętli, zapisuje surowe próbki do obejrzenia spektrogramu.
- `PedlarTest -Ddays=N [-Descort=1] <region>` (update67): przybycia, napady, pochwały i odejścia kupców; z `-Descort` armia gracza idzie obok kupca.
- `PedlarSave` (update67): zapis i odczyt regionu z kupcem w drodze.
- `CausewayProbe` (update66): kandydaci na groble we wszystkich 25 regionach.
- `CausewayDbg -Ddays=N <region>` (update66): plany grobli, postęp drewna i zbudowane groble.
- `CommissionTest <region>` (update66): opłacone budowy i dzień ich ukończenia.
- `MillDbg -Ddays=N` (update65): młyny powstałe w regionach i ich położenie względem rzeki.
- `LakeFish` (update64): wioski nad jeziorami i miejsca połowu z łodzi na jeziorze.
- `LakePic` (update63): jeziora we wszystkich 25 regionach z czasem budowy mapy i obrazkiem PNG 6 regionów.
- `FeastTest -Dregion=N` (update62): dożynki jesienią i wybór kryjówki przy alarmie.
- `PaintTime -Dregion=N` (update61): czas budowy mapy, regionu, roślinności i tekstury terenu.
- `RivalTest4`: RivalTest3 z wypisaniem właścicieli dawnych miejsc i wiosek.
- `BurnTest` (update60): most skraca trasę z 314 do 26 jednostek, a po spaleniu wraca ona do 314.
- `FloodTest -Dregion=N` (update59): poziom wody, zalany ląd i pola przez 40 dni wiosny, obrazek PNG.
- `FortTest` (update58): gracz odbudowuje ruiny w gródek, a rywal zajmuje go, gdy gracz odejdzie.
- `HideTest` (update57): kto jest ukryty przy różnych odległościach gracza od lasu.
- `CoverTest` (update56): rozkład osłony lasu w regionach i czas liczenia tras.
- `ShepDbg -Ddays=N <regiony>` (update55): liczba pasterzy, zapasy wełny i liczebność owiec w czasie.
- `MoorPic` (update54): obrazek PNG wrzosowisk i głazów w 6 regionach.
- `LandPic -Dregion=N` (update53): obrazek PNG z rozmieszczeniem dawnych miejsc.
- `RuinTest -Dregion=N`: słabszy rywal zajmuje ruiny i trzyma szyk.
- `MarshPic` (update52): obrazek PNG mokradeł w 6 regionach z ich udziałem w lądzie.
- `FenInfo <regiony>`: mokradła wokół wiosek i pól.
- `LevyTest` (update51): uzbrojenie rekrutów według fachu wioski.
- `CraftIcons`: podgląd tabliczek fachów w pliku PNG.
- `CraftDbg -Ddays=N <regiony>` (update50): specjalizacje wiosek, rejestr produkcji i liczba karawan według towaru.
