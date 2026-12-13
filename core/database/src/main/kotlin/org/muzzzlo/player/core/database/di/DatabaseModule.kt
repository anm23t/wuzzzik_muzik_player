package org.muzzzlo.player.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.muzzzlo.player.core.database.MIGRATION_10_11
import org.muzzzlo.player.core.database.MIGRATION_11_12
import org.muzzzlo.player.core.database.MIGRATION_12_13
import org.muzzzlo.player.core.database.MIGRATION_13_14
import org.muzzzlo.player.core.database.MIGRATION_14_15
import org.muzzzlo.player.core.database.MIGRATION_15_16
import org.muzzzlo.player.core.database.MIGRATION_16_17
import org.muzzzlo.player.core.database.MIGRATION_17_18
import org.muzzzlo.player.core.database.MIGRATION_18_19
import org.muzzzlo.player.core.database.MIGRATION_19_20
import org.muzzzlo.player.core.database.MIGRATION_1_2
import org.muzzzlo.player.core.database.MIGRATION_20_21
import org.muzzzlo.player.core.database.MIGRATION_21_22
import org.muzzzlo.player.core.database.MIGRATION_22_23
import org.muzzzlo.player.core.database.MIGRATION_23_24
import org.muzzzlo.player.core.database.MIGRATION_2_3
import org.muzzzlo.player.core.database.MIGRATION_3_4
import org.muzzzlo.player.core.database.MIGRATION_4_5
import org.muzzzlo.player.core.database.MIGRATION_5_6
import org.muzzzlo.player.core.database.MIGRATION_6_7
import org.muzzzlo.player.core.database.MIGRATION_7_8
import org.muzzzlo.player.core.database.MIGRATION_8_9
import org.muzzzlo.player.core.database.MIGRATION_9_10
import org.muzzzlo.player.core.database.MuzzzloDatabase
import org.muzzzlo.player.core.database.dao.BackupDao
import org.muzzzlo.player.core.database.dao.DuplicateDao
import org.muzzzlo.player.core.database.dao.GeneratedPlaylistDao
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.database.dao.ListenEventDao
import org.muzzzlo.player.core.database.dao.LoudnessDao
import org.muzzzlo.player.core.database.dao.PlaylistDao
import org.muzzzlo.player.core.database.dao.SmartPlaylistDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): MuzzzloDatabase =
        Room.databaseBuilder(context, MuzzzloDatabase::class.java, MuzzzloDatabase.NAME)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
                MIGRATION_15_16,
                MIGRATION_16_17,
                MIGRATION_17_18,
                MIGRATION_18_19,
                MIGRATION_19_20,
                MIGRATION_20_21,
                MIGRATION_21_22,
                MIGRATION_22_23,
                MIGRATION_23_24,
            )
            .build()

    @Provides
    fun libraryDao(database: MuzzzloDatabase): LibraryDao = database.libraryDao()

    @Provides
    fun listenEventDao(database: MuzzzloDatabase): ListenEventDao = database.listenEventDao()

    @Provides
    fun backupDao(database: MuzzzloDatabase): BackupDao = database.backupDao()

    @Provides
    fun playlistDao(database: MuzzzloDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun generatedPlaylistDao(database: MuzzzloDatabase): GeneratedPlaylistDao = database.generatedPlaylistDao()

    @Provides
    fun smartPlaylistDao(database: MuzzzloDatabase): SmartPlaylistDao = database.smartPlaylistDao()

    @Provides
    fun duplicateDao(database: MuzzzloDatabase): DuplicateDao = database.duplicateDao()

    @Provides
    fun loudnessDao(database: MuzzzloDatabase): LoudnessDao = database.loudnessDao()
}
