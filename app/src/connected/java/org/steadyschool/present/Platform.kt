package org.steadyschool.present

import android.Manifest
import android.app.*
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import androidx.work.*
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

@Composable
fun Routes(render: @Composable (Page, (Page) -> Unit) -> Unit) {
    val controller = rememberNavController()
    NavHost(controller, startDestination = Page.Home.name) {
        Page.entries.forEach { page ->
            composable(page.name) {
                render(page) { target ->
                    if (target != page) controller.navigate(target.name) {
                        popUpTo(Page.Home.name)
                        launchSingleTop = true
                    }
                }
            }
        }
    }
}

@Composable
fun Plot(values: List<Int>) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(values) { producer.runTransaction { columnSeries { series(values) } } }
    CartesianChartHost(
        chart = rememberCartesianChart(rememberColumnCartesianLayer(
            rangeProvider = CartesianLayerRangeProvider.fixed(minY = 0.0, maxY = 100.0))),
        modelProducer = producer,
        scrollState = rememberVicoScrollState(scrollEnabled = false),
        modifier = Modifier.fillMaxWidth().height(108.dp)
    )
}

private const val WORK = "present-follow-up"
private const val CHANNEL = "check-ins"
private const val NOTICE = 83

fun cancelReminders(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(WORK)
    NotificationManagerCompat.from(context).cancel(NOTICE)
}
private fun enableReminders(context: Context) {
    val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    val task = PeriodicWorkRequestBuilder<DeadlineWorker>(24, TimeUnit.HOURS)
        .setConstraints(constraints).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, task)
}

@Composable
fun ReminderOption() {
    val context = LocalContext.current
    val manager = remember(context) { WorkManager.getInstance(context) }
    val work by remember(manager) { manager.getWorkInfosForUniqueWorkFlow(WORK) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val active = work.any { !it.state.isFinished }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) enableReminders(context)
    }
    HorizontalDivider()
    Text("Daily follow-up reminders")
    Hint("Android checks for due work about once a day when connected. Notifications omit student details.")
    OutlinedButton({
        when {
            active -> cancelReminders(context)
            Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> denied = true
            else -> { denied = false; enableReminders(context) }
        }
    }) { Text(if (active) "Turn off reminders" else "Enable reminders") }
    if (denied) Hint("Allow notifications in Android settings to receive reminders.", colors.error)
}

class DeadlineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as PresentApp
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Follow-ups", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return Result.success()
        return try {
            if (app.api.hasDeadlines(schoolDay())) {
                val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notice = NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_reminder).setContentTitle("Present")
                    .setContentText("You have school follow-ups to review.")
                    .setContentIntent(open).setAutoCancel(true).build()
                manager.notify(NOTICE, notice)
            } else manager.cancel(NOTICE)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: AccessLost) {
            cancelReminders(app)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
