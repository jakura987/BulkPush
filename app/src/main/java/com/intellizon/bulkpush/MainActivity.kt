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
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import com.intellizon.bulkpush.databinding.ActivityMainBinding
import com.intellizon.bulkpush.databinding.ItemDeviceBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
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
    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showSearch(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ViewCompat.setOnApplyWindowInsetsListener(ui.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            (ui.searchPage.layoutParams as android.widget.FrameLayout.LayoutParams).apply {
                val margin = bars.top + (6 * resources.displayMetrics.density).toInt()
                if (topMargin != margin) {
                    topMargin = margin
                    ui.searchPage.layoutParams = this
                }
            }
            insets
        }
        onBackPressedDispatcher.addCallback(this, backToHome)
        ContextCompat.registerReceiver(this, bluetoothState,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        showSearch(model.showingSearch)
        model.screen.observe(this, ::render)
        ui.filter.doAfterTextChanged { model.screen.value?.let(::render) }
        ui.setName.setOnClickListener { editPrefix() }
        ui.search.setOnClickListener { startSearch() }
        ui.refresh.setOnClickListener {
            if (model.screen.value?.scanning == true) model.stopScan() else startSearch()
        }
        ui.back.setOnClickListener { showSearch(false) }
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
        ui.push.setOnClickListener { message("批量推送功能尚未接入") }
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
        showSearch(true)
        model.search(prefix)
    }

    private fun showSearch(show: Boolean) {
        model.showingSearch = show
        backToHome.isEnabled = show
        ui.home.isVisible = !show
        ui.searchPage.isVisible = show
    }

    @SuppressLint("SetTextI18n")
    private fun render(screen: MainViewModel.Screen) {
        val connected = screen.rows.filter { it.state == State.READY }
        val count = connected.size
        ui.connected.text = if (count == 0) "无已连接设备" else
            "已连接 $count 台\n" + connected.joinToString("\n") { it.name }
        ui.count.text = "已连接设备：$count 台"
        ui.refresh.text = if (screen.scanning) "停止搜索" else "搜索设备"
        ui.progress.visibility = if (screen.scanning) View.VISIBLE else View.INVISIBLE
        ui.summary.text = "名称前缀：$prefix    ${screen.message}"
        ui.devices.removeAllViews()
        val query = ui.filter.text.toString().trim()
        for (row in screen.rows) {
            if (!row.name.contains(query, true) && !row.address.contains(query, true)) continue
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
    }

    override fun onStop() {
        if (!isChangingConfigurations && model.screen.value?.scanning == true) model.stopScan()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(bluetoothState)
        super.onDestroy()
    }

    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
