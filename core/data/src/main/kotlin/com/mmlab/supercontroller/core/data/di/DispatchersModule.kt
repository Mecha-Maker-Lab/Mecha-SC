package com.mmlab.supercontroller.core.data.di

import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher

/** المكان الوحيد الذي يذكر Dispatchers مباشرة. */
@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    @Provides @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides @DefaultDispatcher
    fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    fun mainDispatcher(): MainCoroutineDispatcher = Dispatchers.Main
}
