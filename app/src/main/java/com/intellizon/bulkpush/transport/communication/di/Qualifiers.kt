package com.intellizon.bulkpush.transport.communication.di

import javax.inject.Qualifier

/**
 * Classname: Qualifiers </p>
 * Created by Lenovo on 2024/9/25.
 */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class CommunicatorFactoryMap

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class SDUTimeOutMsMin

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ScanTimeOut

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ScanRestTime

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class SerialCommunicate

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Connect

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Reader

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Writer

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class SelfDevice

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class UARTS_SERVICE_UUID

/**
 *
 * listen or read from peripheral
 * */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class UARTS_TX_CHAR_UUID


/**
 *
 * write to peripheral
 * */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class UARTS_RX_CHAR_UUID

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class PERIPHERAL_REST_TIME

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class MTU_SIZE
