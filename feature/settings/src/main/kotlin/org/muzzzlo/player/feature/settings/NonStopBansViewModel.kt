package org.muzzzlo.player.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.NonStopBans
import org.muzzzlo.player.core.model.Track
import javax.inject.Inject

/**
 * The tracks kept out of non-stop (task 2.9.6), for the row and the dialog in the settings: the latest first, a
 * track can be taken back. Tracks whose files are gone are not listed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NonStopBansViewModel
    @Inject
    constructor(
        private val bans: NonStopBans,
        private val library: LibraryRepository,
    ) : ViewModel() {
        val tracks: StateFlow<List<Track>> =
            bans.observeBannedIds()
                .mapLatest { ids ->
                    val byId = library.tracksByIds(ids).associateBy { it.id }
                    ids.mapNotNull(byId::get)
                }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        /** Non-stop may suggest the track again. */
        fun onUnban(trackId: Long) {
            viewModelScope.launch { bans.unban(trackId) }
        }
    }
