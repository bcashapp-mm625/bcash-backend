package com.example.expenses

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

/** نفس الضغطة بالظبط، بس قارئ الشاشة (TalkBack) يعرف إنها زرار/تبويب وهل هو مختار. */
internal fun Modifier.tap(role: Role = Role.Button, selected: Boolean? = null, enabled: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(enabled = enabled, role = role, onClick = onClick).let { m -> if (selected == null) m else m.semantics { this.selected = selected } }

@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.tapOrHold(onLong: () -> Unit, onClick: () -> Unit): Modifier =
    combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLong, onLongClickLabel = "امسح")
