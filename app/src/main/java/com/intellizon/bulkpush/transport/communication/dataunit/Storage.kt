package com.intellizon.bulkpush.transport.communication.dataunit

import android.util.SparseArray
import com.intellizon.bulkpush.transport.communication.ByteUtil

/**
 * Classname: Storage </p>

 * Created by Lenovo on 2024/9/18.
 */
class Storage<T> {

    private val data = SparseArray<T>()

    operator fun set(key: Int, t: T) {
        synchronized(data) {
            data[key] = t
        }
    }

    fun set(primaryKey: Int, secondKey: Int, t: T) {
        set(ByteUtil.getIntFromBytesBigEndian(primaryKey.and(0xFF).toByte(), secondKey.and(0xFF).toByte()), t)
    }

    operator fun get(key: Int): T? {
        return synchronized(data) {
            data[key]
        }
    }

    fun get(primaryKey: Int, secondKey: Int): T? {
        return get(ByteUtil.getIntFromBytesBigEndian(primaryKey.and(0xFF).toByte(), secondKey.and(0xFF).toByte()))
    }

    fun reset() {
        data.clear()
    }
}
