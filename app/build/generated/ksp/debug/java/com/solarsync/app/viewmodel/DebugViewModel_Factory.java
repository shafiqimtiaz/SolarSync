package com.solarsync.app.viewmodel;

import com.solarsync.app.ble.HaylouConnectionManager;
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
public final class DebugViewModel_Factory implements Factory<DebugViewModel> {
  private final Provider<HaylouConnectionManager> connectionManagerProvider;

  public DebugViewModel_Factory(Provider<HaylouConnectionManager> connectionManagerProvider) {
    this.connectionManagerProvider = connectionManagerProvider;
  }

  @Override
  public DebugViewModel get() {
    return newInstance(connectionManagerProvider.get());
  }

  public static DebugViewModel_Factory create(
      Provider<HaylouConnectionManager> connectionManagerProvider) {
    return new DebugViewModel_Factory(connectionManagerProvider);
  }

  public static DebugViewModel newInstance(HaylouConnectionManager connectionManager) {
    return new DebugViewModel(connectionManager);
  }
}
