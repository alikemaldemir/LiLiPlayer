package com.liliplayer.tv.ui.navigation

import com.liliplayer.tv.ui.i18n.I18n

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.ui.theme.LiLiDimens

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NavigationRail(
    selected: Section,
    expanded: Boolean,
    requesters: Map<Section, FocusRequester>,
    contentFocus: FocusRequester,
    onSelect: (Section) -> Unit,
    onExit: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val width by animateDpAsState(
        if (expanded) LiLiDimens.RailExpanded else LiLiDimens.RailCollapsed,
        label = "railWidth",
    )
    Column(
        modifier
            .width(width)
            .fillMaxHeight()
            .background(LiLiColors.Background.copy(alpha = if (expanded) 0.97f else 1f))
            .onFocusChanged { onFocusChange(it.hasFocus) }
            // Menüye girişte her zaman seçili bölüm odaklanır.
            .focusProperties { enter = { requesters.getValue(selected) } }
            .focusGroup()
            // Telefon gibi basık ekranlarda tüm menü öğelerine ulaşılabilsin.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = LiLiDimens.SafeVertical),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Section.entries.forEach { section ->
            val isSelected = section == selected
            FocusableSurface(
                onClick = { onSelect(section) },
                containerColor = if (isSelected) LiLiColors.Purple.copy(alpha = 0.45f) else Color.Transparent,
                focusedScale = 1.04f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .focusRequester(requesters.getValue(section))
                    .focusProperties { right = contentFocus },
            ) {
                Row(
                    Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(section.icon, contentDescription = section.title, modifier = Modifier.size(22.dp))
                    if (expanded) {
                        Text(section.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
        FocusableSurface(
            onClick = onExit,
            containerColor = Color.Transparent,
            focusedScale = 1.04f,
            modifier = Modifier.fillMaxWidth().height(44.dp).focusProperties { right = contentFocus },
        ) {
            Row(
                Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = I18n.tr("Çıkış"),
                    modifier = Modifier.size(22.dp))
                if (expanded) Text("Çıkış", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}
