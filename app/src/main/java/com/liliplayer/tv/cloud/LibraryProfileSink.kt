package com.liliplayer.tv.cloud

import com.liliplayer.tv.data.local.LibraryStore
import com.liliplayer.tv.domain.ProfileType

/** Buluttan gelen profili Room'daki yerel profillere yazar. */
class LibraryProfileSink(private val library: LibraryStore) : ProfileSink {
    override suspend fun current(): LocalCloudProfile? =
        library.cloudProfile()?.let { LocalCloudProfile(it.id, it.cloudId, it.cloudRevision) }

    override suspend fun install(profile: CloudProfile): Long = library.installCloudProfile(
        cloudId = profile.profileId,
        revision = profile.revision,
        name = profile.name,
        type = if (profile.type == "m3u") ProfileType.M3U else ProfileType.XTREAM,
        url = profile.url,
        username = if (profile.type == "m3u") "" else profile.username,
        password = if (profile.type == "m3u") "" else profile.password,
    )

    override suspend fun remove() {
        library.removeCloudProfile()
    }

    override suspend fun detach() {
        library.detachCloudProfile()
    }
}
