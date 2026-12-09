package com.solarsync.app.di;

import com.solarsync.app.data.SolarSyncDatabase;
import com.solarsync.app.data.dao.DailySummaryDao;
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
public final class AppModule_ProvideDailySummaryDaoFactory implements Factory<DailySummaryDao> {
  private final Provider<SolarSyncDatabase> dbProvider;

  public AppModule_ProvideDailySummaryDaoFactory(Provider<SolarSyncDatabase> dbProvider) {
    this.dbProvider = dbProvider;
  }

  @Override
  public DailySummaryDao get() {
    return provideDailySummaryDao(dbProvider.get());
  }

  public static AppModule_ProvideDailySummaryDaoFactory create(
      Provider<SolarSyncDatabase> dbProvider) {
    return new AppModule_ProvideDailySummaryDaoFactory(dbProvider);
  }

  public static DailySummaryDao provideDailySummaryDao(SolarSyncDatabase db) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideDailySummaryDao(db));
  }
}
