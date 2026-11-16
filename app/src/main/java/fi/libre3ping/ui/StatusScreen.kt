package fi.libre3ping.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fi.libre3ping.Format
import fi.libre3ping.GlucoseWidget
import fi.libre3ping.HourlyScheduler
import fi.libre3ping.Permissions
import fi.libre3ping.QuietHours
import fi.libre3ping.R
import fi.libre3ping.app
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

private val QUICK_INTERVALS = listOf(15, 30, 60)

@Composable
fun StatusScreen(refresh: Int, onChanged: () -> Unit, openTab: (Tab) -> Unit) {
    val context = LocalContext.current
    val s = context.app.settings
    val scope = rememberCoroutineScope()
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }

    // Kun refresh muuttuu, näkymä koostetaan uudelleen ja asetukset luetaan uudelleen.
    val enabled = s.enabled
    val interval = s.intervalMinutes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Libre3 Ping", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            PingPill(enabled) {
                s.enabled = it
                HourlyScheduler.schedule(context)
                onChanged()
            }
        }

        s.blockReason?.let {
            Surface(color = Palette.ErrorContainer, shape = RoundedCornerShape(16.dp)) {
                Text(
                    "Haku pysäytetty: $it. Korjaa asia ja paina Testaa yhteys.",
                    color = Palette.Error,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        if (s.missedSlotAt > 0) {
            MissedSlotWarning(
                at = Instant.ofEpochMilli(s.missedSlotAt),
                count = s.missedCount,
                openPermissions = { openTab(Tab.Permissions) },
                onDismiss = {
                    s.clearMissed()
                    onChanged()
                },
            )
        }

        Card {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                NextAlarmRing(context, enabled, interval, refresh)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                QUICK_INTERVALS.forEach { minutes ->
                    IntervalChip("$minutes min", selected = interval == minutes) {
                        setInterval(context, minutes)
                        onChanged()
                    }
                }
                val custom = interval !in QUICK_INTERVALS
                IntervalChip(
                    label = if (custom) "$interval min" else "Muu",
                    selected = custom,
                    icon = if (custom) null else R.drawable.ic_add,
                ) { showIntervalDialog = true }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val ok = s.lastResult == "Onnistui"
            Tile(
                label = "Viimeisin haku",
                value = if (s.lastFetchAt == 0L) "–" else Format.time(Instant.ofEpochMilli(s.lastFetchAt), ZoneId.systemDefault()),
                detail = s.lastResult ?: "Ei vielä hakua",
                detailColor = if (ok) Palette.Success else if (s.lastResult == null) Palette.TextDim else Palette.Error,
                modifier = Modifier.weight(1f),
            )
            val granted = listOf(
                Permissions.notificationsGranted(context),
                Permissions.exactAlarmsAllowed(context),
                Permissions.ignoringBatteryOptimizations(context),
            ).count { it }
            Tile(
                label = "Luvat",
                value = "$granted / 3",
                detail = if (granted == 3) "Kunnossa" else "Puuttuu ${3 - granted}",
                detailColor = if (granted == 3) Palette.Success else Palette.Error,
                modifier = Modifier.weight(1f),
                onClick = { openTab(Tab.Permissions) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val widget = GlucoseWidget.isActive(context)
            Tile(
                label = "Widget",
                value = if (widget) "Kyllä" else "Ei",
                detail = if (widget) "Ilmoitukset pois" else "Ilmoitukset käytössä",
                modifier = Modifier.weight(1f),
                onClick = { openTab(Tab.Settings) },
            )
            val q = s.quietHours
            Tile(
                label = "Hiljainen aika",
                value = "${QuietHours.format(q.start)}–${QuietHours.format(q.end)}",
                detail = if (s.quietEnabled) "Päällä" else "Pois päältä",
                modifier = Modifier.weight(1f),
                onClick = { openTab(Tab.Settings) },
            )
        }

        testResult?.let {
            Card { SelectionContainer { Text(it, fontSize = 16.sp, lineHeight = 22.sp) } }
        }

        OutlinedButton(
            enabled = !testing,
            onClick = {
                testing = true
                testResult = "Haetaan…"
                scope.launch {
                    testResult = runConnectionTest(context)
                    testing = false
                    onChanged()
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.Surface, contentColor = Palette.Text),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Testaa yhteys", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showIntervalDialog) {
        IntervalDialog(
            current = interval,
            onDismiss = { showIntervalDialog = false },
            onSave = {
                setInterval(context, it)
                showIntervalDialog = false
                onChanged()
            },
        )
    }
}

/** Ilmoitusaika jäi väliin, koska hälytys ei lauennut. Ketju on jo palautettu. */
@Composable
private fun MissedSlotWarning(at: Instant, count: Int, openPermissions: () -> Unit, onDismiss: () -> Unit) {
    val time = Format.time(at, ZoneId.systemDefault())
    val text = if (count > 1) {
        "$count ilmoitusta jäi väliin, viimeksi klo $time."
    } else {
        "Ilmoitus klo $time jäi väliin."
    }
    Surface(color = Palette.ErrorContainer, shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "$text Ajastus on palautettu. Jos tämä toistuu, tarkista luvat ja puhelimen akunsäästö.",
                color = Palette.Error,
                fontSize = 14.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = openPermissions) { Text("Luvat", color = Palette.Error) }
                TextButton(onClick = onDismiss) { Text("Kuittaa", color = Palette.Error, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun PingPill(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val fg = if (enabled) Palette.Success else Palette.TextDim
    Surface(
        checked = enabled,
        onCheckedChange = onToggle,
        color = if (enabled) Palette.SuccessContainer else Palette.Surface,
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "Pingi ${if (enabled) "päällä" else "pois"}" },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Canvas(Modifier.size(8.dp)) { drawCircle(fg) }
            Text(if (enabled) "Päällä" else "Pois", color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NextAlarmRing(context: Context, enabled: Boolean, intervalMinutes: Int, refresh: Int) {
    val s = context.app.settings
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(refresh) {
        while (true) {
            now = Instant.now()
            delay(15_000)
        }
    }
    val nextAt = s.nextAlarmAt
    val active = enabled && nextAt > 0
    val progress = if (active) {
        NextAlarmProgress.of(now, Instant.ofEpochMilli(nextAt), s.interval)
    } else {
        null
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(220.dp)) {
        Canvas(Modifier.size(220.dp)) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(Palette.Track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            progress?.let {
                drawArc(
                    Palette.Accent,
                    -90f,
                    360f * it.elapsedFraction,
                    false,
                    topLeft,
                    arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                progress != null -> {
                    Text("Seuraava ilmoitus", color = Palette.TextDim, fontSize = 13.sp)
                    Text(
                        Format.time(Instant.ofEpochMilli(nextAt), ZoneId.systemDefault()),
                        fontSize = 52.sp,
                        lineHeight = 56.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("${progress.minutesLeft} min", color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                !enabled -> {
                    Text("Pingi pois", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    Text("Ei ilmoituksia", color = Palette.TextDim, fontSize = 13.sp)
                }
                else -> {
                    Text("Ei ajastettu", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    Text("Tarkista luvat", color = Palette.Error, fontSize = 13.sp)
                }
            }
            Text("$intervalMinutes min välein", color = Palette.TextDim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun IntervalChip(label: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
        leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(16.dp)) } },
        shape = RoundedCornerShape(20.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Palette.Accent,
            selectedLabelColor = Palette.OnAccent,
            labelColor = Palette.Text,
            iconColor = Palette.Text,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Palette.Outline,
            selectedBorderColor = Color.Transparent,
        ),
        modifier = Modifier.height(40.dp),
    )
}

@Composable
private fun Tile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    detailColor: Color = Palette.TextDim,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Palette.TextDim, fontSize = 12.sp)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(detail, color = detailColor, fontSize = 13.sp, maxLines = 2)
        }
    }
    val shape = RoundedCornerShape(18.dp)
    if (onClick != null) {
        Surface(onClick = onClick, color = Palette.Surface, contentColor = Palette.Text, shape = shape, modifier = modifier, content = content)
    } else {
        Surface(color = Palette.Surface, contentColor = Palette.Text, shape = shape, modifier = modifier, content = content)
    }
}
