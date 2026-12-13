package org.muzzzlo.player.feature.player

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.muzzzlo.player.core.model.TrackVolume
import org.muzzzlo.player.core.model.TrackVolumeRepository

/** Track volumes kept in memory; [stored] lists every write. */
class FakeTrackVolumes : TrackVolumeRepository {
    val offsets = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val stored = mutableListOf<Pair<Long, Int>>()

    override fun observeOffsets(): Flow<Map<Long, Int>> = offsets

    override suspend fun setOffset(
        trackId: Long,
        tenths: Int,
    ) {
        val value = TrackVolume.clamp(tenths)
        stored += trackId to value
        offsets.value = (offsets.value + (trackId to value)).filterValues { it != 0 }
    }
}
