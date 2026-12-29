package com.intellizon.bulkpush.communication.protocol.v1

import com.intellizon.bulkpush.entity.ChannelDetail

/**
 * Classname: IChannelCoderV1 </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/3/25.
 */
interface IChannelCoderV1 {
    fun encodeChannel(channelDetail: ChannelDetail): ByteArray

    fun decodeChannel(bytes: ByteArray): ChannelDetail
}
