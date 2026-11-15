package fi.libre3ping.ui

import fi.libre3ping.R

/** Alanavigaation välilehdet. */
enum class Tab(val label: String, val icon: Int) {
    Status("Tila", R.drawable.ic_nav_status),
    Settings("Asetukset", R.drawable.ic_nav_settings),
    Permissions("Luvat", R.drawable.ic_nav_permissions),
}
