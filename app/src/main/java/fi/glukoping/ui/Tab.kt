package fi.glukoping.ui

import fi.glukoping.R

/** Alanavigaation välilehdet. */
enum class Tab(val label: String, val icon: Int) {
    Status("Tila", R.drawable.ic_nav_status),
    Settings("Asetukset", R.drawable.ic_nav_settings),
    Permissions("Luvat", R.drawable.ic_nav_permissions),
}
