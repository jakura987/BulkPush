package com.intellizon.bulkpush

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.intellizon.bulkpush.databinding.ActivityMainBinding
import com.intellizon.bulkpush.therapy.PlanPanel
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PhoneLayoutTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val context = test.targetContext

    // 在原窗口内按手机配置加载实际布局，测试不修改系统设置或连接子机。
    private fun phone(width: Int, height: Int, verify: (ActivityMainBinding) -> Unit) {
        val activity = test.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            lateinit var ui: ActivityMainBinding
            test.runOnMainSync {
                val config = Configuration(activity.resources.configuration).apply {
                    screenWidthDp = width
                    screenHeightDp = height
                    smallestScreenWidthDp = minOf(width, height)
                    densityDpi = 320
                    orientation = if (width < height) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
                }
                val phone = ContextThemeWrapper(activity.createConfigurationContext(config), R.style.Theme_BulkPush)
                ui = ActivityMainBinding.inflate(LayoutInflater.from(phone))
                val parent = FrameLayout(activity)
                parent.addView(ui.root, width * 2, height * 2)
                activity.setContentView(parent)
                val model = ViewModelProvider(activity)[MainViewModel::class.java]
                val panel = PlanPanel(ui, model, activity) {}
                ui.backToDevices.setOnClickListener { panel.goBack() }
                ui.count.text = "0 台在线"
                ui.setName.text = "名称前缀 · cc"
                ui.summary.text = "搜索后自动连接名称以 cc 开头的子机"
                ui.emptyDevices.text = "暂无设备，点击「搜索设备」开始连接"
            }
            waitFor { ui.plans.childCount > 0 }
            verify(ui)
        } finally {
            test.runOnMainSync { activity.finish() }
            test.waitForIdleSync()
        }
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(60) {
            var ready = false
            test.runOnMainSync { ready = condition() }
            if (ready) return
            Thread.sleep(100)
        }
        fail("Phone layout did not settle")
    }

    private fun capture(ui: ActivityMainBinding, name: String) {
        test.waitForIdleSync()
        Thread.sleep(300)
        test.runOnMainSync {
            val image = Bitmap.createBitmap(ui.root.width, ui.root.height, Bitmap.Config.ARGB_8888)
            ui.root.draw(Canvas(image))
            File(context.cacheDir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
        }
    }

    @Test fun portraitTabsAndDetails() = phone(360, 780) { ui ->
        capture(ui, "phone-plans")
        test.runOnMainSync {
            assertTrue(ui.push.isShown && !ui.devicePanel.isShown)
            requireNotNull(ui.devicesTab).performClick()
        }
        waitFor { ui.refresh.isShown && !ui.push.isShown }
        capture(ui, "phone-devices")
        test.runOnMainSync {
            requireNotNull(ui.plansTab).performClick()
            ui.query.setText("L013")
        }
        waitFor { ui.plans.childCount == 1 }
        test.runOnMainSync {
            repeat(2) { ui.plans.performItemClick(ui.plans.getChildAt(0), 0, 0) }
        }
        waitFor { ui.detailPanel.isShown && ui.channels.childCount == 4 }
        capture(ui, "phone-detail")
        test.runOnMainSync {
            assertTrue(ui.channels.getChildAt(3).right <= ui.channels.width)
            ui.backToDevices.performClick()
            assertTrue(ui.push.isShown)
            assertEquals("L013", ui.query.text.toString())
        }
    }

    @Test fun landscapeList() = phone(760, 360) { ui ->
        capture(ui, "phone-land")
        test.runOnMainSync { assertTrue(ui.plans.height >= 120) }
    }
}
