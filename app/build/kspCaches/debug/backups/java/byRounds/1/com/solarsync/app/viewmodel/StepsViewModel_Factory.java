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
public final class StepsViewModel_Factory implements Factory<StepsViewModel> {
  private final Provider<SensorRepository> repositoryProvider;

  public StepsViewModel_Factory(Provider<SensorRepository> repositoryProvider) {
    this.repositoryProvider = repositoryProvider;
  }

  @Override
  public StepsViewModel get() {
    return newInstance(repositoryProvider.get());
  }

  public static StepsViewModel_Factory create(Provider<SensorRepository> repositoryProvider) {
    return new StepsViewModel_Factory(repositoryProvider);
  }

  public static StepsViewModel newInstance(SensorRepository repository) {
    return new StepsViewModel(repository);
  }
}
