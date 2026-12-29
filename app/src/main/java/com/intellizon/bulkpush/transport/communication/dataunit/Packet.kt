package com.intellizon.bulkpush.transport.communication.dataunit


/**
 * 数据包
 * Created by leobert on 2022/1/18.
 */
class Packet<T>(val data: T?) {
    override fun toString(): String {
        return "Packet(data=$data)"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Packet<*>

        return data == other.data
    }

    override fun hashCode(): Int {
        return data?.hashCode() ?: 0
    }


}
