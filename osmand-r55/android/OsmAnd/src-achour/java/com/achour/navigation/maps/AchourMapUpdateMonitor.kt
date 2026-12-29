package com.achour.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import net.osmand.PlatformUtil
import net.osmand.plus.OsmandApplication
import net.osmand.plus.download.DownloadActivityType
import net.osmand.plus.download.DownloadIndexesThread
import net.osmand.plus.download.IndexItem
import java.lang.reflect.Method
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Monitors device internet connectivity and automatically triggers OsmAnd's official
 * [DownloadIndexesThread.runReloadIndexFiles] when internet becomes available or returns,
 * so installed maps are checked for updates without forcing the user to press Refresh.
 *
 * Compatible with Android 8.1 (API 27) through Android 16 (API 36).
 */
class AchourMapUpdateMonitor private constructor(private val app: OsmandApplication) {

    interface UpdateListener {
        fun onMapUpdatesChecked(outdatedCount: Int, lastCheckedMs: Long)
    }

    companion object {
        private val LOG = PlatformUtil.getLog(AchourMapUpdateMonitor::class.java)
        private const val PREFS_NAME = "achour_map_updates"
        private const val KEY_LAST_CHECK_MS = "last_index_check_ms"
        private const val MIN_AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L // 15 minutes
        private const val NETWORK_DEBOUNCE_MS = 2500L

        @Volatile
        private var instance: AchourMapUpdateMonitor? = null

        @JvmStatic
        fun getInstance(app: OsmandApplication): AchourMapUpdateMonitor {
            return instance ?: synchronized(this) {
                instance ?: AchourMapUpdateMonitor(app).also { instance = it }
            }
        }

        /**
         * Reads the real data release date from an OsmAnd [IndexItem] strictly if provided
         * by the official index catalog. NEVER substitutes local file download timestamps.
         * Returns `null` when no server date is available.
         */
        @JvmStatic
        fun readRealIndexDate(item: IndexItem): String? {
            return runCatching {
                val cls = item.javaClass
                // Try getDate(DateFormat)
                val df = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.getDefault())
                try {
                    val mDateFmt: Method = cls.getMethod("getDate", java.text.DateFormat::class.java)
                    val s = (mDateFmt.invoke(item, df) as? String)?.trim()
                    if (!s.isNullOrEmpty() && !s.equals("null", ignoreCase = true)) {
                        return@runCatching s
                    }
                } catch (_: NoSuchMethodException) {
                }

                // Try getDate()
                try {
                    val mDate: Method = cls.getMethod("getDate")
                    val raw = mDate.invoke(item)
                    if (raw is String && raw.isNotBlank() && !raw.equals("null", ignoreCase = true)) {
                        return@runCatching raw.trim()
                    }
                } catch (_: NoSuchMethodException) {
                }

                // Try getTimestamp()
                try {
                    val mTs: Method = cls.getMethod("getTimestamp")
                    val ts = (mTs.invoke(item) as? Number)?.toLong() ?: 0L
                    if (ts > 946684800000L) { // After 2000-01-01 to avoid invalid 0/epoch dates
                        return@runCatching df.format(Date(ts))
                    }
                } catch (_: NoSuchMethodException) {
                }

                // Try public/declared field `date`
                try {
                    val f = cls.getField("date")
                    val s = (f.get(item) as? String)?.trim()
                    if (!s.isNullOrEmpty() && !s.equals("null", ignoreCase = true)) {
                        return@runCatching s
                    }
                } catch (_: NoSuchFieldException) {
                }

                null
            }.getOrNull()
        }

        /**
         * Reads the real numeric timestamp (epoch millis) from an [IndexItem], or `0L` if absent.
         */
        @JvmStatic
        fun readRealIndexTimestamp(item: IndexItem): Long {
            return runCatching {
                val mTs = item.javaClass.getMethod("getTimestamp")
                val ts = (mTs.invoke(item) as? Number)?.toLong() ?: 0L
                if (ts > 946684800000L) ts else 0L
            }.getOrDefault(0L)
        }

        /**
         * Counts currently known outdated installed standard/road maps from OsmAnd's catalog.
         */
        @JvmStatic
        fun countOutdatedMaps(app: OsmandApplication): Int {
            return runCatching {
                val indexes = app.downloadThread.indexes ?: return 0
                val types = listOf(DownloadActivityType.NORMAL_FILE, DownloadActivityType.ROADS_FILE)
                indexes.getIndexItems(types).count { it.isDownloaded && it.isOutdated }
            }.getOrDefault(0)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<UpdateListener>()
    private var started = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var pendingCheckRunnable: Runnable? = null

    @Volatile
    var outdatedCount: Int = 0
        private set

    @Volatile
    var lastCheckedMs: Long = 0L
        private set

    @Volatile
    var isChecking: Boolean = false
        private set

    @Synchronized
    fun start() {
        if (started) return
        started = true
        lastCheckedMs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK_MS, 0L)
        outdatedCount = countOutdatedMaps(app)
        registerNetworkCallback()
        if (isInternetAvailable()) {
            scheduleAutoCheck(force = false, delayMs = NETWORK_DEBOUNCE_MS)
        }
    }

    fun addListener(listener: UpdateListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: UpdateListener) {
        listeners.remove(listener)
    }

    fun onIndexListRefreshed() {
        isChecking = false
        val now = System.currentTimeMillis()
        lastCheckedMs = now
        outdatedCount = countOutdatedMaps(app)
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK_MS, now)
            .apply()
        notifyListeners()
    }

    fun checkNowIfOnline(force: Boolean = false) {
        if (!isInternetAvailable()) return
        scheduleAutoCheck(force = force, delayMs = 200L)
    }

    fun isInternetAvailable(): Boolean {
        return runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scheduleAutoCheck(force = false, delayMs = NETWORK_DEBOUNCE_MS)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    ) {
                        scheduleAutoCheck(force = false, delayMs = NETWORK_DEBOUNCE_MS)
                    }
                }
            }
            networkCallback = callback
            cm.registerDefaultNetworkCallback(callback)
        }.onFailure { t ->
            LOG.warn("Failed registering network callback for automatic map update checks", t)
        }
    }

    private fun scheduleAutoCheck(force: Boolean, delayMs: Long) {
        mainHandler.post {
            pendingCheckRunnable?.let { mainHandler.removeCallbacks(it) }
            val r = Runnable {
                pendingCheckRunnable = null
                runAutoReloadIfNeeded(force)
            }
            pendingCheckRunnable = r
            mainHandler.postDelayed(r, delayMs)
        }
    }

    private fun runAutoReloadIfNeeded(force: Boolean) {
        if (!isInternetAvailable()) return
        val dt: DownloadIndexesThread = app.downloadThread ?: return
        if (dt.isDownloading) return

        val now = System.currentTimeMillis()
        val hasDownloadedIndexes = runCatching { dt.indexes?.isDownloadedFromInternet == true }.getOrDefault(false)
        val stale = (now - lastCheckedMs) >= MIN_AUTO_CHECK_INTERVAL_MS
        if (!force && hasDownloadedIndexes && !stale) {
            // Still recount outdated items against cached index list.
            outdatedCount = countOutdatedMaps(app)
            notifyListeners()
            return
        }

        isChecking = true
        runCatching {
            dt.runReloadIndexFiles()
            // Schedule a recount shortly after reload starts in case no UI listener is attached
            mainHandler.postDelayed({
                if (isChecking && runCatching { dt.indexes?.isDownloadedFromInternet == true }.getOrDefault(false)) {
                    onIndexListRefreshed()
                } else {
                    isChecking = false
                }
            }, 6000L)
        }.onFailure { t ->
            isChecking = false
            LOG.warn("Automatic map update check failed", t)
        }
    }

    private fun notifyListeners() {
        mainHandler.post {
            val count = outdatedCount
            val ts = lastCheckedMs
            for (l in listeners) {
                runCatching { l.onMapUpdatesChecked(count, ts) }
            }
        }
    }
}
