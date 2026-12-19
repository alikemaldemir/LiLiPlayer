package com.liliplayer.tv.cloud

/** LiLiPlayer Cloud adresleri. Herkese açık adreslerdir; gizli değer içermez. */
object CloudConfig {
    const val API_URL = "https://liliplayer-api.alikemaldemir0.workers.dev"
    const val PANEL_URL = "https://liliplayer-panel.alikemaldemir0.workers.dev/yukle"

    /** Bağlı cihaz, atanmış profilde değişiklik olup olmadığını bu aralıkla sorar (ücretsiz kota için seyrek tutulur). */
    const val SYNC_INTERVAL_MS = 10 * 60 * 1000L
}
