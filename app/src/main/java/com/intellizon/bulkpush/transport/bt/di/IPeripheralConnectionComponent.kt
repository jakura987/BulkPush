package com.intellizon.bulkpush.transport.bt.di

import com.intellizon.bulkpush.transport.bt.ConnectionHolder
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.ICommunicationProtocol
import com.intellizon.bulkpush.transport.communication.di.Connect
import com.intellizon.bulkpush.transport.communication.di.PERIPHERAL_REST_TIME
import com.intellizon.bulkpush.transport.communication.di.Reader
import com.intellizon.bulkpush.transport.communication.di.UARTS_RX_CHAR_UUID
import com.intellizon.bulkpush.transport.communication.di.UARTS_SERVICE_UUID
import com.intellizon.bulkpush.transport.communication.di.UARTS_TX_CHAR_UUID
import com.intellizon.bulkpush.transport.communication.di.Writer
import com.intellizon.bulkpush.transport.communication.error.OnConnectionError
import com.uber.rxcentralble.ConnectionManager
import com.uber.rxcentralble.PeripheralManager
import com.uber.rxcentralble.ScanData
import dagger.BindsInstance
import dagger.hilt.DefineComponent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import java.util.concurrent.Executor

/**
 * Classname: IPeripheralConnectionComponent </p>
 * Description: define a component for one Peripheral connection, the connection related to a peripheral device </p>
 * Created by Leobert on 2024/8/9.
 */
@PeripheralConnectionScope
@DefineComponent(parent = SingletonComponent::class)
interface IPeripheralConnectionComponent {
    @DefineComponent.Builder
    interface Builder {
        @BindsInstance
        fun feedScanData(
            scanData: ScanData
        ): Builder

        @BindsInstance
        fun feedConnectionHolder(
            connectionHolder: ConnectionHolder
        ): Builder

        fun build(): IPeripheralConnectionComponent
    }


    @EntryPoint
    @InstallIn(IPeripheralConnectionComponent::class)
    interface IEntryPoint {
        fun getConnectionManager(): ConnectionManager

        fun getPeripheralManager(): PeripheralManager

        @PeripheralConnectionScope
        fun getConnectionHolder(): ConnectionHolder

        @Connect
        fun getConnectExecutor(): Executor

        @Reader
        fun getReaderExecutor(): Executor

        @Writer
        fun getWriterExecutor(): Executor

        fun getCommunicator(): AbsDeviceCommunicator

        @PeripheralConnectionScope
        fun getCommunicateProtocol(): ICommunicationProtocol


        @PeripheralConnectionScope
        @UARTS_SERVICE_UUID
        fun getCustomServiceUuid(): UUID

        @PeripheralConnectionScope
        @UARTS_RX_CHAR_UUID
        fun getCustomWriteUuid(): UUID

        @PeripheralConnectionScope
        @UARTS_TX_CHAR_UUID
        fun getCustomListenUuid(): UUID

        @PERIPHERAL_REST_TIME
        fun getRestTime(): Long


        fun getOnConnectionErrorHandler(): OnConnectionError
    }
}
