package com.example.expenses

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class A11yAndSplitTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun role(r: Role) = SemanticsMatcher("role $r") { SemanticsProperties.Role in it.config && it.config[SemanticsProperties.Role] == r }
    private fun sel(v: Boolean) = SemanticsMatcher("selected $v") { SemanticsProperties.Selected in it.config && it.config[SemanticsProperties.Selected] == v }

    @Test fun tabsPillsAndButtonsAnnounceRoleAndState() {
        rule.setContent {
            Column {
                TabItem("🏠", "الرئيسية", true) {}
                TabItem("💬", "الرسائل", false) {}
                Pill("شهر", true) {}
                Pill("سنة", false) {}
                SoftBtn("تأكيد", androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color.Black) {}
            }
        }
        rule.onNodeWithText("الرئيسية").assert(role(Role.Tab)).assert(sel(true))
        rule.onNodeWithText("الرسائل").assert(role(Role.Tab)).assert(sel(false))
        rule.onNodeWithText("شهر").assert(role(Role.Button)).assert(sel(true))
        rule.onNodeWithText("سنة").assert(role(Role.Button)).assert(sel(false))
        rule.onNodeWithText("تأكيد").assert(role(Role.Button))
    }

    @Test fun friendNamesAreCleanedAndDeduped() {
        assertEquals(listOf("أحمد", "منى", "Sara"), Tools.friendNames("أحمد, منى،أحمد\nSara, sara ,"))
        assertEquals(emptyList<String>(), Tools.friendNames(" , ،\n"))
    }

    @Test fun splitDebtsAreOneOwedToMePerFriend() {
        val d = Tools.splitDebts(listOf("أحمد", "منى"), 125.5, "تقسيم فاتورة", 1000L)
        assertEquals(2, d.size)
        assertEquals(setOf(1000L, 1001L), d.map { it.id }.toSet())
        assertEquals(true, d.all { it.owedToMe && !it.paid && it.amount == 125.5 && it.due == 0L })
        assertEquals(emptyList<Debt>(), Tools.splitDebts(listOf("أحمد"), 0.0, "x", 1L))
        assertEquals(emptyList<Debt>(), Tools.splitDebts(emptyList(), 50.0, "x", 1L))
        val (per, _) = Tools.split(300.0, 3, 10.0)
        assertEquals(110.0, per, 0.001)
    }
}
