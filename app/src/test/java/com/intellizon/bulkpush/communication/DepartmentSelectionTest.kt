package com.intellizon.bulkpush.communication

import com.intellizon.bulkpush.therapy.DepartmentSelection
import com.intellizon.bulkpush.therapy.readPlans
import com.intellizon.bulkpush.therapy.wholeDepartment
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DepartmentSelectionTest {
    private val plans = readPlans { File("src/main/assets", it).bufferedReader() }
    private val defaults = plans.wholeDepartment("康复科")
    private val draft = DepartmentSelection(plans, defaults)

    @Test fun opensWithCurrentSelectionFirstAndAllPlansAvailable() {
        assertEquals(118, draft.visible("", false).size)
        assertEquals(defaults, draft.visible("", false).take(30))
        assertEquals(defaults, draft.visible("", true))
        assertEquals(8, draft.visible("中频", true).size)
    }

    @Test fun filteredChangesKeepHiddenSelectionsAndOtherDepartments() {
        draft.setChecked(draft.visible("中频", true), false)
        assertEquals(22, draft.codes.size)
        val other = plans.wholeDepartment("儿科")
        draft.setChecked(draft.visible(" l100 ", false), true)
        assertEquals(23, draft.codes.size)
        assertEquals(listOf("L100"), draft.visible("小儿", true).map { it.code })
        assertEquals(other, plans.wholeDepartment("儿科"))
        assertEquals(defaults, plans.wholeDepartment("康复科"))
    }

    @Test fun savedGroupUsesLibraryOrderAndResetRestoresOriginal() {
        draft.setChecked(draft.visible("", true), false)
        assertTrue(draft.codes.isEmpty())
        draft.setChecked(draft.visible("M018", false), true)
        draft.setChecked(draft.visible("L023", false), true)
        val saved = draft.codes.toSet()
        val group = plans.wholeDepartment("康复科", saved)
        assertEquals(listOf("L023", "M018"), group.map { it.code })
        val reopened = DepartmentSelection(plans, group)
        assertEquals(group, reopened.visible("", true))
        reopened.reset("康复科")
        assertEquals(defaults, plans.wholeDepartment("康复科", reopened.codes))
        assertEquals(group, plans.wholeDepartment("康复科", saved))
    }
}
