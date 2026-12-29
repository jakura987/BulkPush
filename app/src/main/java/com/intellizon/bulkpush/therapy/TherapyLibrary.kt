package com.intellizon.bulkpush.therapy

import android.content.Context
import com.google.gson.Gson
import com.intellizon.bulkpush.communication.operation.ChannelBodyPartRepository
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.Reader
import javax.inject.Inject
import javax.inject.Singleton

/** 编号用于检索和保存科室分组，子机接收的名称和参数直接来自一代内置方案。 */
class Plan(val code: String, val detail: TherapyDetail, val departments: List<String>) {
    val low = detail.mode == TherapyMode.LOW_FREQUENCY
    val band = if (low) "低频" else "中频"
    val title = detail.name.removePrefix("$band-")
    val channels = listOfNotNull(
        detail.channelA.takeIf { detail.hasChannelA },
        detail.channelB.takeIf { detail.hasChannelB },
        detail.channelC.takeIf { detail.hasChannelC },
        detail.channelD.takeIf { detail.hasChannelD }
    )
    val fallback = channels.filter {
        ChannelBodyPartRepository.getIndexByDescription(it.partDescription.orEmpty()) == null
    }.map { 'A' + (it.channelName - 1) }

    fun matchesDepartment(department: String?) = department == null || department in departments

    fun matches(text: String) = detail.name.contains(text, true) || code.contains(text, true)
}

@Singleton
class TherapyLibrary @Inject constructor(@ApplicationContext context: Context) {
    private val groups = context.getSharedPreferences("department_plans", Context.MODE_PRIVATE)

    private val custom = context.getSharedPreferences("custom_presets", Context.MODE_PRIVATE)
    val customNames get() = custom.all.keys.sorted()

    fun departmentPlans(name: String): List<Plan> {
        val source = if (custom.contains(name)) custom else groups
        return plans.wholeDepartment(name, source.getStringSet(name, null))
    }

    fun saveCustom(previous: String?, name: String, codes: Set<String>) {
        require(codes.isNotEmpty() && plans.count { it.code in codes } == codes.size)
        val edit = custom.edit()
        if (previous != null && previous != name) edit.remove(previous)
        edit.putStringSet(name, codes.toSet()).apply()
    }

    fun deleteCustom(name: String) = custom.edit().remove(name).apply()

    fun saveDepartment(name: String, codes: Set<String>) {
        require(codes.isNotEmpty() && plans.count { it.code in codes } == codes.size)
        val defaults = plans.wholeDepartment(name).map { it.code }.toSet()
        groups.edit().apply {
            if (codes == defaults) remove(name) else putStringSet(name, codes.toSet())
        }.apply()
    }

    val plans by lazy {
        readPlans { context.assets.open(it).bufferedReader() }
    }
}

internal fun readPlans(open: (String) -> Reader): List<Plan> {
    val gson = Gson()
    val low = open("low_frequency.json").use { gson.fromJson(it, Array<LowFreqTherapyDto>::class.java) }.map {
        require(it.mode == TherapyMode.LOW_FREQUENCY && it.channels.size in 1..4)
        Plan("L" + it.index.toString().padStart(3, '0'), it.toTherapyDetail(), it.departments.orEmpty())
    }
    val middle = open("middle_frequency.json").use { gson.fromJson(it, Array<MiddleFreqTherapyDto>::class.java) }.map {
        Plan("M" + it.index.toString().padStart(3, '0'), it.toTherapyDetail(), it.departments.orEmpty())
    }
    val plans = low + middle
    require(plans.distinctBy { it.code }.size == plans.size)
    return plans
}
