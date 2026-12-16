package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.data.scheduledFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Home modes: switch to the profile whose schedule covers the hour, once per change of hour, so a manual switch holds until the next one. */
object HomeModes {
    fun follow(scope: CoroutineScope, prefs: PrefsRepository) = scope.launch {
        var lastHour = -1
        while (true) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            if (hour != lastHour) {
                lastHour = hour
                val pr = prefs.current()
                val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
                val target = pr.profiles.filter { !it.kids }.scheduledFor(hour, day)
                if (target != null && target.id != pr.currentProfileId && !pr.profile.kids)
                    prefs.update { it.copy(currentProfileId = target.id) }
            }
            delay(60_000)
        }
    }
}
