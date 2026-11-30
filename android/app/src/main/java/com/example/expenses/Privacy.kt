package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** شاشة شفافية: إيه اللي اتحفظ من رسايلك ومين بيشوفه. */
@Composable
fun PrivacyCard(mine: List<Tx>, local: Boolean) {
    val bySender = mine.groupBy { it.sender }.map { it.key to it.value.size }.sortedByDescending { it.second }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👁 إيه اللي بيتقري من رسايلك", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp))
            InfoDot("الشفافية", "هنا الجهات اللي عمليات محفوظة منها على موبايلك ده، وعددها.")
        }
        Text("عمليات محفوظة على الجهاز ده: ${mine.size} من ${bySender.size} جهة.", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 6.dp))
        bySender.take(10).forEach { (s, n) -> Text("• $s: $n", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp)) }
        Text(
            if (local) "أنت في الوضع المحلي: العمليات على جهازك بس ومفيش حاجة بتترفع للسيرفر."
            else "حسابك مسجل: نص كل عملية محفوظة (المبلغ والمرسل والرقم والنص) بيترفع للسيرفر مع المزامنة، والأدمن بيقدر يشوف بيانات عملياتك. لو مش عايز ده، استخدم الوضع المحلي.",
            fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(top = 8.dp)
        )
    }
}
