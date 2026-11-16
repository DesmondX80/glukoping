package fi.glukoping.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fi.glukoping.Permissions
import fi.glukoping.R

@Composable
fun PermissionsScreen(refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    // Luvat luetaan järjestelmästä aina refreshin muuttuessa (näkymään palattaessa).
    val notifications = remember(refresh) { Permissions.notificationsGranted(context) }
    val exactAlarms = remember(refresh) { Permissions.exactAlarmsAllowed(context) }
    val battery = remember(refresh) { Permissions.ignoringBatteryOptimizations(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.startActivity(Permissions.notificationSettings(context))
        onChanged()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Luvat", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Card {
            PermissionRow(
                "Ilmoitukset",
                "Ilman tätä ilmoitusta ei näy.",
                notifications,
            ) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            HorizontalDivider()
            PermissionRow(
                "Tarkat hälytykset",
                "Ilmoitus tulee täsmälleen ilmoitusaikana.",
                exactAlarms,
            ) { context.startActivity(Permissions.exactAlarmSettings(context)) }
            HorizontalDivider()
            PermissionRow(
                "Akun optimoinnin ohitus",
                "Suositeltava: osa valmistajista viivästyttää taustahälytyksiä.",
                battery,
            ) { context.startActivity(Permissions.batteryOptimizationRequest(context)) }
        }
    }
}

@Composable
private fun PermissionRow(label: String, why: String, granted: Boolean, request: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 16.sp)
            Text(why, color = Palette.TextDim, fontSize = 13.sp)
            Text(
                if (granted) "Kunnossa" else "Puuttuu",
                color = if (granted) Palette.Success else Palette.Error,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (granted) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = Palette.Success,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Button(onClick = request) { Text("Myönnä") }
        }
    }
}
