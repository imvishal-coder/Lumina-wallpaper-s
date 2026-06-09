package com.example.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.database.AppDatabase
import com.example.data.repository.WallpaperRepository
import kotlinx.coroutines.flow.first

class WallpaperWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.getDatabase(applicationContext)
        val repository = WallpaperRepository(db.wallpaperDao())

        // Seed if first time
        repository.seedDatabaseIfNeeded()

        // Fetch user favorites or categories
        val favorites = repository.favorites.first()
        val wallpapers = if (favorites.isNotEmpty()) {
            favorites
        } else {
            repository.allWallpapers.first()
        }

        if (wallpapers.isEmpty()) {
            return Result.failure()
        }

        // Select a random wallpaper
        val randomWallpaper = wallpapers.random()

        // Set wallpaper as System wallpaper
        val success = repository.setWallpaper(
            context = applicationContext,
            wallpaper = randomWallpaper,
            flag = android.app.WallpaperManager.FLAG_SYSTEM
        )

        return if (success) {
            Result.success()
        } else {
            Result.retry()
        }
    }
}
