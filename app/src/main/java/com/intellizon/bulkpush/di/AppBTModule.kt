package com.intellizon.bulkpush.di

import android.content.Context
import com.intellizon.bulkpush.bluetooth.AppBtScannerFactory
import com.intellizon.bulkpush.bluetooth.ForceWriteWithoutResponseCorePeripheral
import com.intellizon.bulkpush.bluetooth.OnDeviceConnectionErrorHandler
import com.intellizon.bulkpush.transport.communication.ScanDataFactory
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.di.Connect
import com.intellizon.bulkpush.transport.communication.di.MTU_SIZE
import com.intellizon.bulkpush.transport.communication.di.PERIPHERAL_REST_TIME
import com.intellizon.bulkpush.transport.communication.di.Reader
import com.intellizon.bulkpush.transport.communication.di.SDUTimeOutMsMin
import com.intellizon.bulkpush.transport.communication.di.ScanRestTime
import com.intellizon.bulkpush.transport.communication.di.ScanTimeOut
import com.intellizon.bulkpush.transport.communication.di.SerialCommunicate
import com.intellizon.bulkpush.transport.communication.di.Writer
import com.intellizon.bulkpush.transport.communication.error.OnConnectionError
import com.intellizon.bulkpush.transport.communication.impl.BleScanner
import com.intellizon.bulkpush.transport.communication.impl.LollipopScanDataFactory
import com.uber.rxcentralble.BluetoothDetector
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.Scanner
import com.uber.rxcentralble.core.CoreBluetoothDetector
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.inject.Singleton

/**
 * Classname: AppBTModule </p>
 * Description: AppBTModule </p>
 * Created by Leobert on 2024/8/7.
 */
@Module
@InstallIn(SingletonComponent::class)
@Suppress("unused")
internal interface AppBTModule {
    companion object {

        @Provides
        @Singleton
        fun provideLollipopScanDataFactory(): LollipopScanDataFactory = LollipopScanDataFactory()

        @Provides
        @MTU_SIZE
        fun provideMtuSize(): Int = SDU.PDU_DATA_SIZE + 4 + Peripheral.MTU_OVERHEAD

        @Provides
        @PERIPHERAL_REST_TIME
        fun providePeripheralRestTimeMs(): Long = 10_000

        @Provides
        @Singleton
        fun provideScannerFactory(scanner: BleScanner): Scanner.Factory {
            return AppBtScannerFactory(scanner)
        }

        @Provides
        @Singleton
        fun provideBleScanner(@ScanTimeOut scanTimeOutMs: Long, @ScanRestTime scanRestTime: Long): BleScanner {
            return BleScanner(maxScanDurationMs = scanTimeOutMs, pauseIntervalMs = scanRestTime)
        }

        @Provides
        @Singleton
        fun provideBtScanner(factory: Scanner.Factory): Scanner = factory.produce()

        @Provides
        @Singleton
        fun provideBtDetector(
            @ApplicationContext context: Context,
        ): BluetoothDetector = CoreBluetoothDetector(context)

        @Provides
        @Singleton
        fun providePeripheralFactory(): Peripheral.Factory = ForceWriteWithoutResponseCorePeripheral.Factory()
//            CorePeripheral.Factory()

        @Provides
        @Singleton
        @SDUTimeOutMsMin
        fun provideSDUTimeOutMsMin(): Int {
            return 200
        }

        @Provides
        @ScanTimeOut
        fun provideScanTimeoutMs(): Long {
            return 15_000
        }

        @ScanRestTime
        @Provides
        fun provideScanRestTimeMs(): Long {
            return 7_000
        }

        @Provides
        @Singleton
        @SerialCommunicate
        fun provideExecutorService(): ExecutorService = Executors.newScheduledThreadPool(8) { r -> Thread(r, "SerialCommunicate") }

        @Provides
        @Singleton
        @Connect
        fun provideConnectExecutor(): Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "BtConnectThread") }

        @Provides
        @Singleton
        @Reader
        fun provideReaderExecutor(): Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "BtReaderThread") }

        @Provides
        @Singleton
        @Writer
        fun provideWriterExecutor(): Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "BtWriterThread") }
    }

    @Binds
    fun bindDatabase(handler: OnDeviceConnectionErrorHandler): OnConnectionError

    @Binds
    fun bindScanDataFactory(factory: LollipopScanDataFactory): ScanDataFactory
}
