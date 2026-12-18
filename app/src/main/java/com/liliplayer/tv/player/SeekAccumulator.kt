package com.liliplayer.tv.player

import kotlin.math.abs

/**
 * Arka arkaya ileri/geri basışlarını tek bir sarma işleminde toplar.
 * Basış sayısı -> toplam atlama: 1=30 sn, 2=45 sn, 3=60 sn, 4=80 sn, 5=100 sn, 6 ve üstü=120 sn.
 * Zamanlama (tekrar algılama aralığı) çağıran tarafta tutulur; bu sınıf yalnızca hesaplar.
 */
class SeekAccumulator {
    var direction = 0
        private set
    var count = 0
        private set
    private var base = 0L

    val pending: Boolean get() = count > 0
    val totalSeconds: Int get() = direction * secondsFor(count)

    /** Bir basışı kaydeder. Ters yöne basılırsa bekleyen sarma iptal edilir. Toplam saniyeyi döndürür. */
    fun press(dir: Int, currentPosition: Long): Int {
        require(dir == 1 || dir == -1)
        if (count == 0 || dir != direction) {
            direction = dir
            count = 0
            base = currentPosition
        }
        count++
        return totalSeconds
    }

    /** Gidilecek konum; video süresinin dışına çıkmaz. Süre bilinmiyorsa (<=0) yalnızca alt sınır uygulanır. */
    fun target(duration: Long): Long {
        val raw = base + totalSeconds * 1000L
        return if (duration > 0) raw.coerceIn(0L, duration) else raw.coerceAtLeast(0L)
    }

    fun reset() {
        count = 0
        direction = 0
    }

    companion object {
        fun secondsFor(count: Int): Int = when {
            count <= 0 -> 0
            count == 1 -> 30
            count == 2 -> 45
            count == 3 -> 60
            count == 4 -> 80
            count == 5 -> 100
            else -> 120
        }

        fun label(totalSeconds: Int): String {
            val sign = if (totalSeconds < 0) "-" else "+"
            val seconds = abs(totalSeconds)
            val text = when {
                seconds < 60 -> "$seconds sn"
                seconds % 60 == 0 -> "${seconds / 60} dk"
                else -> "${seconds / 60} dk ${seconds % 60} sn"
            }
            return "$sign$text"
        }
    }
}
