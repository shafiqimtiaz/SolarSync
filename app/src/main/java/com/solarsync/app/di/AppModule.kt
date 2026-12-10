package com.solarsync.app.di

import android.content.Context
import androidx.room.Room
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.SolarSyncDatabase
import com.solarsync.app.data.dao.*
import com.solarsync.app.health.SleepHealthSource
import com.solarsync.app.health.DecodedSleepHealthSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
            .addMigrations(
                SolarSyncDatabase.MIGRATION_1_2,
                SolarSyncDatabase.MIGRATION_2_3,
                SolarSyncDatabase.MIGRATION_3_4
            )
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
    fun provideMinuteStepDao(db: SolarSyncDatabase): MinuteStepDao = db.minuteStepDao()

    @Provides
    fun provideRawPacketDao(db: SolarSyncDatabase): RawPacketDao = db.rawPacketDao()

    @Provides
    fun provideWorkoutDao(db: SolarSyncDatabase): WorkoutDao = db.workoutDao()

    @Provides
    fun provideLiveStepsDao(db: SolarSyncDatabase): LiveStepsDao = db.liveStepsDao()

    @Provides
    fun provideSleepFrameDao(db: SolarSyncDatabase): SleepFrameDao = db.sleepFrameDao()

    @Provides
    fun provideRuleDao(db: SolarSyncDatabase): RuleDao = db.ruleDao()

    @Provides
    fun provideTrackDao(db: SolarSyncDatabase): TrackDao = db.trackDao()

    @Provides
    @Singleton
    fun provideHaylouConnectionManager(@ApplicationContext context: Context): HaylouConnectionManager {
        return HaylouConnectionManager(context)
    }

    @Provides
    @Singleton
    fun provideSleepHealthSource(dao: SleepFrameDao): SleepHealthSource = DecodedSleepHealthSource(dao)

    @Provides
    @Singleton
    fun provideCoroutineScope(): CoroutineScope {
        // Default dispatcher (never Main). A failure in one background job is logged instead of crashing the app.
        val handler = CoroutineExceptionHandler { _, e -> Log.e("SolarSync", "Background job failed", e) }
        return CoroutineScope(SupervisorJob() + Dispatchers.Default + handler)
    }
}
