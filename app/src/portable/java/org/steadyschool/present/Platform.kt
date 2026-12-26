package org.steadyschool.present

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.unit.dp

@Composable
fun Routes(render: @Composable (Page, (Page) -> Unit) -> Unit) {
    var current by rememberSaveable { mutableStateOf(Page.Home) }
    BackHandler(current != Page.Home) { current = Page.Home }
    Crossfade(current, label = "Page") { render(it) { page -> current = page } }
}

@Composable
fun Plot(values: List<Int>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(108.dp)) {
        val slot = size.width / values.size
        values.forEachIndexed { index, percent ->
            val h = size.height * percent / 100f
            drawRoundRect(color.copy(alpha = .09f), Offset(slot * (index + .2f), 0f),
                Size(slot * .6f, size.height), CornerRadius(7.dp.toPx()))
            drawRoundRect(color, Offset(slot * (index + .2f), size.height - h),
                Size(slot * .6f, h), CornerRadius(7.dp.toPx()))
        }
    }
}
fun cancelReminders(context: Context) = Unit
@Composable fun ReminderOption() = Unit
