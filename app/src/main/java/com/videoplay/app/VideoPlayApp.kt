package com.videoplay.app

import android.app.Application
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.videoplay.app.data.db.AppDatabase
import com.videoplay.app.data.db.MIGRATION_5_6
import com.videoplay.app.data.db.MIGRATION_6_7
import com.videoplay.app.data.download.DownloadService
import com.videoplay.app.data.mediastore.MediaStoreScanner
import com.videoplay.app.data.prefs.SettingsRepository

class VideoPlayApp : Application(), ImageLoaderFactory {

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var mediaStoreScanner: MediaStoreScanner
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            "videoplay.db"
        )
            .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
            .fallbackToDestructiveMigration()
            .build()
        settingsRepository = SettingsRepository(this)
        mediaStoreScanner = MediaStoreScanner(this)
        DownloadService.restore(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
    }

    companion object {
        lateinit var instance: VideoPlayApp
            private set
    }
}
