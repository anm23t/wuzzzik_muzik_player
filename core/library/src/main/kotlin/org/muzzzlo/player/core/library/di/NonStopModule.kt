package org.muzzzlo.player.core.library.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.muzzzlo.player.core.library.DefaultNonStopBans
import org.muzzzlo.player.core.library.DefaultNonStopSource
import org.muzzzlo.player.core.model.NonStopBans
import org.muzzzlo.player.core.model.NonStopSource

/** Non-stop: the tracks it adds and the tracks kept out of it (tasks 2.9.5, 2.9.6). */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class NonStopModule {
    @Binds
    abstract fun source(impl: DefaultNonStopSource): NonStopSource

    @Binds
    abstract fun bans(impl: DefaultNonStopBans): NonStopBans
}
