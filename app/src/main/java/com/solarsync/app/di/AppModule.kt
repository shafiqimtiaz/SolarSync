package com.solarsync.app.di

import android.content.Context
import androidx.room.Room
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.SolarSyncDatabase
import com.solarsync.app.data.dao.*
import com.solarsync.app.repository.SensorRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SolarSyncDatabase {
        return Room.databaseBuilder(
            context,
            SolarSyncDatabase::class.java,
            "solarsync.db"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideHeartRateDao(db: SolarSyncDatabase): HeartRateDao = db.heartRateDao()

    @Provides
    fun provideStepDao(db: SolarSyncDatabase): StepDao = db.stepDao()

    @Provides
    fun provideBatteryDao(db: SolarSyncDatabase): BatteryDao = db.batteryDao()

    @Provides
    fun provideDailySummaryDao(db: SolarSyncDatabase): DailySummaryDao = db.dailySummaryDao()

    @Provides
    @Singleton
    fun provideHaylouConnectionManager(@ApplicationContext context: Context): HaylouConnectionManager {
        return HaylouConnectionManager(context)
    }

    @Provides
    @Singleton
    fun provideCoroutineScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob())
    }

    @Provides
    @Singleton
    fun provideSensorRepository(
        heartRateDao: HeartRateDao,
        stepDao: StepDao,
        batteryDao: BatteryDao,
        dailySummaryDao: DailySummaryDao,
        connectionManager: HaylouConnectionManager,
        scope: CoroutineScope
    ): SensorRepository {
        return SensorRepository(
            heartRateDao = heartRateDao,
            stepDao = stepDao,
            batteryDao = batteryDao,
            dailySummaryDao = dailySummaryDao,
            connectionManager = connectionManager,
            scope = scope
        )
    }
}
