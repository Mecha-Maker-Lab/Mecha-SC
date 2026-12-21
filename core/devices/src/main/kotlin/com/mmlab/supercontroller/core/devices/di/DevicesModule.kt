package com.mmlab.supercontroller.core.devices.di

import com.mmlab.supercontroller.core.devices.DeviceHubImpl
import com.mmlab.supercontroller.core.devices.DevicesSyncSection
import com.mmlab.supercontroller.core.devices.net.KeystoreIdentity
import com.mmlab.supercontroller.core.devices.net.RemoteIdentity
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.sync.SyncSection
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** يجعل محور الأجهزة متاحًا للأتمتة وميكا (Optional<DeviceHub> يصبح موجودًا). */
@Module
@InstallIn(SingletonComponent::class)
abstract class DevicesModule {
    @Binds abstract fun hub(impl: DeviceHubImpl): DeviceHub

    // قائمة الأجهزة ضمن المزامنة الاختيارية (بلا أسرار)
    @Binds @IntoSet
    abstract fun sync(impl: DevicesSyncSection): SyncSection

    // هوية التطبيق أمام Android TV وFire TV (مفتاح في Android Keystore)
    @Binds abstract fun identity(impl: KeystoreIdentity): RemoteIdentity
}
