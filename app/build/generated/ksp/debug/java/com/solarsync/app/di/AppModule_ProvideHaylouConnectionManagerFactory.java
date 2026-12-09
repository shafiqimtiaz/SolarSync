package com.solarsync.app.di;

import android.content.Context;
import com.solarsync.app.ble.HaylouConnectionManager;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata("dagger.hilt.android.qualifiers.ApplicationContext")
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
public final class AppModule_ProvideHaylouConnectionManagerFactory implements Factory<HaylouConnectionManager> {
  private final Provider<Context> contextProvider;

  public AppModule_ProvideHaylouConnectionManagerFactory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public HaylouConnectionManager get() {
    return provideHaylouConnectionManager(contextProvider.get());
  }

  public static AppModule_ProvideHaylouConnectionManagerFactory create(
      Provider<Context> contextProvider) {
    return new AppModule_ProvideHaylouConnectionManagerFactory(contextProvider);
  }

  public static HaylouConnectionManager provideHaylouConnectionManager(Context context) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideHaylouConnectionManager(context));
  }
}
