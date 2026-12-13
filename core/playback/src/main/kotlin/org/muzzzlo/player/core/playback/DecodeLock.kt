package org.muzzzlo.player.core.playback

import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/** One lock for every whole-file decoding, so two decoders never run at once. */
@Singleton
internal class DecodeLock
    @Inject
    constructor() {
        val mutex = Mutex()
    }
