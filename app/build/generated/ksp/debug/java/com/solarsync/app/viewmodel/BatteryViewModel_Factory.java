package com.solarsync.app.viewmodel;

import com.solarsync.app.repository.SensorRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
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
public final class BatteryViewModel_Factory implements Factory<BatteryViewModel> {
  private final Provider<SensorRepository> repositoryProvider;

  public BatteryViewModel_Factory(Provider<SensorRepository> repositoryProvider) {
    this.repositoryProvider = repositoryProvider;
  }

  @Override
  public BatteryViewModel get() {
    return newInstance(repositoryProvider.get());
  }

  public static BatteryViewModel_Factory create(Provider<SensorRepository> repositoryProvider) {
    return new BatteryViewModel_Factory(repositoryProvider);
  }

  public static BatteryViewModel newInstance(SensorRepository repository) {
    return new BatteryViewModel(repository);
  }
}
