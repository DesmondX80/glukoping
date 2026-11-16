package fi.libre3ping.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import fi.libre3ping.Format
import fi.libre3ping.GlucoseTile
import fi.libre3ping.GlucoseWidget
import fi.libre3ping.HourlyScheduler
import fi.libre3ping.app
import fi.libre3ping.llu.LluException
import java.time.Instant
import java.time.ZoneId

/** Kojelaudan kortti: pyöristetty tumma pinta. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Palette.Surface,
        contentColor = Palette.Text,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun DimText(text: String, color: Color = Palette.TextDim) {
    Text(text, color = color, fontSize = 14.sp, lineHeight = 20.sp)
}

/** Koko rivi on kytkin, joten kosketusalue on riittävän iso. */
@Composable
fun SwitchRow(label: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp)
            detail?.let { Text(it, color = Palette.TextDim, fontSize = 13.sp) }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Dialogi muulle ilmoitusvälille. */
@Composable
fun IntervalDialog(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val parsed = HourlyScheduler.parseInterval(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ilmoitusväli") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Minuutteina") },
                    singleLine = true,
                    isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                DimText(
                    "Kokonaisluku ${HourlyScheduler.MIN_INTERVAL_MINUTES}–${HourlyScheduler.MAX_INTERVAL_MINUTES}. " +
                        "Ajat lasketaan keskiyöstä.",
                )
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onSave) }) { Text("Tallenna") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Peruuta") } },
        containerColor = Palette.Surface,
    )
}

/** Tallentaa ilmoitusvälin ja ajastaa seuraavan hälytyksen sen mukaan. */
fun setInterval(context: Context, minutes: Int) {
    context.app.settings.intervalMinutes = minutes
    HourlyScheduler.schedule(context)
}

/** Päivämäärä ja kellonaika tilariveille, esim. "15.11. klo 21.00". */
fun formatAt(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (ms == 0L) return "–"
    val i = Instant.ofEpochMilli(ms)
    val d = i.atZone(zone).toLocalDate()
    return "${d.dayOfMonth}.${d.monthValue}. klo ${Format.time(i, zone)}"
}

/**
 * Yhteystesti tallennetuilla tunnuksilla. Käyttäjän oma yritys purkaa eston;
 * väärät tunnukset ja ehdot asettavat sen uudelleen. Palauttaa tekstin näytettäväksi.
 */
suspend fun runConnectionTest(context: Context): String {
    val app = context.app
    val email = app.credentials.email
    val password = app.credentials.password
    if (email.isNullOrEmpty() || password.isNullOrEmpty()) return "Syötä tunnukset Asetukset-välilehdellä"
    app.settings.blockReason = null
    return try {
        val r = app.llu.fetchLatest(email, password)
        if (GlucoseWidget.isActive(context)) {
            GlucoseWidget.showReading(context, r)
        } else if (GlucoseTile.isAdded(context)) {
            app.credentials.lastReading = r
            app.settings.widgetError = null
        }
        GlucoseTile.update(context)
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
        e.message.orEmpty()
    } catch (e: Exception) {
        "Odottamaton virhe: ${e::class.simpleName}"
    }
}
