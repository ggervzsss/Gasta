package com.ggervzsss.gasta.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.ggervzsss.gasta.ledger.LedgerStore
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@HiltAndroidApp
class GastaApplication : Application() {
    @javax.inject.Inject lateinit var ledger: javax.inject.Provider<LedgerStore>
    @javax.inject.Inject lateinit var backups: javax.inject.Provider<LedgerBackups>
}

val Context.preferences by preferencesDataStore(
    name = "appearance",
    produceMigrations = { listOf(
        com.ggervzsss.gasta.app.guide.GuideProgress.initialize,
        com.ggervzsss.gasta.app.settings.DisplayPreferencesMigration,
    ) },
)

@Module
@InstallIn(SingletonComponent::class)
object Services {
    @Provides @Singleton fun clock(): Clock = Clock.systemUTC()
    @Provides @Singleton fun database(@ApplicationContext context: Context, clock: Clock) =
        RoomLedger.open(context, clock)
    @Provides fun store(database: RoomLedger): LedgerStore = database
    @Provides fun backups(database: RoomLedger, clock: Clock) = LedgerBackups(database, clock)
}
