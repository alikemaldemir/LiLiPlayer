package com.liliplayer.tv.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector

enum class Section(val title: String, val icon: ImageVector) {
    HOME("Ana Sayfa", Icons.Filled.Home),
    LIVE("Canlı TV", Icons.Filled.PlayArrow),
    MOVIES("Filmler", Icons.Filled.Star),
    SERIES("Diziler", Icons.AutoMirrored.Filled.List),
    FAVORITES("Favoriler", Icons.Filled.Favorite),
    RECENT("Son İzlenenler", Icons.Filled.Refresh),
    SEARCH("Arama", Icons.Filled.Search),
    SETTINGS("Ayarlar", Icons.Filled.Settings),
}
