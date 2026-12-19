package com.liliplayer.tv.ui.navigation

import com.liliplayer.tv.ui.i18n.I18n

import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.i18n.Text
import androidx.tv.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import android.app.Activity
import android.view.KeyEvent
import androidx.compose.ui.platform.LocalContext
import com.liliplayer.tv.ui.components.showConfirm
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import com.liliplayer.tv.ui.home.HomeScreen
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liliplayer.tv.ui.browse.BrowseScreen
import com.liliplayer.tv.ui.browse.CollectionScreen
import com.liliplayer.tv.ui.browse.SearchScreen
import com.liliplayer.tv.ui.components.Message
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.detail.DetailScreen
import com.liliplayer.tv.ui.live.LiveScreen
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.onboarding.CloudOnboarding
import com.liliplayer.tv.ui.settings.SettingsScreen
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.update.UpdateState
import com.liliplayer.tv.ui.theme.LiLiDimens

@Composable
fun AppShell(model: MainViewModel = viewModel()) {
    val stateHolder = rememberSaveableStateHolder()
    val activity = LocalContext.current as Activity
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var railFocused by remember { mutableStateOf(false) }
    val railRequesters = remember { Section.entries.associateWith { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    // Menüden bir bölüme basılınca menü küçülsün: odak içeriğe geçer (ekranın kendi odağı varsa ona dokunulmaz).
    var focusContentTick by remember { mutableStateOf(0) }
    val railStillFocused by rememberUpdatedState(railFocused)
    LaunchedEffect(focusContentTick) {
        if (focusContentTick == 0) return@LaunchedEffect
        repeat(4) { withFrameNanos { } }
        if (railStillFocused) runCatching { contentFocus.requestFocus() }
    }
    // Açılışta sessiz güncelleme denetimi; yeni sürüm varsa (her sürüm için bir kez) sorulur.
    val updateState by model.updater.state.collectAsState()
    var promptedVersion by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(Unit) { model.updater.checkAtStartup() }
    val available = updateState as? UpdateState.Available
    LaunchedEffect(available?.info?.versionCode) {
        val info = available?.info ?: return@LaunchedEffect
        if (promptedVersion != info.versionCode) {
            promptedVersion = info.versionCode
            showConfirm(activity, "Yeni sürüm ${info.versionName} var. Şimdi güncellensin mi?", "Güncelle") {
                model.updater.downloadAndInstall()
            }
        }
    }
    // İlk liste geldiğinde (açılış ekranından) ana sayfaya geç.
    var hadProfile by remember { mutableStateOf(model.active != null) }
    LaunchedEffect(model.active != null) {
        if (model.active != null && !hadProfile) section = Section.HOME
        hadProfile = model.active != null
    }

    fun focusRail() {
        railRequesters.getValue(section).requestFocus()
    }

    fun goHome() {
        model.detail = null
        model.clearSearch()
        section = Section.HOME
        railRequesters.getValue(Section.HOME).requestFocus()
    }

    fun confirmExit() {
        showConfirm(activity, "LiLiPlayer'dan çıkılsın mı?", "Çıkış") { activity.finishAffinity() }
    }

    // Geri: diğer bölümlerde içerik -> menü -> Ana Sayfa. Ana Sayfa'da 2 sn içinde iki kez Geri = doğrudan çıkış.
    var lastHomeBack by remember { mutableStateOf(0L) }
    BackHandler {
        when {
            section != Section.HOME && !railFocused -> focusRail()
            section != Section.HOME -> goHome()
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastHomeBack < 2_000) {
                    activity.finishAffinity()
                } else {
                    lastHomeBack = now
                    android.widget.Toast.makeText(activity, I18n.tr("Çıkmak için tekrar Geri'ye basın"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LiLiColors.Background)
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.keyCode != KeyEvent.KEYCODE_MENU) return@onPreviewKeyEvent false
                if (native.action == KeyEvent.ACTION_UP) {
                    if (railFocused) contentFocus.requestFocus() else focusRail()
                }
                true
            },
    ) {
        key(section, model.active?.id) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = LiLiDimens.RailCollapsed)
                    .focusRequester(contentFocus)
                    .focusGroup(),
            ) {
                val detail = model.detail
                if (detail != null) {
                    DetailScreen(model, detail)
                } else {
                    stateHolder.SaveableStateProvider("${section.name}-${model.active?.id}") {
                        SectionContent(model, section, onFocusRail = ::focusRail, onSettings = {
                            section = Section.SETTINGS
                            railRequesters.getValue(Section.SETTINGS).requestFocus()
                        })
                    }
                }
            }
        }
        // Yeni sürüm varsa (veya iniyorsa) sağ üstte her ekranda görünen düğme.
        val updating = updateState as? UpdateState.Downloading
        if (available != null || updating != null) {
            FocusableSurface(
                onClick = { if (available != null) model.updater.downloadAndInstall() },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = LiLiDimens.SafeVertical, end = 24.dp),
                shape = RoundedCornerShape(24.dp),
                containerColor = LiLiColors.Purple,
                focusedScale = 1.05f,
            ) {
                Text(
                    if (available != null) "Güncelleme mevcut: ${available.info.versionName}  •  Güncelle"
                    else "İndiriliyor… %${updating?.percent ?: 0}",
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
        NavigationRail(
            selected = section,
            expanded = railFocused,
            requesters = railRequesters,
            contentFocus = contentFocus,
            onSelect = {
                model.detail = null
                model.lastOpened = null
                model.clearSearch()
                section = it
                model.railEntry++
                focusContentTick++
            },
            onFocusChange = { railFocused = it },
            onExit = ::confirmExit,
            modifier = Modifier.align(Alignment.CenterStart),
        )
    }
}

@Composable
private fun SectionContent(
    model: MainViewModel,
    section: Section,
    onFocusRail: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val needsCatalog = section != Section.SETTINGS && section != Section.FAVORITES && section != Section.RECENT
    val error = model.error
    when {
        section == Section.SETTINGS -> SettingsScreen(model)
        !model.profilesLoaded -> Message("Yükleniyor…")
        model.active == null -> CloudOnboarding(model)
        needsCatalog && model.loading -> Message("İçerik yükleniyor…")
        needsCatalog && error != null -> Message(error) {
            TextButton("Tekrar Dene", model::reload)
            TextButton("Ayarlar", onSettings)
        }
        else -> when (section) {
            Section.HOME -> HomeScreen(model)
            Section.LIVE -> LiveScreen(model)
            Section.MOVIES -> BrowseScreen(model, "movies", model.catalog.movies)
            Section.SERIES -> BrowseScreen(model, "series", model.catalog.series)
            Section.FAVORITES -> CollectionScreen(model, "Favoriler", model.favorites)
            Section.RECENT -> CollectionScreen(model, "Son İzlenenler", model.history, onClear = {
                showConfirm(context, "İzleme geçmişi silinsin mi?", "Temizle") {
                    onFocusRail()
                    model.clearHistory()
                }
            })
            Section.SEARCH -> SearchScreen(model)
            Section.SETTINGS -> Unit
        }
    }
}
