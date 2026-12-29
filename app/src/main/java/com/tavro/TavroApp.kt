package com.tavro

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.tavro.app.plugin.PluginRepositoryService
import com.tavro.core.network.DohDns
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.util.AppSessionManager
import com.tavro.data.preferences.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

class TavroApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        val startupStartedMs = com.tavro.core.trailer.TrailerPerfLog.nowMs()
        super.onCreate()
        val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable) {
            com.tavro.core.network.VaultCallTelemetry.enabled = true
            try {
                val filter = android.content.IntentFilter().apply {
                    addAction("com.tavro.DEBUG_DUMP_CF_SPIKES")
                    addAction("com.tavro.DEBUG_RESET_CF_SPIKES")
                }
                val receiver = object : android.content.BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                        when (intent?.action) {
                            "com.tavro.DEBUG_DUMP_CF_SPIKES" ->
                                com.tavro.core.network.VaultCallTelemetry.dumpSummary(
                                    intent.getStringExtra("label") ?: "manual"
                                )
                            "com.tavro.DEBUG_RESET_CF_SPIKES" ->
                                com.tavro.core.network.VaultCallTelemetry.reset(
                                    intent.getStringExtra("label") ?: "manual"
                                )
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    registerReceiver(receiver, filter)
                }
            } catch (_: Throwable) {}
        }
        com.tavro.data.telemetry.AppCrashReporter.install(this)
        // Font restore stays synchronous on purpose: TavroTheme re-reads
        // and re-applies this state at first composition anyway, and
        // deferring both would flash the default font/scale then swap.
        // Cost is measured, not deferred (docs/STARTUP_PERF.md #2).
        val fontRestoreStartedMs = com.tavro.core.trailer.TrailerPerfLog.nowMs()
        val restoredTypography = com.tavro.data.preferences.AppFontManager.restoreSync(this)
        com.tavro.core.trailer.TrailerPerfLog.log(
            com.tavro.core.trailer.TrailerPerfContract.Event.STARTUP_FONT_RESTORE,
            com.tavro.core.trailer.TrailerPerfLog.nowMs() - fontRestoreStartedMs,
            "custom=${restoredTypography.activeCustomFont != null}",
        )
        com.tavro.data.gifts.OfficialVaultBootstrap.registerIfPresent(this)
        // Directory/reference wiring only on main thread; disk snapshot
        // loads run on IO (docs/STARTUP_PERF.md).
        com.tavro.core.util.TmdbBridge.initDiskCache(cacheDir)
        // AniList official GraphQL client: shared pooled metadata client +
        // persistent cache (rate-limited, stale-on-failure offline support).
        // Provider form on purpose: reading DohDns.metadataClient here would
        // build the shared OkHttp client synchronously on the main thread;
        // the provider defers that to the first AniList call on IO.
        // See docs/STARTUP_PERF.md #5.
        com.tavro.core.anilist.AniListClient.setSharedClientProvider { DohDns.metadataClient }
        com.tavro.core.anilist.AniListClient.initDiskCache(cacheDir)
        com.tavro.core.util.TmdbMediaExtrasClient.initDiskCache(cacheDir)
        com.tavro.core.util.TmdbBridge.configureStaticCatalog(com.tavro.core.BuildConfig.STATIC_CATALOG_BASE_URL)

        // Immediately warm DNS in parallel for all critical media, poster CDN, and metadata hosts
        // BEFORE any UI, catalog, or Coil image requests fire!
        // Hosts are derived from the configured endpoints (official TMDB by default) so
        // startup never prefetches DNS for infrastructure this app does not use.
        val prefetchHosts = linkedSetOf("image.tmdb.org", "graphql.anilist.co")
        runCatching { java.net.URI(com.tavro.core.util.TmdbBridge.BASE_URL).host }
            .getOrNull()?.takeIf { it.isNotBlank() }?.let { prefetchHosts.add(it) }
        runCatching { java.net.URI(com.tavro.core.BuildConfig.STATIC_CATALOG_BASE_URL).host }
            .getOrNull()?.takeIf { it.isNotBlank() }?.let { prefetchHosts.add(it) }
        DohDns.DEFAULT.prefetch(*prefetchHosts.toTypedArray())

        // JsPluginStorage/AddonRepository are NOT pre-created here: their
        // initialize() launches below on IO call getInstance(this@TavroApp)
        // first, so construction (and class loading) happens off the main
        // thread. Every getInstanceOrNull caller treats null exactly like
        // the pre-initialize empty state (empty list / no-op), which is the
        // same observable state as before until initialize() lands.
        // See docs/STARTUP_PERF.md #9.
        com.tavro.core.p2p.P2pStreamingEngine.initialize(this)
        // HeadlessWebResolver stays pre-created on purpose: the JS plugin
        // host function __host_browser_resolve has no Context and reaches
        // the resolver only via getInstanceOrNull(); removing this would
        // break plugin browser resolution unless another caller happened
        // to create the instance first.
        com.tavro.core.browser.HeadlessWebResolver.getInstance(this)

        val appScope = CoroutineScope(Dispatchers.IO)

        // Offload blocking SharedPreferences, 50MB OkHttp disk cache creation, DNS prefetch,
        // and companion network callback registration off the cold-start UI thread
        appScope.launch {
            try {
                val prefs = getSharedPreferences("tavro_session", Context.MODE_PRIVATE)
                val nextIndex = prefs.getInt("launch_session_index", 0) + 1
                prefs.edit().putInt("launch_session_index", nextIndex).apply()
                AppSessionManager.initialize(nextIndex)
            } catch (_: Exception) {}

            try {
                DohDns.initHttpCache(cacheDir)
                DohDns.DEFAULT.prefetch(
                    "catalog.nuvio.tv",
                    "v3.sg.media-imdb.com",
                    "image.tmdb.org",
                    "api.themoviedb.org",
                    "graphql.anilist.co"
                )
            } catch (_: Exception) {}

            try {
                com.tavro.core.p2p.P2pSettingsRepository.initialize(this@TavroApp)
            } catch (_: Exception) {}

            try {
                com.tavro.data.tv.TvCompanionManager.getInstance(this@TavroApp)
            } catch (_: Exception) {}

            try {
                val crashEnabled = com.tavro.core.telemetry.FeedbackHubClient.WORKER_BASE_URL.isNotBlank() && PreferencesRepository.getInstance(this@TavroApp).crashReportingEnabled.first()
                com.tavro.data.telemetry.AppCrashReporter.setEnabledSync(this@TavroApp, crashEnabled)
                if (crashEnabled) {
                    com.tavro.data.telemetry.AppCrashReporter.flushPendingAsync(this@TavroApp)
                }
            } catch (_: Exception) {}
        }

        // Critical startup path: initialize plugins & restore active provider immediately
        appScope.launch {
            try {
                com.tavro.core.js.JsPluginStorage.getInstance(this@TavroApp).initialize()
                com.tavro.core.addons.AddonRepository.getInstance(this@TavroApp).initialize()
            } catch (_: Exception) {}

            try {
                val savedProvider = PreferencesRepository.getInstance(this@TavroApp).activeProvider.first()
                if (savedProvider.isNotBlank()) {
                    PluginRegistry.Default.setActivePlugin(savedProvider)
                }
            } catch (_: Exception) {}

            try {
                PluginRepositoryService.getInstance(this@TavroApp).initializePlugins()
            } catch (_: Exception) {}

            try {
                val prefsRepo = PreferencesRepository.getInstance(this@TavroApp)
                val savedProvider = prefsRepo.activeProvider.first()
                if (savedProvider.isNotBlank() && PluginRegistry.Default.getPlugin(savedProvider) != null) {
                    PluginRegistry.Default.setActivePlugin(savedProvider)
                } else {
                    val firstPublic = PluginRepositoryService.getInstance(this@TavroApp)
                        .getInstalledPublicPlugins()
                        .firstOrNull { it.isEnabled }
                    if (firstPublic != null) {
                        PluginRegistry.Default.setActivePlugin(firstPublic.name)
                        prefsRepo.setActiveProvider(firstPublic.name)
                    }
                }
            } catch (_: Exception) {}

            // Non-blocking plugin auto-update check after startup settles
            launch {
                delay(6_000L)
                try {
                    val updated = PluginRepositoryService.getInstance(this@TavroApp)
                        .checkAndAutoUpdatePlugins(installNewFromRepos = false)
                    if (updated > 0) {
                        android.util.Log.i("TAVROApp", "Auto-updated $updated provider plugin(s) on launch")
                    }
                } catch (e: Exception) {
                    android.util.Log.w("TAVROApp", "Startup plugin auto-update error: ${e.message}")
                }
            }
        }

        // Independent preference observers (P2P policy & Debrid) — never block plugin init
        appScope.launch {
            try {
                val prefsRepo = PreferencesRepository.getInstance(this@TavroApp)
                launch {
                    prefsRepo.p2pStreamsEnabled.collect { enabled ->
                        com.tavro.core.p2p.P2pSettingsRepository.setP2pEnabled(enabled)
                    }
                }
                launch {
                    kotlinx.coroutines.flow.combine(
                        prefsRepo.debridEnabled,
                        prefsRepo.activeDebridProvider,
                        prefsRepo.realDebridApiKey,
                        prefsRepo.allDebridApiKey,
                        prefsRepo.torBoxApiKey
                    ) { enabled, provider, rdKey, adKey, tbKey ->
                        if (!enabled) {
                            com.tavro.core.debrid.DebridManager.getInstance().setActiveProviders(emptyList())
                            return@combine
                        }
                        val pType = com.tavro.core.debrid.DebridProviderType.fromId(provider)
                        val key = when (pType) {
                            com.tavro.core.debrid.DebridProviderType.REAL_DEBRID -> rdKey
                            com.tavro.core.debrid.DebridProviderType.ALL_DEBRID -> adKey
                            com.tavro.core.debrid.DebridProviderType.TORBOX -> tbKey
                            com.tavro.core.debrid.DebridProviderType.NONE -> ""
                        }
                        if (pType != com.tavro.core.debrid.DebridProviderType.NONE && key.isNotBlank()) {
                            com.tavro.core.debrid.DebridManager.getInstance().setActiveProviders(
                                listOf(com.tavro.core.debrid.DebridManager.ActiveDebridProvider(pType, true))
                            )
                        } else {
                            com.tavro.core.debrid.DebridManager.getInstance().setActiveProviders(emptyList())
                        }
                    }.collect { }
                }
            } catch (_: Exception) {}
        }

        // Deferred pre-warm for Discover Sakura/Winter botanical atlas after startup completes
        CoroutineScope(Dispatchers.Default).launch {
            delay(2_500L)
            try {
                com.tavro.ui.recommender.SeasonalBotanicalAtlas.preloadAsync()
            } catch (_: Exception) {}
        }

        // Deferred smart cache maintenance: runs well after Home catalog & posters finish hydrating
        // so it NEVER competes with startup disk I/O or network fetches.
        appScope.launch {
            delay(20_000L)
            try {
                com.tavro.data.cache.AppCacheManager.runAutomaticMaintenance(this@TavroApp)
            } catch (_: Exception) {}
        }
        com.tavro.core.trailer.TrailerPerfLog.log(
            com.tavro.core.trailer.TrailerPerfContract.Event.APP_ON_CREATE, com.tavro.core.trailer.TrailerPerfLog.nowMs() - startupStartedMs,
            "scope=synchronous",
        )
    }

    private val imageHttpClient by lazy {
        DohDns.sharedBaseClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .dispatcher(
                okhttp3.Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 20
                }
            )
            .addInterceptor { chain ->
                val orig = chain.request()
                val req = if (orig.header("User-Agent") == null) {
                    orig.newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                        )
                        .build()
                } else {
                    orig
                }
                try {
                    val response = chain.proceed(req)
                    if (!response.isSuccessful && (response.code == 429 || response.code in 500..599)) {
                        response.close()
                        chain.proceed(req)
                    } else {
                        response
                    }
                } catch (e: java.io.IOException) {
                    if (chain.call().isCanceled()) throw e
                    chain.proceed(req)
                }
            }
            .build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { imageHttpClient }
                    )
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(com.tavro.data.cache.AppCacheManager.getCoilDiskCacheCapBytes(this))
                    .build()
            }
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    allowHardware(true)
                } else {
                    bitmapConfig(Bitmap.Config.ARGB_8888)
                    allowHardware(false)
                }
            }
            .crossfade(220)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Coil 3 trims memory proportionally on routine trim events.
        // Only clear the entire bitmap cache under extreme background eviction pressure
        // so browsing between Home, Details, Search, and Library never forces poster reloads.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            runCatching {
                coil3.SingletonImageLoader.get(this).memoryCache?.clear()
            }
        }
    }
}
