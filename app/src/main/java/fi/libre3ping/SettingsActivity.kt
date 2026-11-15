package fi.libre3ping

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fi.libre3ping.llu.LluException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class SettingsActivity : ComponentActivity() {
    /** Kasvaa, kun näkymään palataan, jotta lupien ja tilan näyttö päivittyy. */
    private val resumeCount = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier(this).ensureChannel()
        HourlyScheduler.schedule(this)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsScreen(resumeCount.intValue)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeCount.intValue++
    }
}

@Composable
private fun SettingsScreen(refresh: Int) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf(app.credentials.email.orEmpty()) }
    var password by remember { mutableStateOf(app.credentials.password.orEmpty()) }
    var apiVersion by remember { mutableStateOf(app.settings.apiVersion) }
    var enabled by remember { mutableStateOf(app.settings.enabled) }
    var interval by remember { mutableStateOf(app.settings.intervalMinutes.toString()) }
    var intervalMessage by remember { mutableStateOf<String?>(null) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var localRefresh by remember { mutableIntStateOf(0) }

    fun save() {
        val changed = email.trim() != app.credentials.email || password != app.credentials.password
        app.credentials.setCredentials(email.trim(), password)
        if (changed) app.settings.blockReason = null
        app.settings.apiVersion = apiVersion
    }

    Column(
        modifier = Modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Libre 3 -tuntipingi", style = MaterialTheme.typography.headlineSmall)

        Text("LibreLinkUp-tunnukset", style = MaterialTheme.typography.titleMedium)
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
            OutlinedButton(onClick = { save(); testResult = "Tallennettu" }) { Text("Tallenna") }
            Button(
                enabled = !testing && email.isNotBlank() && password.isNotEmpty(),
                onClick = {
                    save()
                    // Yhteystesti on käyttäjän oma yritys, joten se purkaa eston.
                    app.settings.blockReason = null
                    testing = true
                    testResult = "Haetaan…"
                    scope.launch {
                        testResult = try {
                            val r = app.llu.fetchLatest(email.trim(), password)
                            if (GlucoseWidget.isActive(context)) GlucoseWidget.showReading(context, r)
                            val arrow = Format.trendArrow(r.trendArrow)?.let { " $it" }.orEmpty()
                            "${Format.mmol(r.mmol)} mmol/l$arrow\nMitattu " +
                                "${Format.time(r.measuredAt, ZoneId.systemDefault())} · " +
                                Format.age(r.measuredAt, Instant.now())
                        } catch (e: LluException.Parse) {
                            // Vain avaimet ja tyypit, ei arvoja eikä tunnuksia.
                            "${e.message}\n\nVastauksen rakenne:\n${e.structure}"
                        } catch (e: LluException) {
                            if (e is LluException.InvalidCredentials || e is LluException.StepRequired) {
                                app.settings.blockReason = e.message
                            }
                            e.message
                        } catch (e: Exception) {
                            "Odottamaton virhe: ${e::class.simpleName}"
                        } finally {
                            testing = false
                            localRefresh++
                        }
                    }
                },
            ) { Text("Testaa yhteys") }
        }
        testResult?.let {
            SelectionContainer { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Tuntipingi", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    app.settings.enabled = it
                    HourlyScheduler.schedule(context)
                    localRefresh++
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = interval,
                onValueChange = { interval = it },
                label = { Text("Ilmoitusväli (min)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = {
                val minutes = HourlyScheduler.parseInterval(interval)
                intervalMessage = if (minutes != null) {
                    app.settings.intervalMinutes = minutes
                    HourlyScheduler.schedule(context)
                    localRefresh++
                    "Ilmoitus $minutes min välein"
                } else {
                    "Anna kokonaisluku ${HourlyScheduler.MIN_INTERVAL_MINUTES}–${HourlyScheduler.MAX_INTERVAL_MINUTES}"
                }
            }) { Text("Tallenna") }
        }
        intervalMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        key(refresh, localRefresh) { StatusSection(context) }

        HorizontalDivider()
        key(refresh) { PermissionsSection(context) }

        HorizontalDivider()
        key(refresh) { WidgetSection(context) }

        HorizontalDivider()
        DisplaySection(context)

        HorizontalDivider()
        Text("Lisäasetukset", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = apiVersion,
            onValueChange = { apiVersion = it },
            label = { Text("API-versio") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { app.settings.apiVersion = apiVersion; testResult = "Tallennettu" }) {
            Text("Tallenna API-versio")
        }
    }
}

@Composable
private fun WidgetSection(context: Context) {
    val manager = context.getSystemService(AppWidgetManager::class.java)
    val active = GlucoseWidget.isActive(context)
    Text("Widget", style = MaterialTheme.typography.titleMedium)
    Text(
        if (active) {
            "Widget on näytöllä: lukema näkyy siinä, eikä ilmoituksia näytetä."
        } else {
            "Widget näyttää uusimman lukeman kotinäytöllä. Kun widget on näytöllä, ilmoituksia ei näytetä."
        },
    )
    if (!active && manager.isRequestPinAppWidgetSupported) {
        OutlinedButton(onClick = {
            manager.requestPinAppWidget(ComponentName(context, GlucoseWidget::class.java), null, null)
        }) { Text("Lisää widget") }
    }
}

@Composable
private fun DisplaySection(context: Context) {
    val s = context.app.settings
    var quietEnabled by remember { mutableStateOf(s.quietEnabled) }
    var start by remember { mutableStateOf(QuietHours.format(s.quietHours.start)) }
    var end by remember { mutableStateOf(QuietHours.format(s.quietHours.end)) }
    var showOnLock by remember { mutableStateOf(s.showOnLockScreen) }
    var message by remember { mutableStateOf<String?>(null) }

    Text("Näkyvyys", style = MaterialTheme.typography.titleMedium)
    SwitchRow("Näytä arvo lukitusnäytöllä", showOnLock) {
        showOnLock = it
        s.showOnLockScreen = it
    }
    SwitchRow("Hiljainen aika", quietEnabled) {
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
            OutlinedButton(onClick = {
                val a = QuietHours.parseTime(start)
                val b = QuietHours.parseTime(end)
                message = if (a != null && b != null) {
                    s.quietHours = QuietHours(a, b)
                    "Ei ilmoituksia klo ${QuietHours.format(a)}–${QuietHours.format(b)}"
                } else {
                    "Anna ajat muodossa 22.00"
                }
            }) { Text("Tallenna") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StatusSection(context: Context) {
    val s = context.app.settings
    val zone = ZoneId.systemDefault()
    fun at(ms: Long) = if (ms == 0L) "–" else {
        val i = Instant.ofEpochMilli(ms)
        "${i.atZone(zone).toLocalDate().let { "${it.dayOfMonth}.${it.monthValue}." }} klo ${Format.time(i, zone)}"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Viimeisin haku: ${at(s.lastFetchAt)}")
        Text("Tulos: ${s.lastResult ?: "–"}")
        Text("Seuraava hälytys: ${if (s.enabled) at(s.nextAlarmAt) else "pingi pois"}")
        s.blockReason?.let {
            Text(
                "Haku pysäytetty: $it. Korjaa asia ja paina Testaa yhteys.",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun PermissionsSection(context: Context) {
    var notificationsOk by remember { mutableStateOf(Permissions.notificationsGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOk = granted
        if (!granted) context.startActivity(Permissions.notificationSettings(context))
    }
    Text("Luvat", style = MaterialTheme.typography.titleMedium)
    PermissionRow("Ilmoitukset", notificationsOk) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    PermissionRow("Tarkat hälytykset", Permissions.exactAlarmsAllowed(context)) {
        context.startActivity(Permissions.exactAlarmSettings(context))
    }
    PermissionRow("Akun optimoinnin ohitus", Permissions.ignoringBatteryOptimizations(context)) {
        context.startActivity(Permissions.batteryOptimizationRequest(context))
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, request: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            Text(
                if (granted) "Kunnossa" else "Puuttuu",
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!granted) Button(onClick = request) { Text("Myönnä") }
    }
}

