package id.couplemood

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class MoodWidget(private val wide: Boolean = false) : GlanceAppWidget() {
    override val sizeMode =
        SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 55.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repository.get(context)
        withContext(Dispatchers.IO) { repo.widgetState() }
        provideContent {
            val state by repo.ui.collectAsState()
            WidgetContent(state, wide || LocalSize.current.height < 100.dp)
        }
    }

    suspend fun updateAllWidgets(context: Context) {
        updateAll(context)
        WideMoodWidget().updateAll(context)
    }
}

class WideMoodWidget : MoodWidget(true)

class SquareReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MoodWidget()
}

class WideReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WideMoodWidget()
}

@Composable
private fun WidgetContent(state: UiState, wide: Boolean) {
    val mood = state.latest?.let { Catalog.get(it.mood) }
    val label = if (!state.connected) "Hubungkan pasangan" else mood?.name ?: "Belum ada mood"
    val time = state.latest?.let { displayTime(it.at) } ?: "Ketuk untuk membuka"
    val modifier =
        GlanceModifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .cornerRadius(26.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp)
    if (wide)
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.connected) mood?.emoji ?: "♡" else "♡",
                style = TextStyle(fontSize = 34.sp, color = ColorProvider(Color(0xFFE2C48D))),
            )
            Spacer(GlanceModifier.width(14.dp))
            Column {
                Text(
                    label,
                    style =
                        TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ColorProvider(Color.White),
                        ),
                    maxLines = 1,
                )
                Text(
                    if (state.demo) "DEMO · $time" else time,
                    style = TextStyle(fontSize = 11.sp, color = ColorProvider(Color(0xFFB8B6BE))),
                    maxLines = 1,
                )
            }
        }
    else
        Column(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (state.connected) mood?.emoji ?: "♡" else "♡",
                style = TextStyle(fontSize = 42.sp, color = ColorProvider(Color(0xFFE2C48D))),
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                label,
                style =
                    TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ColorProvider(Color.White),
                    ),
                maxLines = 2,
            )
            Text(
                if (state.demo) "DEMO · $time" else time,
                style = TextStyle(fontSize = 10.sp, color = ColorProvider(Color(0xFFB8B6BE))),
                maxLines = 2,
            )
            if (state.connected && LocalSize.current.height > 180.dp) {
                Spacer(GlanceModifier.height(12.dp))
                Row(horizontalAlignment = Alignment.CenterHorizontally) {
                    state.slots.forEach {
                        Text(
                            Catalog.get(it).emoji,
                            GlanceModifier.padding(horizontal = 5.dp),
                            style = TextStyle(fontSize = 18.sp),
                        )
                    }
                }
            }
        }
}
