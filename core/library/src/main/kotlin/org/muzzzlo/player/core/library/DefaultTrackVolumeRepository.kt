package org.muzzzlo.player.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.TrackVolume
import org.muzzzlo.player.core.model.TrackVolumeRepository
import javax.inject.Inject

/** [TrackVolumeRepository] over the `volume_offset_tenths` column of `track` (task 2.9.4). */
internal class DefaultTrackVolumeRepository
    @Inject
    constructor(
        private val dao: LibraryDao,
        private val dispatchers: DispatcherProvider,
    ) : TrackVolumeRepository {
        override fun observeOffsets(): Flow<Map<Long, Int>> =
            dao.observeVolumeOffsets()
                .map { rows -> rows.associate { it.id to TrackVolume.clamp(it.volumeOffsetTenths) } }
                .flowOn(dispatchers.io)

        override suspend fun setOffset(
            trackId: Long,
            tenths: Int,
        ) = withContext(dispatchers.io) { dao.setVolumeOffset(trackId, TrackVolume.clamp(tenths)) }
    }
