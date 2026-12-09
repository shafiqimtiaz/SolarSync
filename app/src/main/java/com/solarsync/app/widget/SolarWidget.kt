package com.solarsync.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.LocalContext
import android.content.Intent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.solarsync.app.MainActivity
import com.solarsync.app.domain.formatCount
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import com.solarsync.app.ui.theme.DarkSurface
import com.solarsync.app.ui.theme.SolarOrange
import com.solarsync.app.ui.theme.TextPrimary
import com.solarsync.app.ui.theme.TextSecondary
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun repository(): SensorRepository
    fun settings(): SettingsRepository
}

data class WidgetData(val steps: Int, val goal: Int, val avgHeartRate: Int, val battery: Int?)

/** 2x2 home-screen widget: today's steps as a ring, average heart rate and watch battery. */
class SolarWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val repository = entry.repository()
        val stats = repository.getTodayStats()
        val battery = repository.batteryLevel.value ?: repository.getLatestBattery().first()?.percent
        val data = WidgetData(stats.totalSteps, entry.settings().stepGoal.value, stats.avgHeartRate.toInt(), battery)
        provideContent { GlanceTheme { WidgetContent(data) } }
    }

    companion object {
        /** Redraws every placed widget; safe to call when there is none. */
        suspend fun refresh(context: Context) {
            runCatching { SolarWidget().updateAll(context) }
        }
    }
}

class SolarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SolarWidget()
}

@androidx.compose.runtime.Composable
private fun WidgetContent(data: WidgetData) {
    val primary = ColorProvider(TextPrimary)
    val secondary = ColorProvider(TextSecondary)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ColorProvider(DarkSurface))
            .cornerRadius(24.dp)
            .padding(10.dp)
            .clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(84.dp)) {
            Image(
                provider = ImageProvider(ringBitmap(data.steps / data.goal.coerceAtLeast(1).toFloat())),
                contentDescription = "${formatCount(data.steps)} of ${formatCount(data.goal)} steps",
                modifier = GlanceModifier.size(84.dp)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    formatCount(data.steps),
                    style = TextStyle(color = primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                )
                Text("steps", style = TextStyle(color = secondary, fontSize = 11.sp))
            }
        }
        Spacer(GlanceModifier.size(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (data.avgHeartRate > 0) "${data.avgHeartRate} bpm" else "-- bpm",
                style = TextStyle(color = primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(GlanceModifier.width(10.dp))
            Text(
                data.battery?.let { "$it%" } ?: "--%",
                style = TextStyle(color = secondary, fontSize = 12.sp)
            )
        }
    }
}

/** Progress ring drawn into a bitmap, since Glance has no canvas. */
private fun ringBitmap(progress: Float): Bitmap {
    val size = 320
    val stroke = 26f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val rect = RectF(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = SolarOrange.copy(alpha = 0.2f).toArgb()
    }
    canvas.drawArc(rect, 0f, 360f, false, paint)
    paint.color = SolarOrange.toArgb()
    val sweep = 360f * progress.coerceIn(0f, 1f)
    if (sweep > 0f) canvas.drawArc(rect, -90f, sweep.coerceAtLeast(1f), false, paint)
    return bitmap
}
