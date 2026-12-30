package com.intellizon.bulkpush

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import com.intellizon.bulkpush.databinding.PushHeaderBinding
import com.intellizon.bulkpush.databinding.DialogBatchBinding
import com.intellizon.bulkpush.therapy.BatchStatus
import com.intellizon.bulkpush.databinding.ActivityMainBinding
import com.intellizon.bulkpush.databinding.ItemDeviceBinding
import com.intellizon.bulkpush.therapy.PlanPanel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private lateinit var panel: PlanPanel
    private lateinit var ui: ActivityMainBinding
    private val model by viewModels<MainViewModel>()
    private val prefs by lazy { getSharedPreferences("bluetooth", MODE_PRIVATE) }
    private val prefix get() = prefs.getString("prefix", "cc") ?: "cc"
    private val required = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPermissions()) startSearch()
        else message("请在应用设置中允许附近设备或位置权限")
    }
    private val enable = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startSearch() else message("蓝牙未开启")
    }
    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF ->
                    model.disconnectAll("蓝牙已关闭")
            }
        }
    }
    private val backToDevices = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = panel.goBack()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ViewCompat.setOnApplyWindowInsetsListener(ui.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        onBackPressedDispatcher.addCallback(this, backToDevices)
        ContextCompat.registerReceiver(this, bluetoothState,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        ui.setName.text = "名称前缀 · $prefix"
        panel = PlanPanel(ui, model, this, ::renderPush)
        model.screen.observe(this, ::render)
        ui.setName.setOnClickListener { editPrefix() }
        ui.refresh.setOnClickListener {
            if (model.screen.value?.scanning == true) model.stopScan() else startSearch()
        }
        ui.backToDevices.setOnClickListener { panel.goBack() }
        ui.disconnect.setOnClickListener {
            val screen = model.screen.value ?: return@setOnClickListener
            val count = screen.rows.count { it.state == State.READY }
            model.disconnectAll()
            message(when {
                count > 0 -> "已断开 $count 台设备"
                screen.scanning || screen.rows.any { it.state == State.CONNECTING } -> "已停止搜索和连接"
                else -> "当前没有连接的设备"
            })
        }
        ui.push.setOnClickListener {
            model.selection()?.let { selectDevices(it) }
        }
        model.batch.observe(this) {
            renderPush()
            renderBatch(it)
        }
    }

    private fun editPrefix() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
            setText(prefix)
            selectAll()
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("设置自动连接前缀")
            .setMessage("仅自动连接名称以此前缀开头的设备")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = input.text.toString().trim()
            if (value.isEmpty()) {
                input.error = "请输入设备名称前缀"
                return@setOnClickListener
            }
            if (value != prefix) model.stopPending()
            prefs.edit().putString("prefix", value).apply()
            ui.setName.text = "名称前缀 · $value"
            model.screen.value?.let(::render)
            dialog.dismiss()
            message("已保存：$value")
        }
    }

    private fun hasPermissions() = required.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    private fun startSearch() {
        if (!hasPermissions()) return permissions.launch(required)
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
            ?: return message("此设备不支持蓝牙")
        if (!adapter.isEnabled) return enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        if (Build.VERSION.SDK_INT < 31 && !LocationManagerCompat.isLocationEnabled(
                getSystemService(LocationManager::class.java))) {
            message("请开启定位服务后重新搜索")
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }
        panel.showDevices()
        model.search(prefix)
    }

    @SuppressLint("SetTextI18n")
    private fun render(screen: MainViewModel.Screen) {
        val connected = screen.rows.filter { it.state == State.READY }
        val count = connected.size
        renderPush()
        ui.count.text = "$count 台在线"
        ui.devicesTab?.text = if (count > 0) "设备管理 · $count" else "设备管理"
        ui.refresh.text = if (screen.scanning) "停止搜索" else "搜索设备"
        ui.progress.visibility = if (screen.scanning) View.VISIBLE else View.INVISIBLE
        ui.summary.text = screen.message.ifBlank { "搜索后自动连接名称以 $prefix 开头的子机" }
        ui.devices.removeAllViews()
        for (row in screen.rows) {
            val item = ItemDeviceBinding.inflate(layoutInflater, ui.devices, false)
            item.name.text = row.name
            item.address.text = row.address
            item.status.text = row.state.label
            item.action.text = when (row.state) {
                State.READY -> "断开"
                State.WAITING, State.CONNECTING -> "取消"
                else -> "重新连接"
            }
            item.action.setOnClickListener {
                when (row.state) {
                    State.FAILED, State.DISCONNECTED -> if (hasPermissions()) model.retry(row.address) else startSearch()
                    else -> model.disconnect(row.address)
                }
            }
            ui.devices.addView(item.root)
        }
        ui.emptyDevices.isVisible = screen.rows.isEmpty()
        ui.emptyDevices.text = if (screen.scanning) "正在搜索附近的子机…" else "暂无设备，点击「搜索设备」开始连接"
    }

    private fun readyDevices() = model.screen.value?.rows.orEmpty().filter { it.state == State.READY }

    @SuppressLint("SetTextI18n")
    private fun renderPush() {
        if (!::panel.isInitialized) return
        backToDevices.isEnabled = model.showingDetails || (ui.planPanel != null && model.devicesTab)
        val department = model.department
        val count = department?.let { model.departmentPlans(it).size } ?: 0
        ui.setName.isEnabled = !model.busy
        ui.disconnect.isEnabled = !model.busy
        ui.refresh.isEnabled = !model.busy
        ui.push.isEnabled = !model.busy && (if (department == null) panel.selected != null else count > 0)
        ui.push.text = when {
            model.busy -> "推送中…"
            department != null -> "批量推送$department（$count 个方案）"
            else -> "推送并保存"
        }
    }

    @SuppressLint("SetTextI18n")
    private fun selectDevices(selection: MainViewModel.Selection) {
        val devices = readyDevices()
        if (devices.isEmpty()) {
            panel.showDevices()
            return message("请先搜索并连接子机")
        }
        val checked = BooleanArray(devices.size)
        val plans = selection.plans
        val header = PushHeaderBinding.inflate(layoutInflater)
        header.title.text = "${selection.title} · 选择子机（可多选）"
        val scope = if (selection.department == null) {
            val plan = plans.single()
            "${plan.code} · ${plan.channels.size} 通道 · ${plan.detail.maxTime()} 分钟"
        } else {
            val low = plans.count { it.low }
            "每台保存全部 ${plans.size} 个方案（低频 $low，中频 ${plans.size - low}）"
        }
        val fallback = plans.filter { it.fallback.isNotEmpty() }
        header.warning.isVisible = fallback.isNotEmpty()
        if (fallback.isNotEmpty()) {
            header.warning.text = "以下通道使用默认部位描述（索引 0）\n" +
                fallback.joinToString("、") { "${it.code}（${it.fallback.joinToString("、")}）" }
        }
        val dialog = AlertDialog.Builder(this)
            .setCustomTitle(header.root)
            .setMultiChoiceItems(devices.map { if (ui.planPanel == null) "${it.name}    ${it.address}" else "${it.name}\n${it.address}" }.toTypedArray(), checked, null)
            .setNegativeButton("取消", null)
            .setNeutralButton("全选", null)
            .setPositiveButton("推送") { _, _ ->
                val selected = devices.filterIndexed { i, _ -> checked[i] }
                if (!hasPermissions() || !model.sendSelection(selection, selected)) {
                    message("方案、连接或权限已变化，未开始推送，请重新选择")
                }
            }.show()
        fun refresh() {
            val count = checked.count { it }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text = if (count == devices.size) "清空" else "全选"
            header.summary.text = "$scope · 已选 $count 台"
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = count > 0
        }
        dialog.listView.setOnItemClickListener { list, _, i, _ ->
            checked[i] = (list as android.widget.ListView).isItemChecked(i)
            refresh()
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            checked.fill(!checked.all { it })
            checked.indices.forEach { i -> dialog.listView.setItemChecked(i, checked[i]) }
            refresh()
        }
        refresh()
    }

    private var batchContent: DialogBatchBinding? = null
    private var batchDialog: AlertDialog? = null

    private fun renderBatch(status: BatchStatus?) {
        if (status == null) {
            batchDialog?.dismiss()
            batchDialog = null
            batchContent = null
            return
        }
        val content = batchContent ?: DialogBatchBinding.inflate(layoutInflater).also { batchContent = it }
        content.summary.text = status.summary
        content.progress.max = status.total
        content.progress.progress = status.confirmed
        content.rows.text = status.rows
        val dialog = batchDialog ?: AlertDialog.Builder(this)
            .setTitle(status.title)
            .setView(content.root)
            .setCancelable(false)
            .setPositiveButton("完成", null)
            .show().also { batchDialog = it }
        dialog.setTitle(status.title)

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            text = if (status.busy) "停止推送" else "完成"
            setOnClickListener {
                if (status.busy) model.stopBatch() else model.dismissBatch()
            }
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations && model.screen.value?.scanning == true) model.stopScan()
        super.onStop()
    }

    override fun onDestroy() {
        batchDialog?.dismiss()
        unregisterReceiver(bluetoothState)
        super.onDestroy()
    }

    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
