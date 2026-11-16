package fi.libre3ping

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import fi.libre3ping.ui.Libre3Theme
import fi.libre3ping.ui.Palette
import fi.libre3ping.ui.PermissionsScreen
import fi.libre3ping.ui.SettingsScreen
import fi.libre3ping.ui.StatusScreen
import fi.libre3ping.ui.Tab

/** Sovelluksen ainoa näkymä: Tila, Asetukset ja Luvat alanavigaatiolla. */
class SettingsActivity : ComponentActivity() {
    /** Kasvaa, kun näkymään palataan, jotta lupien ja tilan näyttö päivittyy. */
    private val resumeCount = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Notifier(this).ensureChannel()
        setContent {
            Libre3Theme { MainScreen(resumeCount.intValue) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Palauttaa katkenneen ketjun ja kirjaa väliin jääneen ilmoitusajan Tila-näkymään.
        WatchdogWorker.ensure(this)
        resumeCount.intValue++
    }
}

@Composable
private fun MainScreen(resumeCount: Int) {
    var tab by rememberSaveable { mutableIntStateOf(Tab.Status.ordinal) }
    var localRefresh by rememberSaveable { mutableIntStateOf(0) }
    val refresh = resumeCount * 1000 + localRefresh
    val onChanged: () -> Unit = { localRefresh++ }

    Scaffold(
        containerColor = Palette.Background,
        bottomBar = {
            NavigationBar(containerColor = Palette.NavBar) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t.ordinal,
                        onClick = { tab = t.ordinal },
                        icon = { Icon(painterResource(t.icon), contentDescription = null) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Palette.Accent,
                            selectedTextColor = Palette.Text,
                            indicatorColor = Palette.AccentContainer,
                            unselectedIconColor = Palette.TextDim,
                            unselectedTextColor = Palette.TextDim,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (Tab.entries[tab]) {
                Tab.Status -> StatusScreen(refresh, onChanged) { tab = it.ordinal }
                Tab.Settings -> SettingsScreen(refresh, onChanged)
                Tab.Permissions -> PermissionsScreen(refresh, onChanged)
            }
        }
    }
}
