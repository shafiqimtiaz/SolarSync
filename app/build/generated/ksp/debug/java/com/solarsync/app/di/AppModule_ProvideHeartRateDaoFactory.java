package com.solarsync.app.di;

import com.solarsync.app.data.SolarSyncDatabase;
import com.solarsync.app.data.dao.HeartRateDao;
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
public final class AppModule_ProvideHeartRateDaoFactory implements Factory<HeartRateDao> {
  private final Provider<SolarSyncDatabase> dbProvider;

  public AppModule_ProvideHeartRateDaoFactory(Provider<SolarSyncDatabase> dbProvider) {
    this.dbProvider = dbProvider;
  }

  @Override
  public HeartRateDao get() {
    return provideHeartRateDao(dbProvider.get());
  }

  public static AppModule_ProvideHeartRateDaoFactory create(
      Provider<SolarSyncDatabase> dbProvider) {
    return new AppModule_ProvideHeartRateDaoFactory(dbProvider);
  }

  public static HeartRateDao provideHeartRateDao(SolarSyncDatabase db) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideHeartRateDao(db));
  }
}
