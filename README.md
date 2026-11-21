# Glukoping

Android-sovellus, joka näyttää valitun välin mukaan (oletus 30 min: :00 ja :30) ilmoituksen tuoreimmasta
Libre 3 -glukoosiarvosta (mmol/l), trendinuolesta ja lukeman iästä. Arvo
luetaan LibreLinkUp-pilvestä, joten virallinen Libre 3 -sovellus hoitaa
edelleen sensorin ja hälytykset.

Ilmoituksen sijaan arvon voi näyttää myös kotinäytön widgetissä (ks. Widget).

Sovellus **ei** tee matala- tai korkea-hälytyksiä, tulkitse arvoa eikä
tallenna historiaa. Se asennetaan sivulatauksena yhdelle käyttäjälle.

> LibreLinkUp-rajapinta on epävirallinen ja voi muuttua varoittamatta. Jos
> ilmoitus sanoo "Rajapinnan vastaus on muuttunut", katso Vianetsintä.

## Esivaatimukset

- LibreLinkUp-tili, jossa kutsu Libre 3 -sovelluksesta ja käyttöehdot on
  hyväksytty. Oman lukeman pitää näkyä LibreLinkUp-sovelluksessa.
- Android 13 tai uudempi.

## Asennus

### Suoraan puhelimessa

1. Lataa `.apk`-tiedosto puhelimeen. Valmis APK löytyy GitHubista
   kohdasta **Releases**: avaa uusin julkaisu (esim. `Glukoping 0.14.1`)
   ja lataa sen kohdasta **Assets** tiedosto `glukoping-0.14.1.apk`.
2. Avaa tiedosto. Android kysyy luvan asentaa tuntemattomia sovelluksia:
   salli se sille sovellukselle, jolla avasit tiedoston (esim. Tiedostot tai
   selain), ja palaa asennukseen.
3. Jos Play Protect varoittaa tuntemattomasta kehittäjästä, valitse
   **Asenna silti**.

### Tietokoneelta adb:llä

1. Puhelimessa: ota kehittäjäasetukset käyttöön (Asetukset → Tietoja
   puhelimesta → napauta *Koontiversion numero* 7 kertaa) ja kytke
   Kehittäjäasetuksista **USB-virheenkorjaus** päälle.
2. Kytke puhelin USB:llä ja hyväksy virheenkorjauskysely.
3. Rakenna ja asenna:
   ```
   ./gradlew installDebug
   ```
   tai asenna valmis APK:
   ```
   adb install -r app-debug.apk
   ```

#### Langaton yhteys

Johtoa ei tarvita, kun puhelin on yhdistetty Wi-Fin kautta. Silloin johdon
irrottaminen ei keskeytä asennusta. Puhelimen ja tietokoneen on oltava samassa
verkossa.

1. Kytke Kehittäjäasetuksista **Langaton virheenkorjaus** päälle.
2. Hae puhelimen osoite ja yhdistä:
   ```
   adb mdns services      # näyttää rivin _adb-tls-connect._tcp  IP:PORTTI
   adb connect IP:PORTTI
   adb devices -l         # puhelin näkyy muodossa IP:PORTTI
   ```
   Jos tietokone on jo valtuutettu USB-virheenkorjauksessa, paritusta ei
   tarvita. Muussa tapauksessa valitse puhelimessa *Muodosta laitepari
   koodilla* ja aja ensin `adb pair IP:PARIPORTTI KOODI`. Paritusportti on eri
   kuin yhdistysportti.
3. Portti vaihtuu, kun puhelin käynnistyy uudelleen tai langaton
   virheenkorjaus kytketään pois päältä. Aja silloin vaihe 2 uudelleen.

Jos puhelin on kytketty sekä johdolla että langattomasti, valitse laite
asennuksessa erikseen: `adb -s IP:PORTTI install -r app-debug.apk`.
`./gradlew installDebug` asentaa sovelluksen kaikkiin yhdistettyihin laitteisiin.

Kaikki buildit allekirjoitetaan repon jaetulla debug-avaimella
(`app/debug.keystore`), joten päivitys menee aina vanhan päälle riippumatta
siitä, millä koneella se on rakennettu. Avain on vain sivulatausta varten eikä
ole salainen.

### Siirtyminen vanhasta Libre3 Ping -versiosta

Versiosta 0.13.0 alkaen sovelluksen tunniste on `fi.glukoping` (aiemmin
`fi.libre3ping`). Android pitää sitä eri sovelluksena, joten uusi versio ei
päivity vanhan päälle eikä peri sen tunnuksia tai asetuksia. Poista vanha
versio (`adb uninstall fi.libre3ping` tai puhelimen asetuksista), asenna
Glukoping ja tee käyttöönotto alusta. Lisää widget ja pika-asetusruutu
uudelleen.

## Käyttöönotto

Sovelluksessa on kolme välilehteä: **Tila**, **Asetukset** ja **Luvat**.

1. Avaa **Glukoping** (kuvakkeessa vihreä pisara ja signaaliaallot).
2. Syötä **Asetukset**-välilehdellä LibreLinkUp-sähköposti ja -salasana ja
   paina **Testaa yhteys**. Arvon pitää täsmätä LibreLinkUp-sovellukseen.
3. Myönnä **Luvat**-välilehdellä puuttuvat luvat:
   - **Ilmoitukset**: ilman tätä ilmoitusta ei näy.
   - **Tarkat hälytykset**: yleensä myönnetty automaattisesti.
   - **Akun optimoinnin ohitus**: suositeltava, koska osa valmistajista
     viivästyttää taustahälytyksiä. Vastaa **Salli**.
4. **Tila**-välilehden oikeassa yläkulmassa pitää lukea **Päällä** (napautus
   kytkee pingin päälle tai pois). Rengas näyttää seuraavan ilmoitusajan ja
   kuinka monta minuuttia siihen on.

Tila-välilehdellä näkyvät myös viimeisin haku, lupien tila, widget ja
hiljainen aika. Ruudun napautus vie asetukseen, jolla sitä muutetaan.

Sovellus tarkistaa noin 15 minuutin välein ja aina avattaessa, että seuraava
hälytys on asetettu. Jos hälytys on kadonnut (esim. pakotettu pysäytys tai
valmistajan akunsäästö), se asetetaan uudelleen. Jos ilmoitusaika jäi tämän
vuoksi väliin, Tila-välilehdellä näkyy varoitus, kunnes painat **Kuittaa**.

Valinnaiset asetukset:

- **Ilmoitusväli**: Tila-välilehden pikavalinnat 15, 30 ja 60 min tai
  **Muu** (ks. Ilmoitusväli).
- **Näytä arvo lukitusnäytöllä** (Asetukset): kytke pois, jos arvo ei saa
  näkyä lukitusnäytöllä.
- **Hiljainen aika** (Asetukset): ei ilmoituksia annettuna aikana (esim.
  22.00–7.00).
- **API-versio** (Asetukset → Lisäasetukset): versio, jona sovellus esiintyy
  LibreLinkUpille. Jos LibreLinkUp hylkää version ja kertoo vaaditun version,
  sovellus vaihtaa sen itse ja yrittää kerran uudelleen. Jos ilmoitus silti
  sanoo "API-versio vanhentunut", kirjoita tähän LibreLinkUp-sovelluksen
  versio (esim. `4.17.0`) ja aja yhteystesti.
- Ääni ja värinä säädetään Androidin ilmoitusasetuksista kanavalle
  *Tuntilukema*.

Asennettu versio näkyy Asetukset-välilehden alareunassa.

## Ilmoitusväli

Ilmoitusväli kertoo, kuinka usein lukema haetaan ja näytetään: 1–1440
minuuttia, oletus 30. Se valitaan Tila-välilehden pikavalinnoista tai
kohdasta **Muu** (myös Asetukset → Pingi → Muuta). Ilmoitusajat lasketaan keskiyöstä,
ja jokainen vuorokausi alkaa ilmoituksella klo 0.00. Esimerkiksi:

| Väli | Ilmoitusajat |
|---|---|
| 30 min | :00 ja :30 |
| 15 min | :00, :15, :30, :45 |
| 45 min | 0.00, 0.45, 1.30, … 23.15, sitten taas 0.00 |

Lyhyt väli tarkoittaa enemmän LibreLinkUp-kutsuja ja akunkulutusta. Jos
pyyntöjä on liikaa, rajapinta voi vastata "Liikaa pyyntöjä". Lepotilassa
(Doze) Android voi lisäksi viivästyttää hyvin tiheitä hälytyksiä, joten
akun optimoinnin ohitus kannattaa myöntää.

## Widget

Lisää widget **Asetukset**-välilehden kohdasta **Widget → Lisää widget** tai kotinäytön
widget-valikosta. Kun widget on lisätty, Widget-kortissa lukee vihreällä
`✓ Widget on lisätty kotinäytölle`. Kun widget on näytöllä:

- Ilmoituksia ei näytetä. Lukema ja myös virheet näkyvät widgetissä.
- Widget päivittyy samoina aikoina kuin ilmoitukset (ks. Ilmoitusväli), heti
  lisättäessä ja kun painat **Testaa yhteys**. Hiljainen aika ei koske
  widgetiä.
- Widgetin napautus hakee uuden lukeman heti (alarivillä lukee `Haetaan…`).
  Sovellus avataan käynnistimen kuvakkeesta.
- Kun lukema on 10 minuuttia vanha, arvo himmenee, trendinuoli poistuu ja
  teksti on `Ei tuore · klo 14.59`.
- **Arvon väritys** (Widget-kortin kytkin, oletuksena pois): tuore arvo näkyy
  vihreänä välillä 4,0–9,9, oranssina välillä 10,0–15,0 ja punaisena, kun se
  on alle 4,0 tai yli 15,0 mmol/l. Väri määräytyy näytetystä (pyöristetystä)
  arvosta. Vanha arvo on aina himmennetty, eikä sitä väritetä. Väri ei ole
  hälytys: siitä ei tule ääntä eikä ilmoitusta.
- Kun sensori on päättynyt, alarivillä lukee oranssilla
  `Vaihda sensori · klo 14.59` (kellonaika on viimeisimmän lukeman). Teksti
  näkyy vasta, kun sensori on oikeasti lakannut lähettämästä arvoja: LibreLinkUpin
  ilmoittamasta aktivointiajasta on kulunut vähintään 14 vuorokautta, haku
  onnistuu, mutta uusin lukema ei ole enää tuore. Toimiva sensori (esim. 15 vrk
  kestävä Libre 3 Plus) ei siis saa kehotusta etuajassa. Hakuvirheen aikana
  näkyy virhe, ja teksti häviää, kun uusi sensori näkyy LibreLinkUpissa. Sama teksti näkyy pika-asetusruudussa. Tästäkään ei
  tule ääntä eikä ilmoitusta.
- Uusin lukema (yksi arvo) tallennetaan salattuna puhelimeen, jotta widget
  voidaan piirtää uudelleen. Se poistetaan, kun viimeinen widget poistetaan.
- Tummassa teemassa widgetin tausta on tumma turkoosi (`#001918`). Vaaleassa
  teemassa se seuraa puhelimen järjestelmävärejä.

Kun widget poistetaan, ilmoitukset palaavat seuraavasta ilmoitusajasta.

## Pika-asetusruutu

Lisää ruutu **Asetukset**-välilehden kohdasta **Pika-asetusruutu → Lisää
pika-asetusruutu** tai muokkaamalla pika-asetuksia (ruutu *Verensokeri*).
Lisäyksen jälkeen kortissa lukee vihreällä `✓ Ruutu on lisätty pika-asetuksiin`.

- Ruutu näyttää uusimman lukeman, trendinuolen ja mittausajan. Vanha lukema
  näkyy himmennettynä tekstillä `Ei tuore · klo 14.59`, kuten widgetissä.
- Napautus hakee uuden lukeman (Hae nyt).
- Ruutu **ei** korvaa ilmoituksia. Se päivittyy samoista hauista.
- Jos **Näytä arvo lukitusnäytöllä** on pois päältä, lukitulla laitteella
  ruutu näyttää vain `Avaa lukitus nähdäksesi lukeman`.
- Uusin lukema tallennetaan salattuna samoin kuin widgetille. Se poistetaan,
  kun sekä ruutu että viimeinen widget on poistettu.

## Ilmoitukset

Ilmoituksen **Hae nyt** -painike hakee uuden lukeman heti ja korvaa
ilmoituksen. Ajastetut ilmoitusajat eivät muutu. Hiljainen aika ei estä
käsin pyydettyä hakua. Jos haku on pysäytetty (väärät tunnukset tai
hyväksymättömät ehdot), Hae nyt näyttää syyn eikä yritä kirjautua.

| Tilanne | Otsikko | Teksti |
|---|---|---|
| Tuore lukema (alle 10 min) | `6,4 mmol/l →` | `Mitattu 14.59 · 1 min sitten` |
| Vanha lukema (10 min tai yli) | `Ei tuoretta lukemaa` | `Viimeisin 6,4 mmol/l klo 13.42` |
| Haku epäonnistui | `Verensokerin haku epäonnistui` | Lyhyt syy |

Jokainen ilmoitusaika tuottaa ilmoituksen (paitsi hiljaisena aikana). Vanhaa
arvoa ei koskaan näytetä tuoreena.

## Vianetsintä

| Ilmoitus / tila | Mitä tehdä |
|---|---|
| Ei verkkoyhteyttä | Sovellus yrittää uudelleen 10 min ilmoitusajan jälkeen (lyhyemmällä ilmoitusvälillä välin loppuun asti). Tarkista verkko. |
| Väärä sähköposti tai salasana | Korjaa tunnukset ja paina **Testaa yhteys**. Sovellus ei yritä itse uudelleen, jottei tili lukitu. |
| Avaa LibreLinkUp ja hyväksy ehdot | Avaa LibreLinkUp, hyväksy ehdot ja aja **Testaa yhteys**. |
| API-versio vanhentunut, vaaditaan 4.17.0 | Sovellus yritti jo vaihtaa version itse, mutta LibreLinkUp hylkäsi senkin. Kirjoita lisäasetuksiin puhelimesi LibreLinkUp-sovelluksen versio ja paina **Testaa yhteys**. |
| API-versio vanhentunut (ilman versionumeroa) | LibreLinkUp ei kertonut vaadittua versiota. Kirjoita lisäasetuksiin puhelimesi LibreLinkUp-sovelluksen versio (Androidin asetukset → Sovellukset → LibreLinkUp) ja paina **Testaa yhteys**. |
| LibreLinkUp-yhteyttä ei löydy | Hyväksy kutsu LibreLinkUpissa. |
| Rajapinnan vastaus on muuttunut | Rajapinta on muuttunut. Yhteystesti näyttää vastauksen rakenteen (vain avaimet, ei arvoja); korjaus tehdään tiedostoon `LluParser.kt`. |
| Tila: "Ilmoitus klo … jäi väliin" | Hälytys ei lauennut, mutta ajastus on jo palautettu. Jos tämä toistuu, myönnä akun optimoinnin ohitus ja salli taustatoiminta valmistajan akkuasetuksista. |
| Ilmoitusta ei tule lainkaan | Tarkista sovelluksen luvat, akun optimointi ja että Tila-välilehdellä lukee **Päällä**. |

Tarkistukset adb:llä:

```
# Sovelluksen seuraava hälytys (pitää olla seuraava ilmoitusaika)
adb shell dumpsys alarm | grep -A3 fi.glukoping

# Doze-testi: pakota laite lepotilaan; ilmoituksen pitää silti tulla ajallaan
adb shell dumpsys deviceidle force-idle
# Takaisin normaaliksi
adb shell dumpsys deviceidle unforce

# Ketjun palautus: pakotettu pysäytys poistaa hälytyksen, sovelluksen
# avaaminen palauttaa sen (lokiin "Ketju palautettu"). Jos ilmoitusaika ehtii
# kulua ennen avaamista, Tila-välilehdellä näkyy väliin jäänyt ilmoitus.
adb shell am force-stop fi.glukoping

# Sovelluksen lokit (eivät sisällä tunnuksia, tokenia eikä glukoosiarvoja)
adb logcat -s FetchWorker WatchdogWorker
```

Joissakin puhelimissa (esim. Xiaomi, Huawei, OnePlus, Samsung) taustatoiminta
tai "automaattinen käynnistys" pitää sallia myös valmistajan omista
akkuasetuksista. Valmistajakohtaiset ohjeet: <https://dontkillmyapp.com>.

## Hyväksymisajo (24 h)

- [ ] 24 tunnin ajossa (näyttö pois, ei laturissa) oletusvälillä tulee 48 ilmoitusta, jokainen 60 s sisällä ilmoitusajasta (:00 tai :30)
- [ ] Ilmoituksen arvo on sama kuin LibreLinkUp-sovelluksessa samalla minuutilla
- [ ] Uudelleenkäynnistyksen jälkeen seuraava ilmoitus tulee avaamatta sovellusta
- [ ] Lentotilassa tulee virheilmoitus, ei vanhaa arvoa
- [ ] **Testaa yhteys** palauttaa arvon 5 sekunnissa
- [ ] Tunnuksia, tokenia tai arvoja ei löydy logcatista eikä reposta

## Kehitys

- Kotlin, Jetpack Compose, OkHttp, kotlinx.serialization, WorkManager,
  coroutines. minSdk 33.
- Yksikkötestit: `./gradlew test` (MockWebServer ja anonymisoidut fixturet
  hakemistossa `app/src/test/resources/llu/`).
- CI (`.github/workflows/build.yml`) ajaa testit ja rakentaa debug-APK:n
  jokaisesta pushista. Ajon tila näkyy myös PR:ssä. APK on ajon
  artefakteissa 30 päivää, ja se on allekirjoitettu samalla
  `app/debug.keystore`-avaimella kuin paikalliset buildit. Kun mainiin
  tulee uusi `versionName`, jolle ei ole vielä julkaisua, CI tekee
  GitHub-releasen `v<versionName>` ja liittää siihen APK:n
  (`glukoping-<versio>.apk`). Saman version uudet pushit eivät muuta
  julkaisua, joten versio nostetaan aina ennen julkaistavaa muutosta.
- Tunnukset salataan Android Keystoren AES-256-GCM-avaimella
  (`CredentialStore`). Niitä ei tallenneta repoon, testeihin eikä lokeihin.

| Komponentti | Vastuu |
|---|---|
| `LluClient`, `LluParser` | LibreLinkUp-kutsut, otsakkeet, alueohjaus, jäsennys |
| `CredentialStore` | Salatut tunnukset ja istunto |
| `HourlyScheduler` | Seuraava ilmoitusaika valitulla välillä ja tarkka hälytys |
| `AlarmReceiver` | Ajastaa ensin seuraavan hälytyksen, sitten käynnistää haun |
| `ChainWatch`, `WatchdogWorker` | Vahtikoira: palauttaa kadonneen hälytyksen ja kirjaa väliin jääneen ilmoitusajan |
| `RescheduleReceiver` | Uudelleenajastus käynnistyksen, kellon tai aikavyöhykkeen muutoksen ja päivityksen jälkeen |
| `FetchWorker`, `HourlyFetch` | Haku ja virhetaulukko |
| `GlucoseTile`, `TileText` | Pika-asetusruutu; ei korvaa ilmoituksia |
| `FetchNowReceiver` | Hae nyt: ilmoituksen painike ja widgetin napautus |
| `Notifier`, `NotificationText` | Ilmoituskanava ja sisältö |
| `GlucoseWidget`, `WidgetText` | Kotinäytön widget; korvaa ilmoitukset, kun se on näytöllä |
| `SettingsActivity`, `ui/` | Tumma käyttöliittymä: Tila, Asetukset ja Luvat |
