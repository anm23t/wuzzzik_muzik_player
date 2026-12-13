package org.muzzzlo.player.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.NonStopBans
import java.time.Clock
import javax.inject.Inject

/** [NonStopBans] over the `non_stop_banned_at` column of `track` (task 2.9.6). */
internal class DefaultNonStopBans
    @Inject
    constructor(
        private val dao: LibraryDao,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
    ) : NonStopBans {
        override fun observeBannedIds(): Flow<List<Long>> = dao.observeNonStopBannedIds().flowOn(dispatchers.io)

        override suspend fun ban(trackId: Long) =
            withContext(dispatchers.io) { dao.setNonStopBan(trackId, clock.millis()) }

        override suspend fun unban(trackId: Long) = withContext(dispatchers.io) { dao.setNonStopBan(trackId, null) }
    }
