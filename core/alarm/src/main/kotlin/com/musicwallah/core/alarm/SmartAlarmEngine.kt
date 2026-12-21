package com.musicwallah.core.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.model.MusicAlarmConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

private val Context.alarmStore: DataStore<Preferences> by preferencesDataStore(name = "music_wallah_alarms")

@Singleton
class SmartAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    val alarmConfig: Flow<MusicAlarmConfig> = context.alarmStore.data.map { prefs ->
        val raw = prefs[KEY_ALARM] ?: return@map MusicAlarmConfig()
        runCatching { json.decodeFromString<MusicAlarmConfig>(raw) }.getOrDefault(MusicAlarmConfig())
    }

    suspend fun saveAndSchedule(config: MusicAlarmConfig) {
        context.alarmStore.edit { it[KEY_ALARM] = json.encodeToString(config) }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, SmartAlarmReceiver::class.java).apply {
            putExtra(EXTRA_QUERY, config.trackQuery)
            putExtra(EXTRA_FADE_SEC, config.fadeInSeconds)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            config.alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!config.enabled) {
            manager.cancel(pi)
            return
        }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, config.hour)
            set(Calendar.MINUTE, config.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        runCatching {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }.onFailure {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    companion object {
        const val EXTRA_QUERY = "mw_alarm_query"
        const val EXTRA_FADE_SEC = "mw_alarm_fade_sec"
        val KEY_ALARM = stringPreferencesKey("smart_music_alarm_v1")
    }
}

class SmartAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val query = intent.getStringExtra(SmartAlarmScheduler.EXTRA_QUERY) ?: "morning acoustic calm"
        val fadeSec = intent.getIntExtra(SmartAlarmScheduler.EXTRA_FADE_SEC, 30)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(SmartAlarmScheduler.EXTRA_QUERY, query)
            putExtra(SmartAlarmScheduler.EXTRA_FADE_SEC, fadeSec)
            putExtra("mw_is_alarm_trigger", true)
        }
        launch?.let { context.startActivity(it) }
    }
}

class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val raw = context.alarmStore.data.first()[SmartAlarmScheduler.KEY_ALARM]
                if (!raw.isNullOrBlank()) {
                    val json = Json { ignoreUnknownKeys = true }
                    val cfg = json.decodeFromString<MusicAlarmConfig>(raw)
                    if (cfg.enabled) SmartAlarmScheduler(context, json).saveAndSchedule(cfg)
                }
            }
            pendingResult.finish()
        }
    }
}
