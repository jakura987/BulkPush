package com.intellizon.bulkpush.therapy

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.SystemClock
import android.view.ViewConfiguration
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import com.google.android.material.button.MaterialButton
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.LifecycleOwner
import com.intellizon.bulkpush.MainViewModel
import com.intellizon.bulkpush.R
import com.intellizon.bulkpush.databinding.ActivityMainBinding
import com.intellizon.bulkpush.databinding.ItemPlanBinding
import com.intellizon.bulkpush.entity.Waveform

@SuppressLint("SetTextI18n")
class PlanPanel(
    private val ui: ActivityMainBinding,
    private val model: MainViewModel,
    owner: LifecycleOwner,
    private val onChange: () -> Unit
) {
    private val context = ui.root.context
    private val compact = ui.planPanel != null
    private val accent = Color.parseColor("#00786F")
    private val muted = Color.parseColor("#5B707B")

    private var items = emptyList<Plan>()
    private var lastTapCode: String? = null
    private var lastTapTime = 0L
    var selected: Plan? = null
        private set
    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView?.let { ItemPlanBinding.bind(it) }
                ?: ItemPlanBinding.inflate(LayoutInflater.from(context), parent, false)
            val plan = items[position]
            row.name.text = plan.title
            row.meta.text = "${plan.code}    ·    ${plan.channels.size} 通道    ·    ${plan.detail.maxTime()} 分钟"
            badge(row.type, plan)
            row.root.setBackgroundResource(if (plan == selected) R.drawable.selected else 0)
            row.root.isSelected = plan == selected
            return row.root
        }
    }

    init {
        ui.plansTab?.setOnClickListener { goBack() }
        ui.devicesTab?.setOnClickListener { showDevices() }
        renderPanels()
        ui.plans.adapter = adapter
        ui.plans.emptyView = ui.empty
        ui.plans.setOnItemClickListener { _, _, pos, _ ->
            val plan = items[pos]
            val now = SystemClock.uptimeMillis()
            val doubleTap = lastTapCode == plan.code && now - lastTapTime <= ViewConfiguration.getDoubleTapTimeout()
            lastTapCode = if (doubleTap) null else plan.code
            lastTapTime = now
            if (doubleTap) model.showingDetails = true
            else if (plan != selected) model.showingDetails = false
            choose(plan)
        }
        ui.bandFilter.setOnClickListener {
            dropdown(it, "全部", listOf("低频", "中频"), model.band) { band ->
                model.band = band
                if (band == null) model.department = null
                filter(clearQuery = band == null)
            }
        }
        ui.addPreset.setOnClickListener { editGroup(null) }
        ui.departmentFilter.setOnClickListener {
            val departments = model.plans.value.orEmpty().flatMap { plan -> plan.departments }.distinct()
            dropdown(it, "全部科室", departments, model.department, model.customNames) { dept ->
                if (dept == null) {
                    model.department = null
                    filter(clearQuery = true)
                } else editGroup(dept)
            }
        }
        ui.query.doAfterTextChanged { filter() }
        model.plans.observe(owner) {
            ui.addPreset.isEnabled = it.isNotEmpty()
            filter()
        }
    }

    private fun editGroup(previous: String?) {
        val plans = model.plans.value.orEmpty()
        if (plans.isEmpty()) return
        val custom = model.customNames
        showDepartmentDialog(
            context, previous, plans, previous?.let(model::departmentPlans).orEmpty(), custom,
            delete = { name ->
                model.deleteCustom(name)
                filter()
            },
            save = { name, codes ->
                model.saveGroup(previous, name, codes)
                filter(clearQuery = true)
            }
        )
    }

    private fun badge(view: TextView, plan: Plan) {
        view.text = plan.band
        view.setTextColor(if (plan.low) accent else Color.parseColor("#5B4AA4"))
        view.setBackgroundResource(if (plan.low) R.drawable.accent_tag else R.drawable.mid_tag)
    }

    private fun dropdown(anchor: View, reset: String, options: List<String>, current: String?, custom: List<String> = emptyList(), select: (String?) -> Unit) {
        ui.query.clearFocus()
        PopupMenu(context, anchor).apply {
            androidx.core.view.MenuCompat.setGroupDividerEnabled(menu, true)
            (listOf(null) + options + custom).forEachIndexed { index, value ->
                menu.add(if (index > options.size) 1 else 0, index, index, value ?: reset).apply {
                    isCheckable = true
                    isChecked = value == current
                    setOnMenuItemClickListener {
                        select(value)
                        true
                    }
                }
            }
            show()
        }
    }

    private fun styleFilter(button: MaterialButton, label: String, active: Boolean) {
        button.text = label
        button.isSelected = active
        button.backgroundTintList = ColorStateList.valueOf(if (active) accent else Color.TRANSPARENT)
        button.setTextColor(if (active) Color.WHITE else muted)
        button.iconTint = button.textColors
    }

    private fun filter(clearQuery: Boolean = false) {
        if (clearQuery && ui.query.text.isNotEmpty()) {
            ui.query.text.clear() // doAfterTextChanged 会按新条件刷新列表
            return
        }
        lastTapCode = null
        val all = model.plans.value ?: return
        val query = ui.query.text.toString().trim()
        val group = model.department?.let(model::departmentPlans) ?: all
        items = group.filter { (model.band == null || it.band == model.band) && it.matches(query) }
        styleFilter(ui.bandFilter, model.band ?: "全部", model.band != null || model.department == null)
        styleFilter(ui.departmentFilter, model.department ?: "全部科室", model.department != null)
        ui.total.text = "${items.size} 个方案"
        ui.empty.text = if (all.isEmpty()) "方案库加载失败" else "没有匹配的方案"
        val current = items.find { it.code == model.chosenPlan }
        if (current == null) model.showingDetails = false
        choose(current ?: items.firstOrNull())
        ui.plans.setSelection(0)
    }

    fun goBack() = switchPanel(false)

    fun showDevices() = switchPanel(compact)

    private fun switchPanel(devices: Boolean) {
        lastTapCode = null
        model.showingDetails = false
        model.devicesTab = devices
        ui.query.clearFocus()
        androidx.core.view.ViewCompat.getWindowInsetsController(ui.root)
            ?.hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        renderPanels()
        onChange()
    }

    private fun renderPanels() {
        val devices = compact && model.devicesTab
        ui.planPanel?.isVisible = !devices && !model.showingDetails
        ui.detailPanel.isVisible = !devices && model.showingDetails
        ui.devicePanel.isVisible = devices || (!compact && !model.showingDetails)
        ui.plansTab?.let { styleFilter(it, "方案库", !devices) }
        ui.devicesTab?.let { styleFilter(it, it.text.toString(), devices) }
    }

    private fun choose(plan: Plan?) {
        selected = plan
        if (model.chosenPlan != plan?.code) model.channel = 0
        model.chosenPlan = plan?.code
        adapter.notifyDataSetChanged()
        renderPanels()
        if (plan != null && model.showingDetails) {
            badge(ui.band, plan)
            ui.code.text = plan.code
            ui.planTitle.text = plan.title
            ui.duration.text = "${plan.channels.size} 通道     /     ${plan.detail.maxTime()} 分钟"
            ui.details.scrollTo(0, 0)
            showChannel(plan, model.channel)
        }
        onChange()
    }

    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).toInt()

    private fun showChannel(plan: Plan, index: Int) {
        model.channel = index
        ui.channels.removeAllViews()
        plan.channels.forEachIndexed { i, channel ->
            val tab = TextView(context).apply {
                text = "通道 " + ('A' + (channel.channelName - 1))
                setTextColor(if (i == index) accent else muted)
                textSize = 16f
                gravity = Gravity.CENTER
                setBackgroundResource(if (i == index) R.drawable.selected else 0)
                setOnClickListener { showChannel(plan, i) }
            }
            if (compact) {
                tab.textSize = 14f
                ui.channels.addView(tab, LinearLayout.LayoutParams(0, dp(48), 1f))
            } else ui.channels.addView(tab, dp(80), dp(44))
        }
        val c = plan.channels[index]
        ui.metrics.removeAllViews()
        fun metric(title: String, value: String) {
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(if (compact) 8 else 16), dp(13), dp(4), dp(13))
                addView(TextView(context).apply { text = title; textSize = 15f; setTextColor(muted) })
                addView(TextView(context).apply {
                    text = value
                    textSize = if (compact) 16f else 19f
                    setPadding(0, dp(4), 0, 0)
                    setTextColor(Color.parseColor("#142F3B"))
                    setTypeface(null, Typeface.BOLD)
                })
            }
            ui.metrics.addView(cell, GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        metric("波形", when (c.waveform) {
            Waveform.BIPHASIC_SQUARE -> "双相方波"
            Waveform.UNIPHASIC_SQUARE -> "单相方波"
            else -> "波形 ${c.waveform}"
        })
        metric("时长", "${c.totalTime} 分钟")
        metric("工作 / 休息", "${c.sustainTime ?: 0} / ${c.restTime ?: 0} 秒")
        if (plan.low) {
            metric("频率", "${c.frequencyMin} Hz")
            metric("脉宽", "${c.width} μs")
            metric("波升 / 波降", "${c.riseTime ?: 0} / ${c.fallTime ?: 0} ms")
        } else {
            metric("频率 A", "${c.frequencyMin} Hz")
            metric("频率 B", "${c.frequencyMax} Hz")
            metric("频差周期", "${plan.detail.frequencyShift} 秒")
        }
        ui.part.text = c.partDescription
        ui.fallback.isVisible = plan.fallback.isNotEmpty()
        ui.fallback.text = "通道 ${plan.fallback.joinToString("、")} 的描述未匹配到索引，子机将使用默认部位描述。"
    }
}
