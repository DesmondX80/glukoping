package fi.glukoping.ui

import android.app.PendingIntent
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fi.glukoping.GlucoseTile
import fi.glukoping.GlucoseWidget
import fi.glukoping.HourlyScheduler
import fi.glukoping.QuietHours
import fi.glukoping.R
import fi.glukoping.app
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val s = app.settings
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf(app.credentials.email.orEmpty()) }
    var password by remember { mutableStateOf(app.credentials.password.orEmpty()) }
    var apiVersion by remember { mutableStateOf(s.apiVersion) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }

    fun saveCredentials() {
        val changed = email.trim() != app.credentials.email || password != app.credentials.password
        app.credentials.setCredentials(email.trim(), password)
        if (changed) s.blockReason = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Asetukset", fontSize = 24.sp, fontWeight = FontWeight.Bold)

        Card {
            CardTitle("Pingi")
            SwitchRow("Pingi päällä", s.enabled) {
                s.enabled = it
                HourlyScheduler.schedule(context)
                onChanged()
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ilmoitusväli", fontSize = 16.sp)
                    Text("${s.intervalMinutes} min, ajat keskiyöstä", color = Palette.TextDim, fontSize = 13.sp)
                }
                TextButton(onClick = { showIntervalDialog = true }) { Text("Muuta") }
            }
        }

        Card {
            CardTitle("LibreLinkUp-tili")
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Sähköposti") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Salasana") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { saveCredentials(); testResult = "Tallennettu" }) { Text("Tallenna") }
                Button(
                    enabled = !testing && email.isNotBlank() && password.isNotEmpty(),
                    onClick = {
                        saveCredentials()
                        testing = true
                        testResult = "Haetaan…"
                        scope.launch {
                            testResult = runConnectionTest(context)
                            testing = false
                            onChanged()
                        }
                    },
                ) { Text("Testaa yhteys") }
            }
            testResult?.let { SelectionContainer { Text(it, fontSize = 15.sp, lineHeight = 21.sp) } }
        }

        WidgetCard(refresh, onChanged)

        TileCard(refresh, onChanged)

        QuietAndLockCard()

        Card {
            CardTitle("Lisäasetukset")
            DimText(
                "API-versio on LibreLinkUp-sovelluksen versio, jona Glukoping esiintyy. " +
                    "Jos LibreLinkUp hylkää version ja kertoo vaaditun version, sovellus vaihtaa sen itse. " +
                    "Muuten kirjoita tähän puhelimesi LibreLinkUp-sovelluksen versio (esim. 4.17.0), " +
                    "tallenna ja paina Testaa yhteys.",
            )
            OutlinedTextField(
                value = apiVersion,
                onValueChange = { apiVersion = it },
                label = { Text("API-versio") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { s.apiVersion = apiVersion; testResult = "Tallennettu" }) {
                Text("Tallenna API-versio")
            }
        }

        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        Text(
            "Glukoping ${info.versionName} (${info.longVersionCode})",
            color = Palette.TextDim,
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }

    if (showIntervalDialog) {
        IntervalDialog(
            current = s.intervalMinutes,
            onDismiss = { showIntervalDialog = false },
            onSave = {
                setInterval(context, it)
                showIntervalDialog = false
                onChanged()
            },
        )
    }
}

private const val ACTION_WIDGET_PINNED = "fi.glukoping.WIDGET_PINNED"

@Composable
private fun WidgetCard(refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val manager = context.getSystemService(AppWidgetManager::class.java)
    // refresh luetaan, jotta kortti piirtyy uudelleen: Compose ohittaa käyttämättömät parametrit.
    val active = remember(refresh) { GlucoseWidget.isActive(context) }

    // Kotinäyttö ilmoittaa onnistuneesta lisäyksestä tällä broadcastilla.
    // Ilman sitä näkymä ei päivittyisi, koska lisäysdialogi ei aina pysäytä aktiviteettia.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = onChanged()
        }
        context.registerReceiver(receiver, IntentFilter(ACTION_WIDGET_PINNED), Context.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    Card {
        CardTitle("Widget")
        if (active) {
            AddedText("Widget on lisätty kotinäytölle")
            DimText("Lukema näkyy widgetissä, eikä ilmoituksia näytetä.")
        } else {
            DimText("Widget näyttää uusimman lukeman kotinäytöllä. Kun widget on näytöllä, ilmoituksia ei näytetä.")
        }
        if (!active && manager.isRequestPinAppWidgetSupported) {
            OutlinedButton(onClick = {
                val callback = PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(ACTION_WIDGET_PINNED).setPackage(context.packageName),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                manager.requestPinAppWidget(ComponentName(context, GlucoseWidget::class.java), null, callback)
            }) { Text("Lisää widget") }
        }
        HorizontalDivider()
        var rangeColor by remember { mutableStateOf(context.app.settings.widgetRangeColor) }
        SwitchRow("Arvon väritys", rangeColor, detail = "Tuore arvo vihreänä 4,0–9,9, oranssina 10,0–15,0 ja punaisena alle 4,0 tai yli 15,0") {
            rangeColor = it
            context.app.settings.widgetRangeColor = it
            GlucoseWidget.refresh(context)
        }
    }
}

@Composable
private fun TileCard(refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val added = remember(refresh) { GlucoseTile.isAdded(context) }
    var notAdded by remember { mutableStateOf(false) }
    Card {
        CardTitle("Pika-asetusruutu")
        if (added) {
            AddedText("Ruutu on lisätty pika-asetuksiin")
            DimText("Ruutu näyttää uusimman lukeman, ja napautus hakee uuden. Ilmoitukset tulevat edelleen.")
        } else {
            DimText("Pika-asetusruutu näyttää uusimman lukeman ilmoituspaneelissa, ja napautus hakee uuden. Ruutu ei korvaa ilmoituksia.")
        }
        if (!added) {
            OutlinedButton(onClick = {
                context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(context, GlucoseTile::class.java),
                    "Verensokeri",
                    Icon.createWithResource(context, R.drawable.ic_stat_glucose),
                    context.mainExecutor,
                ) { result ->
                    // onTileAdded voi tulla vasta tuloksen jälkeen, joten tila merkitään tässä.
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                    ) {
                        context.app.settings.tileAdded = true
                        notAdded = false
                    } else {
                        notAdded = true
                    }
                    onChanged()
                }
            }) { Text("Lisää pika-asetusruutu") }
            if (notAdded) DimText("Ruutua ei lisätty.")
        }
    }
}

/** Vihreä vahvistusrivi lisätylle widgetille tai ruudulle. */
@Composable
private fun AddedText(text: String) {
    Text("✓ $text", color = Palette.Success, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun QuietAndLockCard() {
    val s = LocalContext.current.app.settings
    var quietEnabled by remember { mutableStateOf(s.quietEnabled) }
    var start by remember { mutableStateOf(QuietHours.format(s.quietHours.start)) }
    var end by remember { mutableStateOf(QuietHours.format(s.quietHours.end)) }
    var showOnLock by remember { mutableStateOf(s.showOnLockScreen) }
    var message by remember { mutableStateOf<String?>(null) }

    Card {
        CardTitle("Näkyvyys")
        SwitchRow("Näytä arvo lukitusnäytöllä", showOnLock) {
            showOnLock = it
            s.showOnLockScreen = it
        }
        HorizontalDivider()
        SwitchRow("Hiljainen aika", quietEnabled, detail = "Ei ilmoituksia annettuna aikana") {
            quietEnabled = it
            s.quietEnabled = it
        }
        if (quietEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    label = { Text("Alkaa") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    label = { Text("Päättyy") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedButton(onClick = {
                val a = QuietHours.parseTime(start)
                val b = QuietHours.parseTime(end)
                message = if (a != null && b != null) {
                    s.quietHours = QuietHours(a, b)
                    "Ei ilmoituksia klo ${QuietHours.format(a)}–${QuietHours.format(b)}"
                } else {
                    "Anna ajat muodossa 22.00"
                }
            }) { Text("Tallenna ajat") }
            message?.let { DimText(it) }
        }
    }
}
