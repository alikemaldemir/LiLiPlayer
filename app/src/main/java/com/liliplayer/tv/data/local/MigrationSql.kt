package com.liliplayer.tv.data.local

/**
 * Sürüm 1 -> 2: dizi geçmişi artık dizi kimliğine göre tek kayıt tutar.
 * Eski bölüm kayıtları, dizinin son izlenen bölümüne dönüştürülür; favoriler ve diğer kayıtlar korunur.
 */
val MIGRATION_1_2_SQL: List<String> = listOf(
    """ALTER TABLE library ADD COLUMN episodeId TEXT NOT NULL DEFAULT ''""",
    """ALTER TABLE library ADD COLUMN completed INTEGER NOT NULL DEFAULT 0""",
    """UPDATE library SET
  episodeId = (SELECT e.itemId FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1),
  season = (SELECT e.season FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1),
  episode = (SELECT e.episode FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1),
  position = (SELECT e.position FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1),
  duration = (SELECT e.duration FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1),
  watchedAt = (SELECT e.watchedAt FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId ORDER BY e.watchedAt DESC, e.itemId LIMIT 1)
WHERE type = 'SERIES' AND EXISTS (SELECT 1 FROM library e WHERE e.profileId = library.profileId AND e.type = 'EPISODE' AND e.remoteId = library.itemId)""",
    """INSERT OR IGNORE INTO library (profileId, itemId, title, type, poster, url, year, genre, description, epgId, remoteId, season, episode, favorite, watchedAt, position, duration, episodeId, completed)
SELECT e.profileId, e.remoteId, e.title, 'SERIES', e.poster, '', '', '', '', '', substr(e.remoteId, 8), e.season, e.episode, 0, e.watchedAt, e.position, e.duration, e.itemId, 0
FROM library e
WHERE e.type = 'EPISODE' AND e.remoteId LIKE 'series:%'
AND e.itemId = (SELECT x.itemId FROM library x WHERE x.profileId = e.profileId AND x.type = 'EPISODE' AND x.remoteId = e.remoteId ORDER BY x.watchedAt DESC, x.itemId LIMIT 1)""",
    """DELETE FROM library WHERE type = 'EPISODE'""",
)

/**
 * Sürüm 2 -> 3: profillere bulut alanları eklenir (LiLiPlayer Cloud).
 * Mevcut profiller yerel kalır (cloudId boş); hiçbir veri değişmez.
 */
val MIGRATION_2_3_SQL: List<String> = listOf(
    """ALTER TABLE profiles ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''""",
    """ALTER TABLE profiles ADD COLUMN cloudRevision INTEGER NOT NULL DEFAULT 0""",
)
