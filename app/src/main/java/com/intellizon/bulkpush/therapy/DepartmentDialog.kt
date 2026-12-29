package com.intellizon.bulkpush.therapy

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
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

@SuppressLint("SetTextI18n")
internal fun showDepartmentDialog(
    context: Context,
    department: String,
    plans: List<Plan>,
    initial: List<Plan>,
    save: (Set<String>) -> Unit
) {
    val selection = DepartmentSelection(plans, initial)
    val ui = DialogDepartmentBinding.inflate(LayoutInflater.from(context))
    val dialog = AlertDialog.Builder(context)
        .setTitle("$department · 选择方案")
        .setView(ui.root)
        .setNeutralButton("取消", null)
        .setPositiveButton("确认") { _, _ -> save(selection.codes) }
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    dialog.show()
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
        selection.reset(department)
        ui.query.text.clear()
        ui.selectedOnly.isChecked = true
        refresh()
    }
    refresh()
}
