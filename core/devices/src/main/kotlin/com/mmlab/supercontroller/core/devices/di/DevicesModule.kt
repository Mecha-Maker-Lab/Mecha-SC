package com.mmlab.supercontroller.core.devices.di

import com.mmlab.supercontroller.core.devices.DeviceHubImpl
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** يجعل محور الأجهزة متاحًا للأتمتة وميكا (Optional<DeviceHub> يصبح موجودًا). */
@Module
@InstallIn(SingletonComponent::class)
abstract class DevicesModule {
    @Binds abstract fun hub(impl: DeviceHubImpl): DeviceHub
}
