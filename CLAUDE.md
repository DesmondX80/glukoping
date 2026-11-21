# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Glukoping on yhden käyttäjän sivuladattava Android-sovellus (Kotlin, Compose, minSdk 33). Se hakee tuoreimman Libre 3 -glukoosiarvon epävirallisesta LibreLinkUp-rajapinnasta ja näyttää sen ilmoituksena käyttäjän valitsemin välein (`AppSettings.intervalMinutes`, 1–1440 min, oletus 30 = :00 ja :30). Sovellus ei tee hälytyksiä eikä tallenna historiaa. Ainoa arvon tulkinta on widgetin valinnainen väritys (`AppSettings.widgetRangeColor`, `WidgetText.level`: 4,0–9,9 vihreä, 10,0–15,0 oranssi, muuten punainen). Widget kertoo lisäksi sensorin päättymisestä (`WidgetText.sensorEnded`: `Reading.sensorEndsAt` = `sensor.a` + `LluParser.SENSOR_LIFETIME` 14 vrk on ohitettu, haku onnistui ja lukema ei ole tuore; `WidgetText.SENSOR_ENDED`). Käyttäjälle tarkoitetut ohjeet ovat README.md:ssä. Koodi, kommentit, käyttöliittymätekstit ja commit-viestit kirjoitetaan suomeksi.

## Pelisäännöt

- Älä pyydä LibreLinkUp-tunnuksia. Älä kirjoita tunnuksia, tokenia tai glukoosiarvoja tiedostoihin, testeihin tai lokeihin. Jäsennysvirheessä lokiin saa kirjoittaa vain vastauksen rakenteen (`LluException.Parse.structure`: avaimet ja tyypit, ei arvoja).
- Älä lisää riippuvuuksia kysymättä. Versiot ovat tiedostossa `gradle/libs.versions.toml`.
- Jokainen muutos on oma commitinsa, ja `./gradlew test` menee läpi ennen committia.
- Kun käyttäjälle näkyvä toiminta muuttuu, nosta `versionCode` ja `versionName` tiedostossa `app/build.gradle.kts` ja päivitä README.

## Komennot

```
./gradlew test                                   # kaikki yksikkötestit
./gradlew :app:testDebugUnitTest --tests 'fi.glukoping.QuietHoursTest'   # yksi testiluokka
./gradlew assembleDebug                          # APK: app/build/outputs/apk/debug/
./gradlew installDebug                           # asennus kytkettyyn puhelimeen
```

Kehitys tehdään WSL:ssä. adb on Windowsin puolella polussa `/mnt/c/platform-tools/adb.exe` (ei PATHissa). Android SDK on kansiossa `~/android-sdk` (`local.properties`). Jos `installDebug` ei löydä laitetta, asenna APK suoraan komennolla `/mnt/c/platform-tools/adb.exe install -r app/build/outputs/apk/debug/app-debug.apk`. README:n Vianetsintä-osiossa on adb-tarkistukset (`dumpsys alarm`, Doze-testi, `logcat -s FetchWorker`).

GitHub Actions (`.github/workflows/build.yml`) ajaa `./gradlew test` ja `assembleDebug` jokaisesta pushista ja tallentaa APK:n artefaktiksi. Mainissa se tekee lisäksi GitHub-releasen `v<versionName>` APK:n kanssa, jos sitä ei vielä ole. Releasea ei päivitetä saman version uusista pusheista.

Kaikki buildit allekirjoitetaan repoon tallennetulla debug-avaimella `app/debug.keystore`, joka on tarkoituksella poikkeus `.gitignore`n `*.keystore`-säännöstä. Älä poista avainta äläkä vaihda sitä, koska muuten päivitys ei mene vanhan asennuksen päälle.

## Arkkitehtuuri

Ajastusketju (`fi.glukoping`):

1. `HourlyScheduler.schedule` laskee seuraavan ilmoitusajan (`nextSlot`: paikallisesta keskiyöstä valitun välin välein aikajanalla, jokainen vuorokausi alkaa klo 0.00). Se asettaa `setExactAndAllowWhileIdle`-hälytyksen, jonka extrana on ilmoitusaika (`EXTRA_SCHEDULED_AT`). Ketju on yksi kerrallaan uudelleen asetettava hälytys, ei toistuva hälytys.
2. `AlarmReceiver` ajastaa **ensin** seuraavan hälytyksen ja käynnistää vasta sitten haun, jotta ketju ei katkea, vaikka haku kaatuisi. `RescheduleReceiver` palauttaa ketjun käynnistyksen, kellonajan tai aikavyöhykkeen muutoksen ja päivityksen jälkeen. `WatchdogWorker` (jaksollinen 15 min, ja `SettingsActivity.onResume`) ajaa puhtaan `ChainWatch.check`in: kadonnut hälytys (PendingIntent puuttuu) ajastetaan uudelleen, ja jos `nextAlarmAt` on erääntynyt ilman laukeamista (tai yli `MISSED_TOLERANCE` myöhässä), aika kirjataan `AppSettings.missedSlotAt`iin ja näytetään Tila-näkymässä kuittaukseen asti. Siksi sovelluksen avaaminen ei saa ajastaa ketjua sokeasti uudelleen.
3. `FetchWorker` on expedited-tyyppinen, uniikki WorkManager-työ. Sillä ei ole tarkoituksella verkkorajoitetta, jotta lentotilassakin tulee virheilmoitus. Työ tarkistaa järjestyksessä hiljaisen ajan, tunnukset ja `blockReason`in ja ajaa sitten `HourlyFetch`in. Hae nyt (`FetchNowReceiver`: ilmoituksen painike ja widgetin napautus) käyttää samaa työtä `manual`-lipulla ja `KEEP`-politiikalla: hiljainen aika ei estä sitä (`QuietHours.skipsFetch`), mutta `blockReason` estää. Ajastettu haku käyttää `REPLACE`-politiikkaa.
4. `HourlyFetch` on puhdas ja testattava virhetaulukko. Verkko- ja 5xx-virheissä sekä 429:ssä yritetään uudelleen, kunnes ilmoitusajasta on kulunut `graceFor(interval)` (10 min, tai väli jos se on lyhyempi). Väärät tunnukset ja `StepRequired` ovat *blocking*-virheitä: ne tallentuvat `AppSettings.blockReason`iin, eikä kirjautumista yritetä uudelleen ennen kuin käyttäjä ajaa yhteystestin. Näin tili ei lukitu.
5. Jos `GlucoseWidget` on näytöllä (`isActive`), tulos ja myös virhe menevät widgetiin ilmoituksen sijaan, eikä hiljainen aika estä hakua. Tuore arvo piirretään tason värillä (`WidgetContent.level`, `R.color.widget_text_normal`/`_warning`/`_critical`), jos asetus on päällä. Widget tallentaa uusimman lukeman salattuna (`CredentialStore.lastReading`), poistaa sen `onDisabled`issa ja himmentää arvon epätarkalla hälytyksellä, kun lukema vanhenee. `GlucoseTile` (pika-asetusruutu, `AppSettings.tileAdded`) käyttää samaa lukemaa ja `widgetError`ia mutta ei korvaa ilmoitusta. Lukema poistetaan vasta, kun sekä widget että ruutu on poistettu. Ruutu piirretään `onStartListening`issa (paneelin avautuessa), ja teksti tulee `TileText`istä `WidgetText`in päältä.
6. `Notifier` ja `NotificationText` muodostavat ilmoituksen. Lukema on tuore, jos se on alle 10 minuuttia vanha. Vanhaa arvoa ei koskaan näytetä tuoreena, ja jokainen ilmoitusaika tuottaa jonkin ilmoituksen hiljaista aikaa lukuun ottamatta.

LibreLinkUp (`fi.glukoping.llu`):

- `LluClient` hoitaa kirjautumisen, alueohjauksen (redirect alueen osoitteeseen, korkeintaan yksi uusi kirjautuminen), yhden uudelleenkirjautumisen 401-vastauksen jälkeen ja account-id-otsakkeen (SHA-256 käyttäjätunnisteesta). API-versio tulee asetuksista (`AppSettings.apiVersion`, oletus `LluClient.DEFAULT_VERSION`). Jos status 920 -vastauksessa on kelvollinen ja nykyistä uudempi `data.minimumVersion`, `LluClient` tallentaa sen `onVersionUpgrade`-kutsulla ja yrittää kerran uudelleen.
- **Kaikki kenttänimet ja status-koodit ovat tiedostossa `LluParser.kt`**, joten rajapinnan muuttuessa korjaukset tehdään sinne. Onnistumispolku on varmistettu oikeaa rajapintaa vastaan. Virhepolkujen status-koodit (2, 4, 920) perustuvat avoimiin lähteisiin.
- Virheet ovat `LluException`-alaluokkia (`LluModels.kt`), ja niiden viestit näytetään sellaisenaan käyttäjälle ilmoituksessa.
- Istunto välitetään `LluSessionStore`-rajapinnan kautta. Tuotannossa toteutus on `CredentialStore` (Keystoren AES-256-GCM, ei EncryptedSharedPreferencesia), testeissä `InMemorySessionStore`.

Käyttöliittymä (`fi.glukoping.ui`): `SettingsActivity` on ainoa aktiviteetti, jossa on kolme välilehteä (`StatusScreen`, `SettingsScreen`, `PermissionsScreen`). Sovellus on aina tumma (`Theme.kt`, `Palette`). Ikonit ovat vektoridrawableja, koska Material-ikonikirjastoa ei ole riippuvuuksissa. Näkymät lukevat asetukset suoraan `AppSettings`ista, ja ne koostetaan uudelleen `refresh`-laskurin muuttuessa (näkymään palattaessa tai `onChanged`-kutsun jälkeen).

Sovelluksen tila: `GlukopingApp` luo singletonit (`credentials`, `settings`, `llu`), joihin päästään `context.app`-laajennuksella. `AppSettings` sisältää ei-salaiset asetukset ja tilan SharedPreferencesissa. Varmuuskopiointi on estetty.

## Testit

- JVM-yksikkötestit tiedostossa `app/src/test` (`unitTests.isReturnDefaultValues = true`). Instrumentointitestejä ei ole. Android-riippuvainen koodi pidetään ohuena, ja logiikka (`nextSlot`, `HourlyFetch`, `NotificationText`, `WidgetText`, `QuietHours`, `LluParser`, `NextAlarmProgress`, `ChainWatch`, `TileText`) testataan ilman Androidia. Aika ja viive injektoidaan.
- `LluClientTest` ajetaan MockWebServeriä vasten. Fixturet ovat hakemistossa `app/src/test/resources/llu/`, ja ne ovat keksittyjä ja anonymisoituja (ks. sen README.md). Uudet fixturet tehdään samalla tavalla eikä koskaan oikeista vastauksista kopioiden.
