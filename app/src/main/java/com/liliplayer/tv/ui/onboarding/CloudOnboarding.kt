package com.liliplayer.tv.ui.onboarding

import com.liliplayer.tv.ui.i18n.I18n

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.cloud.CloudConfig
import com.liliplayer.tv.cloud.CloudState
import com.liliplayer.tv.cloud.formatNumber
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.theme.LiLiColors
import kotlinx.coroutines.delay

/** Bu süre boyunca (profil gelene kadar) sık sık sorulur; sonra normal 10 dakikalık eşitlemeye düşer. */
private const val FAST_POLL_MS = 8_000L
private const val FAST_POLL_COUNT = 110 // ~15 dakika

/**
 * Hiç liste yokken açılış ekranı: cihaz numarası ve site adresi. Numara bulut kaydıyla otomatik alınır;
 * kullanıcı siteden bilgilerini girince liste gelir ve ana sayfa açılır.
 */
@Composable
fun CloudOnboarding(model: MainViewModel) {
    val context = LocalContext.current
    val state by model.cloud.state.collectAsState()
    val notice by model.cloud.notice.collectAsState()
    val focus = remember { FocusRequester() }
    RequestFocus(focus, state is CloudState.Connected)

    // Ekran açılırken bir kez kendiliğinden bağlan (numara hemen görünsün). Hata olursa "Tekrar Dene" düğmesi var;
    // sürekli yeniden denenmez (sunucuyu yormamak için).
    LaunchedEffect(Unit) {
        if (state is CloudState.Disconnected) model.cloud.connect()
    }
    // Liste gelene kadar sık eşitle.
    LaunchedEffect(state is CloudState.Connected) {
        var left = FAST_POLL_COUNT
        while (state is CloudState.Connected && left-- > 0) {
            delay(FAST_POLL_MS)
            model.cloud.sync()
        }
    }

    Column(
        Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text("LiLiPlayer'a hoş geldiniz", style = MaterialTheme.typography.headlineSmall)
        when (val s = state) {
            is CloudState.Connected -> {
                Text("Cihaz numaranız", style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted)
                Text(formatNumber(s.number), style = MaterialTheme.typography.displayMedium, color = LiLiColors.Turquoise)
                Text("1. Telefon veya bilgisayarda şu adresi açın:")
                TextButton(CloudConfig.PANEL_URL, { openUrl(context, CloudConfig.PANEL_URL) }, Modifier.focusRequester(focus))
                Text("2. Bu numarayı ve IPTV bilgilerinizi (Xtream veya M3U) girin.")
                Text("3. Liste birkaç saniye içinde buraya gelir ve ana sayfa açılır.", color = LiLiColors.Muted)
                if (!model.cloudStable) {
                    Text("Uyarı: Bu cihazda numara kalıcı üretilemedi. Uygulama silinip kurulursa numara değişir.",
                        color = LiLiColors.Turquoise)
                }
                if (notice.isNotEmpty()) Text(notice, color = LiLiColors.Turquoise)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton("Şimdi Kontrol Et", model.cloud::syncNow)
                }
            }
            CloudState.Connecting -> Text("Bağlanıyor…", color = LiLiColors.Muted)
            CloudState.Disconnected -> {
                Text(notice.ifEmpty { "Sunucuya bağlanılamadı." }, color = LiLiColors.Turquoise)
                TextButton("Tekrar Dene", model.cloud::connect, Modifier.focusRequester(focus))
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, I18n.tr("Bu cihazda tarayıcı yok. Adresi telefonunuzda veya bilgisayarınızda açın."),
            Toast.LENGTH_LONG).show()
    }
}
