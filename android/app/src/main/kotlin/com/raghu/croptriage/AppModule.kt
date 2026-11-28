package com.raghu.croptriage

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /** Backend base URL for this flavor (see build-logic Flavors.kt). */
    @Provides @Named("apiUrl")
    fun apiUrl(): String = BuildConfig.API_URL
}
