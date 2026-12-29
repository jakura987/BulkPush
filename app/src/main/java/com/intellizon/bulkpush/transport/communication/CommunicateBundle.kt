package com.intellizon.bulkpush.transport.communication


/**
 * Classname: CommunicateBundle </p>
 * Description: a bundle of target and data, it can be deliver together in a observer chain.  </p>
 *
 * in normal case, we send a request and wait for a response, thus we can define a chain of observe from <communicator, originalData> to result Dto.
 * e.g.
 * {communicator, originalData} ---parse and send request according to the protocol ---send finished, wait response-->
 *     parse to Dto if success -> {Dto}
 *
 * in some case, we will compose several request to response paris as one transaction, we can use this bundle to deliver them
 * in any node of the chain without type changing.
 *
 *
 * Created by Lenovo on 2024/8/27.
 */
class CommunicateBundle<T>(val communicator: AbsDeviceCommunicator, val data: T)
