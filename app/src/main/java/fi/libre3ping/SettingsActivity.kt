package fi.libre3ping

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier(this).ensureChannel()
        HourlyScheduler.schedule(this)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsScreen()
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf(app.credentials.email.orEmpty()) }
    var password by remember { mutableStateOf(app.credentials.password.orEmpty()) }
    var apiVersion by remember { mutableStateOf(app.settings.apiVersion) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    fun save() {
        app.credentials.setCredentials(email.trim(), password)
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
                    testing = true
                    testResult = "Haetaan…"
                    scope.launch {
                        testResult = try {
                            val r = app.llu.fetchLatest(email.trim(), password)
                            val arrow = Format.trendArrow(r.trendArrow)?.let { " $it" }.orEmpty()
                            "${Format.mmol(r.mmol)} mmol/l$arrow\nMitattu " +
                                "${Format.time(r.measuredAt, ZoneId.systemDefault())} · " +
                                Format.age(r.measuredAt, Instant.now())
                        } catch (e: LluException.Parse) {
                            // Vain avaimet ja tyypit, ei arvoja eikä tunnuksia.
                            "${e.message}\n\nVastauksen rakenne:\n${e.structure}"
                        } catch (e: LluException) {
                            e.message
                        } catch (e: Exception) {
                            "Odottamaton virhe: ${e::class.simpleName}"
                        } finally {
                            testing = false
                        }
                    }
                },
            ) { Text("Testaa yhteys") }
        }
        testResult?.let {
            SelectionContainer { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }

        HorizontalDivider()
        Text("Lisäasetukset", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = apiVersion,
            onValueChange = { apiVersion = it },
            label = { Text("API-versio") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
