package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.audio.AmbientKnockDetector
import com.example.audio.BassHapticsEngine
import com.example.audio.BluetoothAudioMonitor
import com.example.audio.SilkAudioEngine
import com.example.audio.SpatialAudioController
import com.example.data.backup.BackupManager
import com.example.data.db.CineSilkDatabase
import com.example.data.media.MediaStoreScanner
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.vault.VaultManager
import com.example.player.AudioDelayProcessor
import com.example.player.CineBeamServer
import com.example.player.PlaybackManager
import com.example.player.WatchTogetherManager
import com.example.crash.CrashReporter
import com.example.update.GitHubUpdateManager

class AppContainer(application: Application) {
    val database: CineSilkDatabase by lazy { CineSilkDatabase.getInstance(application) }
    val dao by lazy { database.dao() }
    val preferences: UserPreferencesRepository by lazy { UserPreferencesRepository(application) }
    val mediaScanner: MediaStoreScanner by lazy { MediaStoreScanner(application) }
    val vaultManager: VaultManager by lazy { VaultManager(application, dao) }
    val backupManager: BackupManager by lazy { BackupManager(application, dao, preferences) }
    val updateManager: GitHubUpdateManager by lazy { GitHubUpdateManager(application) }
    val beamServer: CineBeamServer by lazy { CineBeamServer(application) }
    val silkAudioEngine: SilkAudioEngine by lazy { SilkAudioEngine() }
    val spatialController: SpatialAudioController by lazy { SpatialAudioController(application) }
    val bassHapticsEngine: BassHapticsEngine by lazy { BassHapticsEngine(application) }
    val watchTogetherManager: WatchTogetherManager by lazy { WatchTogetherManager() }
    val ambientKnockDetector: AmbientKnockDetector by lazy { AmbientKnockDetector(application) }
    val audioDelayProcessor: AudioDelayProcessor by lazy { AudioDelayProcessor() }
    val bluetoothMonitor: BluetoothAudioMonitor by lazy { BluetoothAudioMonitor(application) }
    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(
            context = application,
            dao = dao,
            prefs = preferences,
            silkAudioEngine = silkAudioEngine,
            spatialController = spatialController,
            bassHapticsEngine = bassHapticsEngine,
            watchTogetherManager = watchTogetherManager,
            ambientKnockDetector = ambientKnockDetector,
            audioDelayProcessor = audioDelayProcessor,
            bluetoothMonitor = bluetoothMonitor
        )
    }
}

class CineSilkApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return
        CrashReporter.install(this)
        container = AppContainer(this)
    }

    private fun isCrashProcess(): Boolean {
        val name = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                getProcessName()
            } else {
                val pid = Process.myPid()
                val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
                am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
            }
        } catch (_: Throwable) {
            null
        }
        return name?.endsWith(":crash") == true
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .allowRgb565(true)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizeBytes(16 * 1024 * 1024)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("video_thumbs_cache"))
                    .maxSizeBytes(24L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()
    }
}
