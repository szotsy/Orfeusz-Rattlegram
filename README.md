# Orfeusz Rattlegram

**Rádiós szöveges üzenetküldés és GPS-pozíció-megosztás Androidra.**

Az Orfeusz Rattlegram (OR) az eredeti [Rattlegram](https://github.com/aicodix/rattlegram) hangmodemre épülő, önálló Android-alkalmazás. A cél, hogy a hagyományos Rattlegram szöveges rádiós adatátvitelét praktikus rádiós kezelőfelülettel, háttérvétellel és helyzetmegosztással egészítse ki.

> **Állapot:** az `1.0.0` debug build elkészült a fejlesztési ágon; a `main` ág és a kiadási címke változatlan.

## Képernyőképek

**Üzenetek – rendezett beszélgetésnézet**

![Rendezett beérkező és elküldött üzenetek](docs/Screenshot_20261208_094700_Orfeusz%20Rattlegram.jpg)

**Menü – gyors hozzáférés a fő funkciókhoz**

![Az alkalmazás főmenüje](docs/Screenshot_20261208_094707_Orfeusz%20Rattlegram.jpg)

**Offline radar – állomások és távolsággyűrűk internetkapcsolat nélkül**

![Offline radar távolsággyűrűkkel és állomásjelölésekkel](docs/Screenshot_20261208_094742_Orfeusz%20Rattlegram.jpg)

## Mit ad hozzá az eredeti Rattlegramhoz?

Az eredeti Rattlegram biztosítja a hangfrekvenciás modemes átvitelt. Az Orfeusz erre építve az alábbi alkalmazásszintű funkciókat adja hozzá:

- **Háttérben történő vétel:** előtérben futó Android-szolgáltatás tartja aktívan a vételt akkor is, amikor az alkalmazás nincs a képernyőn. A működéshez állandó Android-értesítés és mikrofonengedély szükséges; a készülék energiatakarékossági beállításai befolyásolhatják.
- **Üzenetnapló:** a vett és elküldött üzenetek, a feladó hívójele és az időpont áttekinthető, buborékos felületen jelenik meg.
- **Ping:** rövid rádiós tesztüzenet küldése és a beérkező pingek jelzése.
- **GPS-pozíció küldése:** a saját aktuális koordináták kézzel, rádiós adatként továbbíthatók.
- **Beérkező pozíciók kezelése:** a vett koordináták hívójel szerint elmentődnek, és a radaron megjelennek.
- **Offline radar:** hálózati kapcsolat nélkül is használható, saját pozíció köré rendezett radaros nézet a vett állomásokkal.
- **Organic Maps-export:** egyetlen gombnyomással az összes aktuális partnerpont GPX-fájlba kerül, a partnerek hívójelével együtt; az Orfeusz közvetlenül megnyitja az Organic Mapset, telepítés hiányában pedig a Play Áruházat.
- **Iránytű:** északi vagy menetirány szerinti tájolás a radarnézetben.
- **Állomáskezelés:** a vett állomások külön jelölést kapnak; kiválasztható, melyik állomás távolságát és kapcsolatát szeretnéd követni.
- **Rugalmas hangbeállítások:** bemeneti hangforrás, vételi és adási csatorna, mintavételi frekvencia, vivőfrekvencia és adási mód beállítása.
- **Vételi szintjelző:** vizuális visszajelzés a beérkező hang jelszintjéről.
- **Rezgéses értesítés:** a beérkező üzenetekhez állítható rezgésjelzés.
- **Többnyelvű felület:** magyar, angol, német és orosz nyelvi erőforrások.

## Orfeusz és az eredeti Rattlegram

| Funkció | Eredeti Rattlegram | Orfeusz Rattlegram |
|---|---|---|
| Rattlegram hangmodem | Igen | Igen, az eredeti modemre épül |
| Szöveges rádiós üzenet | Igen | Igen |
| Ping | Igen | Igen |
| Üzenetnapló és áttekinthető buborékok | Alapfelület | Bővített kezelőfelület |
| Háttérvételi szolgáltatás | Nem része az eredeti alkalmazásnak | Igen |
| GPS-pozíció küldése/fogadása | Nem | Igen |
| Névvel ellátott partnerpontok exportja Organic Mapsbe | Nem | Igen |
| Offline radar | Nem | Igen |
| Távolság és iránytű | Nem | Igen |
| Állomásonkénti jelölés | Nem | Igen |
| Részletes hang- és rezgésbeállítások | Alap modembeállítások | Kibővített beállítások |

A két alkalmazás közötti különbség az alkalmazásfunkciókban van: az OR nem állítja, hogy az eredeti Rattlegram modeménél nagyobb hatótávot, jobb érzékenységet vagy eltérő rádiós teljesítményt biztosítana.

## Fontos korlátozások

- A GPS-pozíció küldése jelenleg **kézi művelet**; automatikus, időzített pozícióküldés nincs.
- A helyzetmegosztás rádiós adatként működik, nem internetes helymeghatározó szolgáltatás.
- Az offline radar nem letölthető térképcsomag: a saját és a partnerpozíciókat, irányokat és távolságokat jeleníti meg.
- Az Organic Maps külön telepítendő alkalmazás; az Orfeusz GPX-formátumban adja át a névvel ellátott partnerpontokat.
- A háttérvételhez mikrofonengedély és az Android által megkövetelt előtér-szolgáltatás szükséges. Egyes gyártói energiatakarékossági korlátozások megszakíthatják.
- Az eredeti Rattlegrammal közös hangmodem nem jelenti azt, hogy az OR saját GPS-adatformátumát a módosítatlan alkalmazások is értelmezni tudják.

## Letöltés

A fejlesztési ág debug APK-ja a [GitHub Actions build](https://github.com/szotsy/Orfeusz-Rattlegram/actions/runs/48234462830) artifactjai között tölthető le. Ez még nem nyilvános kiadás.

## Követelmények

- Android 6.0 (API 23) vagy újabb.
- Mikrofonengedély a rádiós vételhez.
- Helymeghatározási engedély a GPS-funkciókhoz.
- Az Organic Maps telepítése szükséges a pontok importálásához; ha nincs telepítve, az Orfeusz a Play Áruházba irányít.

## Fordítás és build

A projekt Gradle Wrapperrel építhető. Android SDK 36, Android NDK `28.2.13676358` és CMake `3.22.1` szükséges.

Debug APK készítése:

```bash
./gradlew assembleDebug
```

A GitHub Actions munkafolyamat automatikusan készít debug buildet. A kiadási build aláírásához a repository titkai között beállított Android aláírókulcs szükséges.

## Eredeti projekt és licenc

Az Orfeusz Rattlegram az [Ahmet Inan által készített Rattlegram](https://github.com/aicodix/rattlegram) Android/C++ forrására épül.

- Eredeti projekt: [aicodix/rattlegram](https://github.com/aicodix/rattlegram)
- Beemelt upstream verzió: **1.19**
- Beemelt commit: `c850991f74970b382790d87565388adadb3ea95a`
- Az eredeti Rattlegram licenc: **0BSD**
- Az Orfeusz saját, eredeti kiegészítéseinek licencelése: **GNU GPL-3.0-only**

A GPL-3.0 licenc nem írja felül az eredeti Rattlegram 0BSD licencét vagy más külső összetevők saját licencét. A szerzői jogi és licencmegjelöléseket meg kell őrizni. Részletek:

- [LICENSE](LICENSE) – a GPL-3.0 teljes szövege
- [LICENSES.md](LICENSES.md) – a licencek hatóköre
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) – külső összetevők és attribúciók
- [UPSTREAM.md](UPSTREAM.md) – az eredeti forrás pontos verziója és beemelése
- [UPSTREAM_README.md](UPSTREAM_README.md) – az eredeti projekt README-je

## Adatvédelem

A mikrofon hangját az alkalmazás a Rattlegram dekódolásához használja. A vételhez ideiglenes memóriapuffert alkalmaz; a mikrofonhangot nem hangfelvételként menti. A dekódolt üzenetek és a megosztott koordináták helyben, az alkalmazás működéséhez szükséges módon tárolódnak.

## Közreműködés

Hibát vagy fejlesztési javaslatot a [GitHub Issues](https://github.com/szotsy/Orfeusz-Rattlegram/issues) oldalon lehet jelezni.
