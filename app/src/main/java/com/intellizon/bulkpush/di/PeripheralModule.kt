package com.intellizon.bulkpush.di

import android.content.Context
import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.bt.di.PeripheralConnectionScope
import com.uber.rxcentralble.BluetoothDetector
import com.uber.rxcentralble.ConnectionManager
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.Scanner
import com.uber.rxcentralble.core.CoreConnectionManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext

/**
 * Classname: PeripheralModule </p>

 * Created by Lenovo on 2024/10/15.
 */
@Module
@InstallIn(IPeripheralConnectionComponent::class)
@Suppress("unused")
internal interface PeripheralModule {
    companion object {
        @Provides
        @PeripheralConnectionScope
        fun provideConnectionManager(
            @ApplicationContext context: Context,
            detector: BluetoothDetector,
            scanner: Scanner,
            peripheralFactory: Peripheral.Factory,
        ): ConnectionManager = CoreConnectionManager(context, detector, scanner, peripheralFactory)
    }
}
