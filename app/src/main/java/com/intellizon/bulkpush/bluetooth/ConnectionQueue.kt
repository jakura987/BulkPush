package com.intellizon.bulkpush.bluetooth

/** 同时保留多台连接，逐台完成 GATT 初始化。状态只在主线程更新。 */
class ConnectionQueue {
    enum class State(val label: String) {
        WAITING("等待连接"), CONNECTING("连接中"), READY("已连接"),
        FAILED("连接失败"), DISCONNECTED("已断开")
    }

    data class Row(val address: String, val name: String, val state: State)

    private val entries = linkedMapOf<String, Row>()
    val rows get() = entries.values.toList()

    fun discover(address: String, name: String) {
        entries.putIfAbsent(address, Row(address, name, State.WAITING))
    }

    fun beginScan() {
        entries.values.removeAll { it.state == State.DISCONNECTED || it.state == State.FAILED }
    }

    fun next(): String? {
        if (entries.values.any { it.state == State.CONNECTING }) return null
        val next = entries.values.firstOrNull { it.state == State.WAITING } ?: return null
        entries[next.address] = next.copy(state = State.CONNECTING)
        return next.address
    }

    fun update(address: String, state: State) {
        val row = entries[address] ?: return
        entries[address] = row.copy(state = state)
    }

    fun clear() = entries.clear()
}
