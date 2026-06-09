package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.database.AppDatabase
import com.example.data.database.WallpaperEntity
import com.example.data.repository.WallpaperRepository
import com.example.workers.TrendingNotificationHelper
import com.example.workers.WallpaperWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = WallpaperRepository(db.wallpaperDao())
    private val workManager = WorkManager.getInstance(application)

    val allWallpapers: StateFlow<List<WallpaperEntity>> = repository.allWallpapers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<WallpaperEntity>> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedWallpapers: StateFlow<List<WallpaperEntity>> = repository.cachedWallpapers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI state for filters
    val searchQuery = MutableStateFlow("")
    val selectedCategory = MutableStateFlow("All")

    // Dynamic Filtered Wallpapers Flow
    val filteredWallpapers: StateFlow<List<WallpaperEntity>> = combine(
        allWallpapers,
        searchQuery,
        selectedCategory
    ) { wallpaperList, query, category ->
        wallpaperList.filter { wallpaper ->
            val matchesCategory = category == "All" || wallpaper.category.equals(category, ignoreCase = true)
            val matchesQuery = query.isEmpty() || 
                    wallpaper.title.contains(query, ignoreCase = true) ||
                    wallpaper.author.contains(query, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Scheduler states
    val isDailySchedulerEnabled = MutableStateFlow(false)

    // Simulated Applied Wallpapers for Premium UX Confirmation Feedback and system representations
    val appliedSystemWallpaper = MutableStateFlow<WallpaperEntity?>(null)
    val appliedLockWallpaper = MutableStateFlow<WallpaperEntity?>(null)

    // Wallpaper action status
    val wallpaperActionLoading = MutableStateFlow<String?>(null) // holds wallpaper ID when loading
    val operationMessage = MutableStateFlow<String?>(null)

    // Google Sign-In / User Profile states
    val userLoggedIn = MutableStateFlow(false)
    val userName = MutableStateFlow("")
    val userEmail = MutableStateFlow("")
    val userPhotoUrl = MutableStateFlow("")

    init {
        // Initialize Notification channel
        TrendingNotificationHelper.createNotificationChannel(application)

        // Load authentication states on initialization
        val authPrefs = application.getSharedPreferences("lumina_auth", Context.MODE_PRIVATE)
        userLoggedIn.value = authPrefs.getBoolean("logged_in", false)
        userName.value = authPrefs.getString("user_name", "") ?: ""
        userEmail.value = authPrefs.getString("user_email", "") ?: ""
        userPhotoUrl.value = authPrefs.getString("user_photo_url", "") ?: ""

        // Seed DB on start & load simulated wallpaper states
        viewModelScope.launch(Dispatchers.IO) {
            repository.seedDatabaseIfNeeded()

            val prefs = application.getSharedPreferences("lumina_prefs", Context.MODE_PRIVATE)
            val sysId = prefs.getString("applied_system_id", null)
            val lockId = prefs.getString("applied_lock_id", null)

            if (sysId != null) {
                appliedSystemWallpaper.value = repository.getWallpaperById(sysId)
            }
            if (lockId != null) {
                appliedLockWallpaper.value = repository.getWallpaperById(lockId)
            }
        }

        // Restore scheduler active state from SharedPreferences
        val prefs = application.getSharedPreferences("lumina_prefs", Context.MODE_PRIVATE)
        isDailySchedulerEnabled.value = prefs.getBoolean("daily_scheduler_enabled", false)
    }

    // Toggle Favorite
    fun toggleFavorite(wallpaper: WallpaperEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setFavorite(wallpaper.id, !wallpaper.isFavorite)
        }
    }

    // Toggle Caching (Offline Cache)
    fun toggleOfflineCache(wallpaper: WallpaperEntity) {
        viewModelScope.launch {
            if (wallpaper.isCached) {
                wallpaperActionLoading.value = wallpaper.id
                repository.removeCachedWallpaper(getApplication(), wallpaper.id)
                wallpaperActionLoading.value = null
                operationMessage.value = "Removed from offline storage."
            } else {
                wallpaperActionLoading.value = wallpaper.id
                val success = repository.downloadAndCacheWallpaper(getApplication(), wallpaper.id)
                wallpaperActionLoading.value = null
                if (success) {
                    operationMessage.value = "Downloaded & saved offline!"
                } else {
                    operationMessage.value = "Failed to download image."
                }
            }
        }
    }

    // Apply Wallpaper directly
    fun applyWallpaper(wallpaper: WallpaperEntity, flag: Int) {
        viewModelScope.launch {
            wallpaperActionLoading.value = wallpaper.id
            val label = if (flag == android.app.WallpaperManager.FLAG_SYSTEM) "System" else "Lock Screen"
            val success = repository.setWallpaper(getApplication(), wallpaper, flag)
            wallpaperActionLoading.value = null
            if (success) {
                val prefs = getApplication<Application>().getSharedPreferences("lumina_prefs", Context.MODE_PRIVATE)
                if (flag == android.app.WallpaperManager.FLAG_SYSTEM) {
                    appliedSystemWallpaper.value = wallpaper
                    prefs.edit().putString("applied_system_id", wallpaper.id).apply()
                } else {
                    appliedLockWallpaper.value = wallpaper
                    prefs.edit().putString("applied_lock_id", wallpaper.id).apply()
                }
                operationMessage.value = "$label wallpaper set successfully!"
            } else {
                operationMessage.value = "Failed to set wallpaper."
            }
        }
    }

    // Authentication Methods
    fun loginWithGoogle(name: String, email: String, photoUrl: String) {
        viewModelScope.launch {
            val prefs = getApplication<Application>().getSharedPreferences("lumina_auth", Context.MODE_PRIVATE)
            prefs.edit().apply {
                putBoolean("logged_in", true)
                putString("user_name", name)
                putString("user_email", email)
                putString("user_photo_url", photoUrl)
            }.apply()

            userLoggedIn.value = true
            userName.value = name
            userEmail.value = email
            userPhotoUrl.value = photoUrl

            operationMessage.value = "Welcome, $name! Signed in successfully with Google."
        }
    }

    fun logout() {
        viewModelScope.launch {
            val prefs = getApplication<Application>().getSharedPreferences("lumina_auth", Context.MODE_PRIVATE)
            prefs.edit().clear().apply()

            userLoggedIn.value = false
            userName.value = ""
            userEmail.value = ""
            userPhotoUrl.value = ""

            operationMessage.value = "Sign out completed from Google Session."
        }
    }

    // Upload a new wallpaper programmatically from the Developer Panel
    fun uploadNewWallpaper(title: String, author: String, category: String, url: String, description: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val id = "user_upload_${System.currentTimeMillis()}"
            val newWallpaper = WallpaperEntity(
                id = id,
                url = url,
                thumbnailUrl = url,
                title = title,
                author = author,
                category = category,
                isFavorite = false,
                isCached = false,
                localPath = null,
                addedAt = System.currentTimeMillis(),
                description = description
            )
            repository.addNewWallpaper(newWallpaper)
            operationMessage.value = "Wallpaper '$title' published successfully!"
        }
    }

    // Scheduler methods
    fun setDailyScheduler(enabled: Boolean) {
        isDailySchedulerEnabled.value = enabled
        val prefs = getApplication<Application>().getSharedPreferences("lumina_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("daily_scheduler_enabled", enabled).apply()

        if (enabled) {
            // Schedule WorkManager periodic request (min interval is 15 mins for testing, but we do 24 hours for Daily)
            val periodicWorkRequest = PeriodicWorkRequestBuilder<WallpaperWorker>(
                24, TimeUnit.HOURS
            ).addTag("daily_wallpaper_changer").build()

            workManager.enqueueUniquePeriodicWork(
                "daily_wallpaper_changer",
                ExistingPeriodicWorkPolicy.KEEP,
                periodicWorkRequest
            )
            operationMessage.value = "Daily background change scheduled!"
        } else {
            // Cancel background changes
            workManager.cancelAllWorkByTag("daily_wallpaper_changer")
            operationMessage.value = "Scheduled updates turned off."
        }
    }

    // Trigger sudden scheduled background update (Test instant changer)
    fun triggerInstantWallpaperChangeNow() {
        viewModelScope.launch {
            operationMessage.value = "Triggering background update..."
            val workRequest = OneTimeWorkRequestBuilder<WallpaperWorker>()
                .addTag("single_wallpaper_changer")
                .build()

            workManager.enqueueUniqueWork(
                "single_wallpaper_changer",
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
        }
    }

    // Trigger simulation of a push notification
    fun simulatePushNotification() {
        viewModelScope.launch(Dispatchers.IO) {
            // Select a dynamic trending item
            val list = allWallpapers.value
            if (list.isNotEmpty()) {
                val trend = list.random()
                TrendingNotificationHelper.showTrendingNotification(
                    context = getApplication(),
                    wallpaperId = trend.id,
                    title = trend.title,
                    author = trend.author
                )
            } else {
                TrendingNotificationHelper.showTrendingNotification(
                    context = getApplication(),
                    wallpaperId = "nature_1",
                    title = "Misty Forest Sunrise",
                    author = "Eberhard Grossgasteiger"
                )
            }
        }
    }

    fun clearMessage() {
        operationMessage.value = null
    }
}
