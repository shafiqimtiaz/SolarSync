package com.solarsync.app.di;

import com.solarsync.app.data.SolarSyncDatabase;
import com.solarsync.app.data.dao.StepDao;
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
public final class AppModule_ProvideStepDaoFactory implements Factory<StepDao> {
  private final Provider<SolarSyncDatabase> dbProvider;

  public AppModule_ProvideStepDaoFactory(Provider<SolarSyncDatabase> dbProvider) {
    this.dbProvider = dbProvider;
  }

  @Override
  public StepDao get() {
    return provideStepDao(dbProvider.get());
  }

  public static AppModule_ProvideStepDaoFactory create(Provider<SolarSyncDatabase> dbProvider) {
    return new AppModule_ProvideStepDaoFactory(dbProvider);
  }

  public static StepDao provideStepDao(SolarSyncDatabase db) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideStepDao(db));
  }
}
