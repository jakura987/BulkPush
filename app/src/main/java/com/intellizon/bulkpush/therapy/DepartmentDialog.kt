package com.intellizon.bulkpush.therapy

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.intellizon.bulkpush.databinding.DialogDepartmentBinding

/** 勾选按编号保留，检索、只看已选和全选结果均不改动隐藏项。 */
internal class DepartmentSelection(private val plans: List<Plan>, initial: List<Plan>) {
    val codes = initial.mapTo(linkedSetOf()) { it.code }
    private val ordered = plans.sortedBy { it.code !in codes }

    fun visible(query: String, selectedOnly: Boolean) = ordered.filter {
        (!selectedOnly || it.code in codes) && it.matches(query.trim())
    }

    fun setChecked(rows: List<Plan>, checked: Boolean) {
        rows.forEach { if (checked) codes.add(it.code) else codes.remove(it.code) }
    }

    fun reset(department: String) {
        codes.clear()
        setChecked(plans.wholeDepartment(department), true)
    }
}

internal fun presetNameError(name: String, previous: String?, reserved: Collection<String>): String? = when {
    name.isBlank() -> "请输入预设名称"
    name == "全部科室" || name == "全部" -> "请换一个预设名称"
    reserved.any { it != previous && it.equals(name, ignoreCase = true) } -> "该名称已被使用"
    else -> null
}

@SuppressLint("SetTextI18n")
internal fun showDepartmentDialog(
    context: Context,
    previous: String?,
    plans: List<Plan>,
    initial: List<Plan>,
    customNames: List<String>,
    delete: (String) -> Unit,
    save: (String, Set<String>) -> Unit
) {
    val custom = previous == null || previous in customNames
    val selection = DepartmentSelection(plans, initial)
    val ui = DialogDepartmentBinding.inflate(LayoutInflater.from(context))
    ui.presetName.isVisible = custom
    ui.deletePreset.isVisible = custom && previous != null
    if (custom) {
        ui.presetName.setText(previous.orEmpty())
        ui.reset.text = "清空已选"
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle(when {
            previous == null -> "新增预设方案"
            custom -> "编辑预设方案"
            else -> "$previous · 选择方案"
        })
        .setView(ui.root)
        .setNeutralButton("取消", null)
        .setPositiveButton("确认", null)
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    dialog.show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val name = if (custom) ui.presetName.text.toString().trim() else requireNotNull(previous)
        if (custom) {
            val error = presetNameError(name, previous, plans.flatMap { it.departments } + customNames)
            if (error != null) {
                ui.presetName.requestFocus()
                ui.presetName.error = error
                return@setOnClickListener
            }
        }
        save(name, selection.codes)
        dialog.dismiss()
    }
    if (custom && previous != null) {
        ui.deletePreset.setOnClickListener {
            AlertDialog.Builder(context)
                .setTitle("删除预设「$previous」？")
                .setMessage("只删除这个分组，方案库和其他分组保持不变。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除") { _, _ ->
                    delete(previous)
                    dialog.dismiss()
                }.show()
        }
    }
    val list = ui.options
    list.emptyView = ui.empty
    var rows = emptyList<Plan>()

    fun updateCount() {
        val size = selection.codes.size
        ui.count.text = "已选 $size 个方案    ·    当前显示 ${rows.size} 个"
        ui.toggle.isEnabled = rows.isNotEmpty()
        ui.toggle.text = if (rows.isNotEmpty() && rows.all { it.code in selection.codes }) "取消全选" else "全选结果"
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = size > 0
    }

    fun refresh() {
        rows = selection.visible(ui.query.text.toString(), ui.selectedOnly.isChecked)
        list.clearChoices()
        list.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_multiple_choice,
            rows.map { "${it.code}    ${it.detail.name}" })
        rows.forEachIndexed { i, plan -> if (plan.code in selection.codes) list.setItemChecked(i, true) }
        updateCount()
    }

    list.setOnItemClickListener { _, _, index, _ ->
        selection.setChecked(listOf(rows[index]), list.isItemChecked(index))
        if (ui.selectedOnly.isChecked) refresh() else updateCount()
    }
    ui.query.doAfterTextChanged { refresh() }
    ui.selectedOnly.setOnCheckedChangeListener { _, _ -> refresh() }
    ui.toggle.setOnClickListener {
        selection.setChecked(rows, rows.any { it.code !in selection.codes })
        refresh()
    }
    ui.reset.setOnClickListener {
        if (custom) selection.codes.clear() else selection.reset(requireNotNull(previous))
        ui.query.text.clear()
        ui.selectedOnly.isChecked = !custom
        refresh()
    }
    refresh()
}
