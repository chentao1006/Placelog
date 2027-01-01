package com.ct106.placelog.ui.screens.settings

import com.aptabase.Aptabase
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ct106.placelog.PlacelogApp
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class ActivityTypeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = PlacelogApp.instance.database
    
    val activities: StateFlow<List<ActivityTypeEntity>> = db.activityTypeDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveActivity(id: String?, name: String, icon: String, colorHex: String) {
        if (id == null) {
            Aptabase.instance.trackEvent("activity_type_create_requested")
        } else {
            Aptabase.instance.trackEvent("activity_type_edit_requested")
        }
        viewModelScope.launch {
            val entity = ActivityTypeEntity(
                id = id ?: UUID.randomUUID().toString(),
                name = name,
                icon = icon,
                colorHex = colorHex,
                sortOrder = if (id == null) (activities.value.maxOfOrNull { it.sortOrder } ?: -1) + 1 else 0 // Simplified
            )
            if (id == null) {
                db.activityTypeDao().insert(entity)
            } else {
                db.activityTypeDao().update(entity)
            }
        }
    }

    fun deleteActivity(activity: ActivityTypeEntity) {
        Aptabase.instance.trackEvent("activity_type_delete_requested")
        viewModelScope.launch {
            db.activityTypeDao().delete(activity)
        }
    }
    
    fun updateOrder(list: List<ActivityTypeEntity>) {
        Aptabase.instance.trackEvent("activity_type_reorder_requested")
        viewModelScope.launch {
            list.forEachIndexed { index, activity ->
                db.activityTypeDao().update(activity.copy(sortOrder = index))
            }
        }
    }
}
