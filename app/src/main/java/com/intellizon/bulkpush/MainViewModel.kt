package com.intellizon.bulkpush

import android.annotation.SuppressLint
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.intellizon.bulkpush.bluetooth.BluetoothManager
import com.intellizon.bulkpush.bluetooth.ConnectionQueue
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import com.intellizon.bulkpush.therapy.Plan
import com.intellizon.bulkpush.therapy.BatchPush
import com.intellizon.bulkpush.therapy.BatchStatus
import com.intellizon.bulkpush.therapy.TherapyLibrary
import com.intellizon.bulkpush.therapy.sendOne
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import com.uber.rxcentralble.ScanData
import dagger.hilt.android.lifecycle.HiltViewModel
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(private val bluetooth: BluetoothManager, private val library: TherapyLibrary) : ViewModel() {
    data class Screen(val rows: List<ConnectionQueue.Row>, val scanning: Boolean, val message: String)
    val screen = MutableLiveData(Screen(emptyList(), false, ""))
    private val queue = ConnectionQueue()
    private val results = mutableMapOf<String, ScanData>()
    private val sessions = mutableMapOf<String, Disposable>()
    private var scan: Disposable? = null
    private var message = ""
    var showingDetails = false
    var devicesTab = false

    val plans = MutableLiveData<List<Plan>>()
    var chosenPlan: String? = null
    var band: String? = null
    var department: String? = null
    var channel = 0
    private val loading = Single.fromCallable { library.plans }
        .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
        .subscribe({ plans.value = it }, { plans.value = emptyList() })

    internal val batch = MutableLiveData<BatchStatus?>(null)
    private var runner: BatchPush? = null
    val busy get() = batch.value?.busy == true

    fun departmentPlans(name: String) = library.departmentPlans(name)

    val customNames get() = library.customNames

    fun deleteCustom(name: String) {
        library.deleteCustom(name)
        if (department == name) department = null
    }

    fun saveGroup(previous: String?, name: String, codes: Set<String>) {
        if (previous == null || previous in customNames) library.saveCustom(previous, name, codes)
        else library.saveDepartment(name, codes)
        department = name
        band = null
    }

    data class Selection(val department: String?, val plans: List<Plan>) {
        val title = department ?: plans.single().detail.name
    }

    fun selection(): Selection? {
        val name = department
        val group = if (name != null) departmentPlans(name)
            else plans.value.orEmpty().filter { it.code == chosenPlan }
        return if (group.isEmpty()) null else Selection(name, group)
    }

    fun sendSelection(selected: Selection, devices: List<ConnectionQueue.Row>): Boolean {
        if (busy || selected != selection() || devices.isEmpty() ||
            !queue.rows.filter { it.state == State.READY }.containsAll(devices)) return false
        runner = BatchPush(selected.title, selected.plans, devices, AndroidSchedulers.mainThread(), { address, plan ->
            sendOne(address, plan, bluetooth::connectedDevices, { it.address() }, bluetooth::saveTherapy)
        }) { batch.value = it }
        runner?.start()
        return true
    }

    fun stopBatch() = runner?.stop("已手动停止")

    fun dismissBatch() {
        if (batch.value?.busy == true) return
        runner = null
        batch.value = null
    }

    private fun render() {
        screen.value = Screen(queue.rows, scan != null, message)
    }

    @SuppressLint("MissingPermission")
    fun search(prefix: String) {
        if (scan != null || prefix.isBlank()) return
        queue.beginScan()
        results.keys.retainAll(queue.rows.map { it.address }.toSet())
        message = "正在搜索并连接设备…"
        scan = bluetooth.scan(prefix).observeOn(AndroidSchedulers.mainThread()).subscribe({ data ->
            val remote = data.bluetoothDevice
            val name = remote.name ?: return@subscribe
            results[remote.address] = data
            queue.discover(remote.address, name)
            advance()
        }, { finishScan("扫描失败，请检查蓝牙和附近设备权限") }, {
            finishScan(if (results.isEmpty()) "未发现名称以 $prefix 开头的设备" else "扫描完成")
        })
        render()
    }

    private fun finishScan(text: String) {
        scan?.dispose()
        scan = null
        message = text
        render()
    }

    fun stopPending() {
        stopScan()
        queue.rows.filter { it.state == State.WAITING }.forEach { disconnect(it.address) }
        queue.rows.filter { it.state == State.CONNECTING }.forEach { disconnect(it.address) }
    }

    fun stopScan() = finishScan("已停止搜索")

    private fun advance() {
        val address = queue.next()
        render()
        if (address == null) return
        try {
            val device = bluetooth.deviceFor(results.getValue(address))
            val events = device.status().connectedState()
                .skip(1) // 忽略尚未开始连接时的初始 false
                .timeout(Observable.timer(18, TimeUnit.SECONDS)) { Observable.never<Long>() }
                .observeOn(AndroidSchedulers.mainThread())
            sessions[address] = events.subscribe({ ready ->
                if (ready) {
                    queue.update(address, State.READY)
                    advance()
                } else failed(address)
            }, { failed(address) })
            device.connect()
        } catch (_: Exception) {
            failed(address)
        }
    }

    private fun failed(address: String) {
        val connected = queue.rows.any { it.address == address && it.state == State.READY }
        disconnect(address, if (connected) State.DISCONNECTED else State.FAILED)
    }

    fun retry(address: String) {
        if (address !in results || address in sessions) return
        queue.update(address, State.WAITING)
        advance()
    }

    fun disconnect(address: String, state: State = State.DISCONNECTED) {
        runner?.disconnected(address)
        sessions.remove(address)?.dispose()
        bluetooth.release(address)
        queue.update(address, state)
        advance()
    }

    fun disconnectAll(reason: String = "") {
        scan?.dispose()
        scan = null
        runner?.stop("连接中断")
        sessions.values.forEach { it.dispose() }
        sessions.clear()
        bluetooth.releaseAll()
        results.clear()
        queue.clear()
        message = reason
        render()
    }

    override fun onCleared() {
        loading.dispose()
        disconnectAll()
    }
}
