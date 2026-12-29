package com.intellizon.bulkpush.bt.di

import com.intellizon.bulkpush.bt.ServiceInfo
import com.intellizon.bulkpush.communication.impl.protocol.CommunicationProtocolV1
import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.bt.di.PeripheralConnectionScope
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.ICommunicationProtocol
import com.intellizon.bulkpush.transport.communication.di.UARTS_RX_CHAR_UUID
import com.intellizon.bulkpush.transport.communication.di.UARTS_SERVICE_UUID
import com.intellizon.bulkpush.transport.communication.di.UARTS_TX_CHAR_UUID
import com.intellizon.bulkpush.transport.communication.impl.communicator.SerialCommunicator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import java.util.UUID

/**
 * Classname: PeripheralConnectionModule </p>
 * Description: di module for [IPeripheralConnectionComponent] </p>
 * Created by Leobert on 2024/8/9.
 */
@Module
@InstallIn(IPeripheralConnectionComponent::class)
interface PeripheralConnectionModule {
    companion object {
        @Provides
        @PeripheralConnectionScope
        fun provideProtocolV1() = CommunicationProtocolV1()


        @Provides
        @PeripheralConnectionScope
        @UARTS_SERVICE_UUID
        fun provideCustomServiceUuid(serviceInfo: ServiceInfo): UUID = serviceInfo.serviceUUID

        @Provides
        @PeripheralConnectionScope
        @UARTS_RX_CHAR_UUID
        fun provideCustomWriteUuid(serviceInfo: ServiceInfo): UUID = serviceInfo.customWriteUuid
//            UUID.fromString("8653000C-43E6-47B7-9CB0-5FC21D4AE340")
//            UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")

        @Provides
        @PeripheralConnectionScope
        @UARTS_TX_CHAR_UUID
        fun provideCustomListenUuid(serviceInfo: ServiceInfo): UUID = serviceInfo.customListenUuid
//            UUID.fromString("8653000B-43E6-47B7-9CB0-5FC21D4AE340")
    }

    @Binds
    fun bindSerialCommunicator(communicator: SerialCommunicator): AbsDeviceCommunicator

    @Binds
    fun bindCommunicateProtocol(protocol: CommunicationProtocolV1): ICommunicationProtocol

    @Binds
    fun bindServiceUuid(
        @UARTS_SERVICE_UUID uuid: UUID,
    ): UUID

    @Binds
    fun bindWriteUuid(
        @UARTS_RX_CHAR_UUID uuid: UUID,
    ): UUID

    @Binds
    fun bindListenUuid(
        @UARTS_TX_CHAR_UUID uuid: UUID,
    ): UUID
}
