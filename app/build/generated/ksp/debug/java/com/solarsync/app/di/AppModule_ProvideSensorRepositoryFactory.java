package com.solarsync.app.di;

import com.solarsync.app.ble.HaylouConnectionManager;
import com.solarsync.app.data.dao.BatteryDao;
import com.solarsync.app.data.dao.DailySummaryDao;
import com.solarsync.app.data.dao.HeartRateDao;
import com.solarsync.app.data.dao.StepDao;
import com.solarsync.app.repository.SensorRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import kotlinx.coroutines.CoroutineScope;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class AppModule_ProvideSensorRepositoryFactory implements Factory<SensorRepository> {
  private final Provider<HeartRateDao> heartRateDaoProvider;

  private final Provider<StepDao> stepDaoProvider;

  private final Provider<BatteryDao> batteryDaoProvider;

  private final Provider<DailySummaryDao> dailySummaryDaoProvider;

  private final Provider<HaylouConnectionManager> connectionManagerProvider;

  private final Provider<CoroutineScope> scopeProvider;

  public AppModule_ProvideSensorRepositoryFactory(Provider<HeartRateDao> heartRateDaoProvider,
      Provider<StepDao> stepDaoProvider, Provider<BatteryDao> batteryDaoProvider,
      Provider<DailySummaryDao> dailySummaryDaoProvider,
      Provider<HaylouConnectionManager> connectionManagerProvider,
      Provider<CoroutineScope> scopeProvider) {
    this.heartRateDaoProvider = heartRateDaoProvider;
    this.stepDaoProvider = stepDaoProvider;
    this.batteryDaoProvider = batteryDaoProvider;
    this.dailySummaryDaoProvider = dailySummaryDaoProvider;
    this.connectionManagerProvider = connectionManagerProvider;
    this.scopeProvider = scopeProvider;
  }

  @Override
  public SensorRepository get() {
    return provideSensorRepository(heartRateDaoProvider.get(), stepDaoProvider.get(), batteryDaoProvider.get(), dailySummaryDaoProvider.get(), connectionManagerProvider.get(), scopeProvider.get());
  }

  public static AppModule_ProvideSensorRepositoryFactory create(
      Provider<HeartRateDao> heartRateDaoProvider, Provider<StepDao> stepDaoProvider,
      Provider<BatteryDao> batteryDaoProvider, Provider<DailySummaryDao> dailySummaryDaoProvider,
      Provider<HaylouConnectionManager> connectionManagerProvider,
      Provider<CoroutineScope> scopeProvider) {
    return new AppModule_ProvideSensorRepositoryFactory(heartRateDaoProvider, stepDaoProvider, batteryDaoProvider, dailySummaryDaoProvider, connectionManagerProvider, scopeProvider);
  }

  public static SensorRepository provideSensorRepository(HeartRateDao heartRateDao, StepDao stepDao,
      BatteryDao batteryDao, DailySummaryDao dailySummaryDao,
      HaylouConnectionManager connectionManager, CoroutineScope scope) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideSensorRepository(heartRateDao, stepDao, batteryDao, dailySummaryDao, connectionManager, scope));
  }
}
