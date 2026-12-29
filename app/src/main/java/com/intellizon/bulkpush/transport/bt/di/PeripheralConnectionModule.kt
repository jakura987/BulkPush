package com.intellizon.bulkpush.transport.bt.di

import android.annotation.SuppressLint
import com.intellizon.bulkpush.transport.bt.BtName
import com.uber.rxcentralble.PeripheralManager
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.core.CorePeripheralManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn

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
        fun providePeripheralManager(): PeripheralManager {
            return CorePeripheralManager()
        }
        @SuppressLint("MissingPermission")
        @Provides
        @PeripheralConnectionScope
        fun provideBtName(scanData: ScanData): BtName {
            return BtName(scanData.bluetoothDevice.name ?: scanData.bluetoothDevice.address)
        }
    }

}
