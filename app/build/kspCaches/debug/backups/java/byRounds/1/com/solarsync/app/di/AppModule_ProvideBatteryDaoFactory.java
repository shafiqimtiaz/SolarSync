package com.solarsync.app.di;

import com.solarsync.app.data.SolarSyncDatabase;
import com.solarsync.app.data.dao.BatteryDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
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
public final class AppModule_ProvideBatteryDaoFactory implements Factory<BatteryDao> {
  private final Provider<SolarSyncDatabase> dbProvider;

  public AppModule_ProvideBatteryDaoFactory(Provider<SolarSyncDatabase> dbProvider) {
    this.dbProvider = dbProvider;
  }

  @Override
  public BatteryDao get() {
    return provideBatteryDao(dbProvider.get());
  }

  public static AppModule_ProvideBatteryDaoFactory create(Provider<SolarSyncDatabase> dbProvider) {
    return new AppModule_ProvideBatteryDaoFactory(dbProvider);
  }

  public static BatteryDao provideBatteryDao(SolarSyncDatabase db) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideBatteryDao(db));
  }
}
