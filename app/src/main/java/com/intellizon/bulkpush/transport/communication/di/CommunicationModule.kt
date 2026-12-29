package com.intellizon.bulkpush.transport.communication.di

import android.bluetooth.BluetoothManager
import android.content.Context
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.AssociatedDeviceList
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.ICommunicationManager
import com.intellizon.bulkpush.transport.communication.IDevicesManager
import com.intellizon.bulkpush.transport.communication.ISelfManager
import com.intellizon.bulkpush.transport.communication.impl.CommunicationManager
import com.intellizon.bulkpush.transport.communication.impl.DevicesManager
import com.intellizon.bulkpush.transport.communication.impl.PeripheralDevice
import com.intellizon.bulkpush.transport.communication.impl.SelfManager
import com.intellizon.bulkpush.transport.communication.impl.communicator.SerialCommunicator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Named

/**
 * Created by Leobert on 2024/8/12.
 */
@Module
@InstallIn(ICommunicationComponent::class)
@Suppress("unused")
interface CommunicationModule {
    companion object {


        @Provides
        @CommunicationScope
        @CommunicatorFactoryMap
        fun provideCommunicatorFactoryMap(factory: SerialCommunicator.Factory): Map<Class<out Device>, @JvmSuppressWildcards AbsDeviceCommunicator.Factory> {
            return mutableMapOf<Class<out Device>, @JvmSuppressWildcards AbsDeviceCommunicator.Factory>().apply {
                put(PeripheralDevice::class.java, factory)
            }
        }

        @Provides
        @CommunicationScope
        @Named("root")
        fun provideCommunicatorFactory(@CommunicatorFactoryMap factories: Map<Class<out Device>, @JvmSuppressWildcards AbsDeviceCommunicator.Factory>): AbsDeviceCommunicator.Factory {
            return object : AbsDeviceCommunicator.Factory() {
                override fun create(device: Device): AbsDeviceCommunicator {
                    return (factories[device.javaClass] ?: throw IllegalArgumentException("no factory for ${device.javaClass}")).create(
                        device
                    )
                }
            }
        }

        @Provides
        fun provideBluetoothManager(@ApplicationContext context: Context): BluetoothManager {
            return context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        }

        @Provides
        @CommunicationScope
        fun provideAssociatedDevice(
            configuration: ICommunicationComponent.Configuration,
            appendFilter: AssociatedDeviceList.AppendFilter,
        ): AssociatedDeviceList {
            return AssociatedDeviceList(configuration, appendFilter)
        }
    }

    @Binds
    fun bindSelfManager(selfManager: SelfManager): ISelfManager

    @Binds
    fun bindDevicesManager(devicesManager: DevicesManager): IDevicesManager

    @Binds
    fun bindCommunicationManager(manager: CommunicationManager): ICommunicationManager


}
