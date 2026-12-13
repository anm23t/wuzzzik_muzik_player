package org.muzzzlo.player.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.ListenEventDao
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.NonStop
import org.muzzzlo.player.core.model.NonStopInput
import org.muzzzlo.player.core.model.NonStopSource
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackFactsSource
import java.time.Clock
import javax.inject.Inject

/** [NonStopSource] over the facts of the library and the counted listens (task 2.9.5). */
internal class DefaultNonStopSource
    @Inject
    constructor(
        private val facts: TrackFactsSource,
        private val listens: ListenEventDao,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
    ) : NonStopSource {
        override suspend fun pick(queue: List<Track>): List<Track> =
            withContext(dispatchers.default) {
                val library = facts.observeFacts().first()
                val counted = withContext(dispatchers.io) { listens.countedListens() }
                val input =
                    NonStopInput(
                        queue = queue,
                        facts = library,
                        listens = counted.map { mixListenOf(it, clock.zone) },
                        nowMs = clock.millis(),
                    )
                val byId = library.associateBy { it.track.id }
                NonStop.pick(input).mapNotNull { byId[it]?.track }
            }
    }
