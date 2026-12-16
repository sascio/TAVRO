# Files Changed — Euthopiar → TAVRO

Comparison base: `a615dea` (faithful import of upstream `TheARCreactorGUY/Euthopiar` @ `40be2d5`, commit-for-commit)

**461 renamed · 41 modified · 9 added · 3 deleted**

> Counts describe the rebrand operation itself. Row 59's rename target was subsequently deleted in P4 BMC popup cleanup (`4dc0987`) — see Deleted #4.

| Area | Renamed | Modified | Added |
|---|---:|---:|---:|
| root | 0 | 2 | 7 |
| app | 340 | 28 | 1 |
| core | 121 | 2 | 1 |
| auth | 0 | 1 | 0 |
| privacy | 0 | 1 | 0 |
| .github | 0 | 2 | 0 |
| docs | 0 | 5 | 0 |
| **Total** | **461** | **41** | **9** |

## Renames (package `com.euthopiar` → `com.tavro`, `com.euthopiar.core` → `com.tavro.core`, path segments `euthopiar` → `tavro`)

<details><summary>app (340)</summary>

| # | Old path | New path |
|---:|---|---|
| 1 | `app/schemas/com.euthopiar.data.local.AppDatabase/6.json` | `app/schemas/com.tavro.data.local.AppDatabase/6.json` |
| 2 | `app/schemas/com.euthopiar.data.local.AppDatabase/7.json` | `app/schemas/com.tavro.data.local.AppDatabase/7.json` |
| 3 | `app/schemas/com.euthopiar.data.local.AppDatabase/8.json` | `app/schemas/com.tavro.data.local.AppDatabase/8.json` |
| 4 | `app/src/main/java/com/euthopiar/MainActivity.kt` | `app/src/main/java/com/tavro/MainActivity.kt` |
| 5 | `app/src/main/java/com/euthopiar/EuthopiarApp.kt` | `app/src/main/java/com/tavro/TavroApp.kt` |
| 6 | `app/src/main/java/com/euthopiar/app/plugin/DefaultHostApi.kt` | `app/src/main/java/com/tavro/app/plugin/DefaultHostApi.kt` |
| 7 | `app/src/main/java/com/euthopiar/app/plugin/PluginRepositoryService.kt` | `app/src/main/java/com/tavro/app/plugin/PluginRepositoryService.kt` |
| 8 | `app/src/main/java/com/euthopiar/data/backup/ConfigurationBackupManager.kt` | `app/src/main/java/com/tavro/data/backup/ConfigurationBackupManager.kt` |
| 9 | `app/src/main/java/com/euthopiar/data/cache/AppCacheManager.kt` | `app/src/main/java/com/tavro/data/cache/AppCacheManager.kt` |
| 10 | `app/src/main/java/com/euthopiar/data/common/DonationConfig.kt` | `app/src/main/java/com/tavro/data/common/DonationConfig.kt` |
| 11 | `app/src/main/java/com/euthopiar/data/gifts/GiftManager.kt` | `app/src/main/java/com/tavro/data/gifts/GiftManager.kt` |
| 12 | `app/src/main/java/com/euthopiar/data/gifts/PixelArtCatalog.kt` | `app/src/main/java/com/tavro/data/gifts/PixelArtCatalog.kt` |
| 13 | `app/src/main/java/com/euthopiar/data/local/AppDatabase.kt` | `app/src/main/java/com/tavro/data/local/AppDatabase.kt` |
| 14 | `app/src/main/java/com/euthopiar/data/local/AtomicJsonStore.kt` | `app/src/main/java/com/tavro/data/local/AtomicJsonStore.kt` |
| 15 | `app/src/main/java/com/euthopiar/data/local/DownloadAuthContextDao.kt` | `app/src/main/java/com/tavro/data/local/DownloadAuthContextDao.kt` |
| 16 | `app/src/main/java/com/euthopiar/data/local/DownloadAuthContextEntity.kt` | `app/src/main/java/com/tavro/data/local/DownloadAuthContextEntity.kt` |
| 17 | `app/src/main/java/com/euthopiar/data/local/PlaybackHistoryDao.kt` | `app/src/main/java/com/tavro/data/local/PlaybackHistoryDao.kt` |
| 18 | `app/src/main/java/com/euthopiar/data/local/PlaybackHistoryEntity.kt` | `app/src/main/java/com/tavro/data/local/PlaybackHistoryEntity.kt` |
| 19 | `app/src/main/java/com/euthopiar/data/local/TopTenDao.kt` | `app/src/main/java/com/tavro/data/local/TopTenDao.kt` |
| 20 | `app/src/main/java/com/euthopiar/data/local/TopTenEntity.kt` | `app/src/main/java/com/tavro/data/local/TopTenEntity.kt` |
| 21 | `app/src/main/java/com/euthopiar/data/local/WatchlistDao.kt` | `app/src/main/java/com/tavro/data/local/WatchlistDao.kt` |
| 22 | `app/src/main/java/com/euthopiar/data/local/WatchlistEntity.kt` | `app/src/main/java/com/tavro/data/local/WatchlistEntity.kt` |
| 23 | `app/src/main/java/com/euthopiar/data/preferences/PreferencesRepository.kt` | `app/src/main/java/com/tavro/data/preferences/PreferencesRepository.kt` |
| 24 | `app/src/main/java/com/euthopiar/data/profile/CustomAvatarRepository.kt` | `app/src/main/java/com/tavro/data/profile/CustomAvatarRepository.kt` |
| 25 | `app/src/main/java/com/euthopiar/data/profile/UserProfile.kt` | `app/src/main/java/com/tavro/data/profile/UserProfile.kt` |
| 26 | `app/src/main/java/com/euthopiar/data/repository/LibraryRepository.kt` | `app/src/main/java/com/tavro/data/repository/LibraryRepository.kt` |
| 27 | `app/src/main/java/com/euthopiar/data/repository/PlaylistRepository.kt` | `app/src/main/java/com/tavro/data/repository/PlaylistRepository.kt` |
| 28 | `app/src/main/java/com/euthopiar/data/repository/TopTenRepository.kt` | `app/src/main/java/com/tavro/data/repository/TopTenRepository.kt` |
| 29 | `app/src/main/java/com/euthopiar/data/sync/MediaSyncManager.kt` | `app/src/main/java/com/tavro/data/sync/MediaSyncManager.kt` |
| 30 | `app/src/main/java/com/euthopiar/data/sync/SyncCoordinator.kt` | `app/src/main/java/com/tavro/data/sync/SyncCoordinator.kt` |
| 31 | `app/src/main/java/com/euthopiar/data/sync/TrackerReconciliationPolicy.kt` | `app/src/main/java/com/tavro/data/sync/TrackerReconciliationPolicy.kt` |
| 32 | `app/src/main/java/com/euthopiar/data/sync/supabase/PlaybackSyncCoordinator.kt` | `app/src/main/java/com/tavro/data/sync/supabase/PlaybackSyncCoordinator.kt` |
| 33 | `app/src/main/java/com/euthopiar/data/sync/supabase/SupabaseSyncManager.kt` | `app/src/main/java/com/tavro/data/sync/supabase/SupabaseSyncManager.kt` |
| 34 | `app/src/main/java/com/euthopiar/data/tv/TvCompanionManager.kt` | `app/src/main/java/com/tavro/data/tv/TvCompanionManager.kt` |
| 35 | `app/src/main/java/com/euthopiar/data/tv/TvCompanionProtocol.kt` | `app/src/main/java/com/tavro/data/tv/TvCompanionProtocol.kt` |
| 36 | `app/src/main/java/com/euthopiar/data/update/AppUpdateManager.kt` | `app/src/main/java/com/tavro/data/update/AppUpdateManager.kt` |
| 37 | `app/src/main/java/com/euthopiar/download/DownloadEngine.kt` | `app/src/main/java/com/tavro/download/DownloadEngine.kt` |
| 38 | `app/src/main/java/com/euthopiar/download/DownloadItem.kt` | `app/src/main/java/com/tavro/download/DownloadItem.kt` |
| 39 | `app/src/main/java/com/euthopiar/download/DownloadManagerHelper.kt` | `app/src/main/java/com/tavro/download/DownloadManagerHelper.kt` |
| 40 | `app/src/main/java/com/euthopiar/download/DownloadRepository.kt` | `app/src/main/java/com/tavro/download/DownloadRepository.kt` |
| 41 | `app/src/main/java/com/euthopiar/download/EuthopiarDownloadJobService.kt` | `app/src/main/java/com/tavro/download/TavroDownloadJobService.kt` |
| 42 | `app/src/main/java/com/euthopiar/download/EuthopiarDownloadService.kt` | `app/src/main/java/com/tavro/download/TavroDownloadService.kt` |
| 43 | `app/src/main/java/com/euthopiar/download/EuthopiarDownloaderFactory.kt` | `app/src/main/java/com/tavro/download/TavroDownloaderFactory.kt` |
| 44 | `app/src/main/java/com/euthopiar/ui/components/AppAsyncImage.kt` | `app/src/main/java/com/tavro/ui/components/AppAsyncImage.kt` |
| 45 | `app/src/main/java/com/euthopiar/ui/components/AppBottomSheet.kt` | `app/src/main/java/com/tavro/ui/components/AppBottomSheet.kt` |
| 46 | `app/src/main/java/com/euthopiar/ui/components/AppIconButton.kt` | `app/src/main/java/com/tavro/ui/components/AppIconButton.kt` |
| 47 | `app/src/main/java/com/euthopiar/ui/components/AppSegmentedControl.kt` | `app/src/main/java/com/tavro/ui/components/AppSegmentedControl.kt` |
| 48 | `app/src/main/java/com/euthopiar/ui/components/AppSnackbar.kt` | `app/src/main/java/com/tavro/ui/components/AppSnackbar.kt` |
| 49 | `app/src/main/java/com/euthopiar/ui/components/AppStatusModal.kt` | `app/src/main/java/com/tavro/ui/components/AppStatusModal.kt` |
| 50 | `app/src/main/java/com/euthopiar/ui/components/AppSwitch.kt` | `app/src/main/java/com/tavro/ui/components/AppSwitch.kt` |
| 51 | `app/src/main/java/com/euthopiar/ui/components/AppTabRow.kt` | `app/src/main/java/com/tavro/ui/components/AppTabRow.kt` |
| 52 | `app/src/main/java/com/euthopiar/ui/components/AppTextField.kt` | `app/src/main/java/com/tavro/ui/components/AppTextField.kt` |
| 53 | `app/src/main/java/com/euthopiar/ui/components/AppTopBar.kt` | `app/src/main/java/com/tavro/ui/components/AppTopBar.kt` |
| 54 | `app/src/main/java/com/euthopiar/ui/components/AsymmetricAmbientGlow.kt` | `app/src/main/java/com/tavro/ui/components/AsymmetricAmbientGlow.kt` |
| 55 | `app/src/main/java/com/euthopiar/ui/components/BackdropCard.kt` | `app/src/main/java/com/tavro/ui/components/BackdropCard.kt` |
| 56 | `app/src/main/java/com/euthopiar/ui/components/CardScale.kt` | `app/src/main/java/com/tavro/ui/components/CardScale.kt` |
| 57 | `app/src/main/java/com/euthopiar/ui/components/ContentRow.kt` | `app/src/main/java/com/tavro/ui/components/ContentRow.kt` |
| 58 | `app/src/main/java/com/euthopiar/ui/components/ContinueWatchingRow.kt` | `app/src/main/java/com/tavro/ui/components/ContinueWatchingRow.kt` |
| 59 | `app/src/main/java/com/euthopiar/ui/components/DonationReminderDialog.kt` | ~~`app/src/main/java/com/tavro/ui/components/DonationReminderDialog.kt`~~ — renamed in the rebrand, then **removed in P4 BMC cleanup** (counted in Deleted #4 below) |
| 60 | `app/src/main/java/com/euthopiar/ui/components/EmptyState.kt` | `app/src/main/java/com/tavro/ui/components/EmptyState.kt` |
| 61 | `app/src/main/java/com/euthopiar/ui/components/ErrorState.kt` | `app/src/main/java/com/tavro/ui/components/ErrorState.kt` |
| 62 | `app/src/main/java/com/euthopiar/ui/components/FilterChip.kt` | `app/src/main/java/com/tavro/ui/components/FilterChip.kt` |
| 63 | `app/src/main/java/com/euthopiar/ui/components/GlassDropdownRow.kt` | `app/src/main/java/com/tavro/ui/components/GlassDropdownRow.kt` |
| 64 | `app/src/main/java/com/euthopiar/ui/components/GlassOverlayHost.kt` | `app/src/main/java/com/tavro/ui/components/GlassOverlayHost.kt` |
| 65 | `app/src/main/java/com/euthopiar/ui/components/HeroCarousel.kt` | `app/src/main/java/com/tavro/ui/components/HeroCarousel.kt` |
| 66 | `app/src/main/java/com/euthopiar/ui/components/HeroFrostedMetadataBar.kt` | `app/src/main/java/com/tavro/ui/components/HeroFrostedMetadataBar.kt` |
| 67 | `app/src/main/java/com/euthopiar/ui/components/HeroStretchOverscroll.kt` | `app/src/main/java/com/tavro/ui/components/HeroStretchOverscroll.kt` |
| 68 | `app/src/main/java/com/euthopiar/ui/components/HomeUpdateBanner.kt` | `app/src/main/java/com/tavro/ui/components/HomeUpdateBanner.kt` |
| 69 | `app/src/main/java/com/euthopiar/ui/components/MediaCard.kt` | `app/src/main/java/com/tavro/ui/components/MediaCard.kt` |
| 70 | `app/src/main/java/com/euthopiar/ui/components/MediaQuickActionsSheet.kt` | `app/src/main/java/com/tavro/ui/components/MediaQuickActionsSheet.kt` |
| 71 | `app/src/main/java/com/euthopiar/ui/components/MetaLine.kt` | `app/src/main/java/com/tavro/ui/components/MetaLine.kt` |
| 72 | `app/src/main/java/com/euthopiar/ui/components/MetadataBadges.kt` | `app/src/main/java/com/tavro/ui/components/MetadataBadges.kt` |
| 73 | `app/src/main/java/com/euthopiar/ui/components/OfflineBanner.kt` | `app/src/main/java/com/tavro/ui/components/OfflineBanner.kt` |
| 74 | `app/src/main/java/com/euthopiar/ui/components/OnboardingStepHeader.kt` | `app/src/main/java/com/tavro/ui/components/OnboardingStepHeader.kt` |
| 75 | `app/src/main/java/com/euthopiar/ui/components/P2pConsentDialog.kt` | `app/src/main/java/com/tavro/ui/components/P2pConsentDialog.kt` |
| 76 | `app/src/main/java/com/euthopiar/ui/components/PosterCard.kt` | `app/src/main/java/com/tavro/ui/components/PosterCard.kt` |
| 77 | `app/src/main/java/com/euthopiar/ui/components/PrimaryButton.kt` | `app/src/main/java/com/tavro/ui/components/PrimaryButton.kt` |
| 78 | `app/src/main/java/com/euthopiar/ui/components/ProgressBarThin.kt` | `app/src/main/java/com/tavro/ui/components/ProgressBarThin.kt` |
| 79 | `app/src/main/java/com/euthopiar/ui/components/SecondaryButton.kt` | `app/src/main/java/com/tavro/ui/components/SecondaryButton.kt` |
| 80 | `app/src/main/java/com/euthopiar/ui/components/SectionHeader.kt` | `app/src/main/java/com/tavro/ui/components/SectionHeader.kt` |
| 81 | `app/src/main/java/com/euthopiar/ui/components/SettingsComponents.kt` | `app/src/main/java/com/tavro/ui/components/SettingsComponents.kt` |
| 82 | `app/src/main/java/com/euthopiar/ui/components/SharedTransitionHelper.kt` | `app/src/main/java/com/tavro/ui/components/SharedTransitionHelper.kt` |
| 83 | `app/src/main/java/com/euthopiar/ui/components/SnapWheelSelector.kt` | `app/src/main/java/com/tavro/ui/components/SnapWheelSelector.kt` |
| 84 | `app/src/main/java/com/euthopiar/ui/components/EuthopiarGlassDialog.kt` | `app/src/main/java/com/tavro/ui/components/TavroGlassDialog.kt` |
| 85 | `app/src/main/java/com/euthopiar/ui/components/TopHeaderBar.kt` | `app/src/main/java/com/tavro/ui/components/TopHeaderBar.kt` |
| 86 | `app/src/main/java/com/euthopiar/ui/components/TopTenRow.kt` | `app/src/main/java/com/tavro/ui/components/TopTenRow.kt` |
| 87 | `app/src/main/java/com/euthopiar/ui/components/TrailerPlayerSurface.kt` | `app/src/main/java/com/tavro/ui/components/TrailerPlayerSurface.kt` |
| 88 | `app/src/main/java/com/euthopiar/ui/components/TvFocus.kt` | `app/src/main/java/com/tavro/ui/components/TvFocus.kt` |
| 89 | `app/src/main/java/com/euthopiar/ui/components/UpdateInfoDialog.kt` | `app/src/main/java/com/tavro/ui/components/UpdateInfoDialog.kt` |
| 90 | `app/src/main/java/com/euthopiar/ui/components/VelvetAlertDialog.kt` | `app/src/main/java/com/tavro/ui/components/VelvetAlertDialog.kt` |
| 91 | `app/src/main/java/com/euthopiar/ui/details/AmbientBackdropPlayer.kt` | `app/src/main/java/com/tavro/ui/details/AmbientBackdropPlayer.kt` |
| 92 | `app/src/main/java/com/euthopiar/ui/details/DownloadQualitySheet.kt` | `app/src/main/java/com/tavro/ui/details/DownloadQualitySheet.kt` |
| 93 | `app/src/main/java/com/euthopiar/ui/details/LetterboxDetector.kt` | `app/src/main/java/com/tavro/ui/details/LetterboxDetector.kt` |
| 94 | `app/src/main/java/com/euthopiar/ui/details/LetterboxSampler.kt` | `app/src/main/java/com/tavro/ui/details/LetterboxSampler.kt` |
| 95 | `app/src/main/java/com/euthopiar/ui/details/MediaDetailsScreen.kt` | `app/src/main/java/com/tavro/ui/details/MediaDetailsScreen.kt` |
| 96 | `app/src/main/java/com/euthopiar/ui/details/MediaDetailsViewModel.kt` | `app/src/main/java/com/tavro/ui/details/MediaDetailsViewModel.kt` |
| 97 | `app/src/main/java/com/euthopiar/ui/details/NoStreamingEngineDialog.kt` | `app/src/main/java/com/tavro/ui/details/NoStreamingEngineDialog.kt` |
| 98 | `app/src/main/java/com/euthopiar/ui/details/PlaybackTarget.kt` | `app/src/main/java/com/tavro/ui/details/PlaybackTarget.kt` |
| 99 | `app/src/main/java/com/euthopiar/ui/details/SeasonSheet.kt` | `app/src/main/java/com/tavro/ui/details/SeasonSheet.kt` |
| 100 | `app/src/main/java/com/euthopiar/ui/details/YoutubeChunkedDataSourceFactory.kt` | `app/src/main/java/com/tavro/ui/details/YoutubeChunkedDataSourceFactory.kt` |
| 101 | `app/src/main/java/com/euthopiar/ui/details/downloads/BatchDownloadCoordinator.kt` | `app/src/main/java/com/tavro/ui/details/downloads/BatchDownloadCoordinator.kt` |
| 102 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadHeroCard.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadHeroCard.kt` |
| 103 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadSkeleton.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadSkeleton.kt` |
| 104 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadSourceRow.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadSourceRow.kt` |
| 105 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadSourcesSheet.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadSourcesSheet.kt` |
| 106 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadStreamResolver.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadStreamResolver.kt` |
| 107 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadTabs.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadTabs.kt` |
| 108 | `app/src/main/java/com/euthopiar/ui/details/downloads/DownloadTokens.kt` | `app/src/main/java/com/tavro/ui/details/downloads/DownloadTokens.kt` |
| 109 | `app/src/main/java/com/euthopiar/ui/details/downloads/MultiEpisodeDownloadPlanner.kt` | `app/src/main/java/com/tavro/ui/details/downloads/MultiEpisodeDownloadPlanner.kt` |
| 110 | `app/src/main/java/com/euthopiar/ui/details/downloads/MultiEpisodeDownloadSheet.kt` | `app/src/main/java/com/tavro/ui/details/downloads/MultiEpisodeDownloadSheet.kt` |
| 111 | `app/src/main/java/com/euthopiar/ui/details/sheets/MediaDetailsActionSheets.kt` | `app/src/main/java/com/tavro/ui/details/sheets/MediaDetailsActionSheets.kt` |
| 112 | `app/src/main/java/com/euthopiar/ui/gifts/CreatorGiftDialogs.kt` | `app/src/main/java/com/tavro/ui/gifts/CreatorGiftDialogs.kt` |
| 113 | `app/src/main/java/com/euthopiar/ui/gifts/GiftBoxScreen.kt` | `app/src/main/java/com/tavro/ui/gifts/GiftBoxScreen.kt` |
| 114 | `app/src/main/java/com/euthopiar/ui/gifts/HomeGiftBanner.kt` | `app/src/main/java/com/tavro/ui/gifts/HomeGiftBanner.kt` |
| 115 | `app/src/main/java/com/euthopiar/ui/gifts/PixelArtBannerBackdrop.kt` | `app/src/main/java/com/tavro/ui/gifts/PixelArtBannerBackdrop.kt` |
| 116 | `app/src/main/java/com/euthopiar/ui/gifts/SupporterPreviewTease.kt` | `app/src/main/java/com/tavro/ui/gifts/SupporterPreviewTease.kt` |
| 117 | `app/src/main/java/com/euthopiar/ui/gifts/SupportersWallScreen.kt` | `app/src/main/java/com/tavro/ui/gifts/SupportersWallScreen.kt` |
| 118 | `app/src/main/java/com/euthopiar/ui/gifts/TierChoicePickerDialog.kt` | `app/src/main/java/com/tavro/ui/gifts/TierChoicePickerDialog.kt` |
| 119 | `app/src/main/java/com/euthopiar/ui/home/HomeScreen.kt` | `app/src/main/java/com/tavro/ui/home/HomeScreen.kt` |
| 120 | `app/src/main/java/com/euthopiar/ui/home/HomeViewModel.kt` | `app/src/main/java/com/tavro/ui/home/HomeViewModel.kt` |
| 121 | `app/src/main/java/com/euthopiar/ui/icons/LucideIcons.kt` | `app/src/main/java/com/tavro/ui/icons/LucideIcons.kt` |
| 122 | `app/src/main/java/com/euthopiar/ui/icons/EuthopiarIcons.kt` | `app/src/main/java/com/tavro/ui/icons/TavroIcons.kt` |
| 123 | `app/src/main/java/com/euthopiar/ui/library/LibraryScreen.kt` | `app/src/main/java/com/tavro/ui/library/LibraryScreen.kt` |
| 124 | `app/src/main/java/com/euthopiar/ui/library/LibraryTokens.kt` | `app/src/main/java/com/tavro/ui/library/LibraryTokens.kt` |
| 125 | `app/src/main/java/com/euthopiar/ui/library/LibraryViewModel.kt` | `app/src/main/java/com/tavro/ui/library/LibraryViewModel.kt` |
| 126 | `app/src/main/java/com/euthopiar/ui/library/components/AddToPlaylistSheet.kt` | `app/src/main/java/com/tavro/ui/library/components/AddToPlaylistSheet.kt` |
| 127 | `app/src/main/java/com/euthopiar/ui/library/components/ContinueWatchingCard.kt` | `app/src/main/java/com/tavro/ui/library/components/ContinueWatchingCard.kt` |
| 128 | `app/src/main/java/com/euthopiar/ui/library/components/CreatePlaylistDialog.kt` | `app/src/main/java/com/tavro/ui/library/components/CreatePlaylistDialog.kt` |
| 129 | `app/src/main/java/com/euthopiar/ui/library/components/DownloadProgressRing.kt` | `app/src/main/java/com/tavro/ui/library/components/DownloadProgressRing.kt` |
| 130 | `app/src/main/java/com/euthopiar/ui/library/components/LibrarySharedComponents.kt` | `app/src/main/java/com/tavro/ui/library/components/LibrarySharedComponents.kt` |
| 131 | `app/src/main/java/com/euthopiar/ui/library/components/OfflineBadge.kt` | `app/src/main/java/com/tavro/ui/library/components/OfflineBadge.kt` |
| 132 | `app/src/main/java/com/euthopiar/ui/library/components/PlaylistMosaic.kt` | `app/src/main/java/com/tavro/ui/library/components/PlaylistMosaic.kt` |
| 133 | `app/src/main/java/com/euthopiar/ui/library/components/SelectionIndicator.kt` | `app/src/main/java/com/tavro/ui/library/components/SelectionIndicator.kt` |
| 134 | `app/src/main/java/com/euthopiar/ui/library/components/StorageMeter.kt` | `app/src/main/java/com/tavro/ui/library/components/StorageMeter.kt` |
| 135 | `app/src/main/java/com/euthopiar/ui/library/tabs/DownloadsLedgerTab.kt` | `app/src/main/java/com/tavro/ui/library/tabs/DownloadsLedgerTab.kt` |
| 136 | `app/src/main/java/com/euthopiar/ui/library/tabs/PlaylistDetailView.kt` | `app/src/main/java/com/tavro/ui/library/tabs/PlaylistDetailView.kt` |
| 137 | `app/src/main/java/com/euthopiar/ui/library/tabs/PlaylistsTab.kt` | `app/src/main/java/com/tavro/ui/library/tabs/PlaylistsTab.kt` |
| 138 | `app/src/main/java/com/euthopiar/ui/library/tabs/SavedWallTab.kt` | `app/src/main/java/com/tavro/ui/library/tabs/SavedWallTab.kt` |
| 139 | `app/src/main/java/com/euthopiar/ui/longpress/GlassMenuSheet.kt` | `app/src/main/java/com/tavro/ui/longpress/GlassMenuSheet.kt` |
| 140 | `app/src/main/java/com/euthopiar/ui/longpress/LongPressHost.kt` | `app/src/main/java/com/tavro/ui/longpress/LongPressHost.kt` |
| 141 | `app/src/main/java/com/euthopiar/ui/longpress/LongPressStyle.kt` | `app/src/main/java/com/tavro/ui/longpress/LongPressStyle.kt` |
| 142 | `app/src/main/java/com/euthopiar/ui/longpress/SharedParts.kt` | `app/src/main/java/com/tavro/ui/longpress/SharedParts.kt` |
| 143 | `app/src/main/java/com/euthopiar/ui/longpress/SheetActions.kt` | `app/src/main/java/com/tavro/ui/longpress/SheetActions.kt` |
| 144 | `app/src/main/java/com/euthopiar/ui/longpress/SheetItem.kt` | `app/src/main/java/com/tavro/ui/longpress/SheetItem.kt` |
| 145 | `app/src/main/java/com/euthopiar/ui/longpress/TrailerCardSheet.kt` | `app/src/main/java/com/tavro/ui/longpress/TrailerCardSheet.kt` |
| 146 | `app/src/main/java/com/euthopiar/ui/navigation/AppNavHost.kt` | `app/src/main/java/com/tavro/ui/navigation/AppNavHost.kt` |
| 147 | `app/src/main/java/com/euthopiar/ui/navigation/FloatingNavbar.kt` | `app/src/main/java/com/tavro/ui/navigation/FloatingNavbar.kt` |
| 148 | `app/src/main/java/com/euthopiar/ui/navigation/NavigationEvents.kt` | `app/src/main/java/com/tavro/ui/navigation/NavigationEvents.kt` |
| 149 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingAtmosphere.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingAtmosphere.kt` |
| 150 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingChoiceCard.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingChoiceCard.kt` |
| 151 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingComponents.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingComponents.kt` |
| 152 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingJellyIndicator.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingJellyIndicator.kt` |
| 153 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingPosterMarquee.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingPosterMarquee.kt` |
| 154 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingScreen.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingScreen.kt` |
| 155 | `app/src/main/java/com/euthopiar/ui/onboarding/OnboardingViewModel.kt` | `app/src/main/java/com/tavro/ui/onboarding/OnboardingViewModel.kt` |
| 156 | `app/src/main/java/com/euthopiar/ui/player/AudioDspManager.kt` | `app/src/main/java/com/tavro/ui/player/AudioDspManager.kt` |
| 157 | `app/src/main/java/com/euthopiar/ui/player/CastController.kt` | `app/src/main/java/com/tavro/ui/player/CastController.kt` |
| 158 | `app/src/main/java/com/euthopiar/ui/player/CastPickerSheet.kt` | `app/src/main/java/com/tavro/ui/player/CastPickerSheet.kt` |
| 159 | `app/src/main/java/com/euthopiar/ui/player/DisguisedHlsDataSource.kt` | `app/src/main/java/com/tavro/ui/player/DisguisedHlsDataSource.kt` |
| 160 | `app/src/main/java/com/euthopiar/ui/player/EpisodeSelectorPanel.kt` | `app/src/main/java/com/tavro/ui/player/EpisodeSelectorPanel.kt` |
| 161 | `app/src/main/java/com/euthopiar/ui/player/ExternalPlaybackHelper.kt` | `app/src/main/java/com/tavro/ui/player/ExternalPlaybackHelper.kt` |
| 162 | `app/src/main/java/com/euthopiar/ui/player/ExternalSubtitleEngine.kt` | `app/src/main/java/com/tavro/ui/player/ExternalSubtitleEngine.kt` |
| 163 | `app/src/main/java/com/euthopiar/ui/player/FailoverPill.kt` | `app/src/main/java/com/tavro/ui/player/FailoverPill.kt` |
| 164 | `app/src/main/java/com/euthopiar/ui/player/MasqueradedMimeDataSource.kt` | `app/src/main/java/com/tavro/ui/player/MasqueradedMimeDataSource.kt` |
| 165 | `app/src/main/java/com/euthopiar/ui/player/NextEpisodeCountdownOverlay.kt` | `app/src/main/java/com/tavro/ui/player/NextEpisodeCountdownOverlay.kt` |
| 166 | `app/src/main/java/com/euthopiar/ui/player/PipController.kt` | `app/src/main/java/com/tavro/ui/player/PipController.kt` |
| 167 | `app/src/main/java/com/euthopiar/ui/player/PlayerControls.kt` | `app/src/main/java/com/tavro/ui/player/PlayerControls.kt` |
| 168 | `app/src/main/java/com/euthopiar/ui/player/PlayerGestures.kt` | `app/src/main/java/com/tavro/ui/player/PlayerGestures.kt` |
| 169 | `app/src/main/java/com/euthopiar/ui/player/PlayerMotionMath.kt` | `app/src/main/java/com/tavro/ui/player/PlayerMotionMath.kt` |
| 170 | `app/src/main/java/com/euthopiar/ui/player/PlayerScreen.kt` | `app/src/main/java/com/tavro/ui/player/PlayerScreen.kt` |
| 171 | `app/src/main/java/com/euthopiar/ui/player/PlayerSheets.kt` | `app/src/main/java/com/tavro/ui/player/PlayerSheets.kt` |
| 172 | `app/src/main/java/com/euthopiar/ui/player/PlayerSidePanel.kt` | `app/src/main/java/com/tavro/ui/player/PlayerSidePanel.kt` |
| 173 | `app/src/main/java/com/euthopiar/ui/player/PlayerTokens.kt` | `app/src/main/java/com/tavro/ui/player/PlayerTokens.kt` |
| 174 | `app/src/main/java/com/euthopiar/ui/player/PlayerViewModel.kt` | `app/src/main/java/com/tavro/ui/player/PlayerViewModel.kt` |
| 175 | `app/src/main/java/com/euthopiar/ui/player/QualityPreference.kt` | `app/src/main/java/com/tavro/ui/player/QualityPreference.kt` |
| 176 | `app/src/main/java/com/euthopiar/ui/player/ResponseHeaderOverridingDataSource.kt` | `app/src/main/java/com/tavro/ui/player/ResponseHeaderOverridingDataSource.kt` |
| 177 | `app/src/main/java/com/euthopiar/ui/player/SanitizingDashManifestParser.kt` | `app/src/main/java/com/tavro/ui/player/SanitizingDashManifestParser.kt` |
| 178 | `app/src/main/java/com/euthopiar/ui/player/SeekableExtractorsFactory.kt` | `app/src/main/java/com/tavro/ui/player/SeekableExtractorsFactory.kt` |
| 179 | `app/src/main/java/com/euthopiar/ui/player/SkipIntroOverlay.kt` | `app/src/main/java/com/tavro/ui/player/SkipIntroOverlay.kt` |
| 180 | `app/src/main/java/com/euthopiar/ui/player/StreamingPlaybackCacheManager.kt` | `app/src/main/java/com/tavro/ui/player/StreamingPlaybackCacheManager.kt` |
| 181 | `app/src/main/java/com/euthopiar/ui/player/SubtitleParser.kt` | `app/src/main/java/com/tavro/ui/player/SubtitleParser.kt` |
| 182 | `app/src/main/java/com/euthopiar/ui/player/VideoDecoderMode.kt` | `app/src/main/java/com/tavro/ui/player/VideoDecoderMode.kt` |
| 183 | `app/src/main/java/com/euthopiar/ui/player/sequential/DynamicClusterSeekMap.kt` | `app/src/main/java/com/tavro/ui/player/sequential/DynamicClusterSeekMap.kt` |
| 184 | `app/src/main/java/com/euthopiar/ui/player/sequential/EbmlClusterStreamScanner.kt` | `app/src/main/java/com/tavro/ui/player/sequential/EbmlClusterStreamScanner.kt` |
| 185 | `app/src/main/java/com/euthopiar/ui/player/sequential/LoopbackMatroskaExtractorsFactory.kt` | `app/src/main/java/com/tavro/ui/player/sequential/LoopbackMatroskaExtractorsFactory.kt` |
| 186 | `app/src/main/java/com/euthopiar/ui/player/sequential/MatroskaClusterIndex.kt` | `app/src/main/java/com/tavro/ui/player/sequential/MatroskaClusterIndex.kt` |
| 187 | `app/src/main/java/com/euthopiar/ui/player/sequential/SequentialMatroskaExtractorsFactory.kt` | `app/src/main/java/com/tavro/ui/player/sequential/SequentialMatroskaExtractorsFactory.kt` |
| 188 | `app/src/main/java/com/euthopiar/ui/player/sequential/SequentialStreamDataSource.kt` | `app/src/main/java/com/tavro/ui/player/sequential/SequentialStreamDataSource.kt` |
| 189 | `app/src/main/java/com/euthopiar/ui/player/sequential/SequentialStreamManager.kt` | `app/src/main/java/com/tavro/ui/player/sequential/SequentialStreamManager.kt` |
| 190 | `app/src/main/java/com/euthopiar/ui/player/sequential/SequentialStreamSession.kt` | `app/src/main/java/com/tavro/ui/player/sequential/SequentialStreamSession.kt` |
| 191 | `app/src/main/java/com/euthopiar/ui/player/subtitles/AssSubtitleParser.kt` | `app/src/main/java/com/tavro/ui/player/subtitles/AssSubtitleParser.kt` |
| 192 | `app/src/main/java/com/euthopiar/ui/player/subtitles/SubtitlePreset.kt` | `app/src/main/java/com/tavro/ui/player/subtitles/SubtitlePreset.kt` |
| 193 | `app/src/main/java/com/euthopiar/ui/profile/DetroitAvatarUploadDialog.kt` | `app/src/main/java/com/tavro/ui/profile/DetroitAvatarUploadDialog.kt` |
| 194 | `app/src/main/java/com/euthopiar/ui/profile/DetroitCircleCropDialog.kt` | `app/src/main/java/com/tavro/ui/profile/DetroitCircleCropDialog.kt` |
| 195 | `app/src/main/java/com/euthopiar/ui/profile/DetroitPinDialog.kt` | `app/src/main/java/com/tavro/ui/profile/DetroitPinDialog.kt` |
| 196 | `app/src/main/java/com/euthopiar/ui/profile/DetroitProfileUnlockDialog.kt` | `app/src/main/java/com/tavro/ui/profile/DetroitProfileUnlockDialog.kt` |
| 197 | `app/src/main/java/com/euthopiar/ui/profile/ImageCropUtils.kt` | `app/src/main/java/com/tavro/ui/profile/ImageCropUtils.kt` |
| 198 | `app/src/main/java/com/euthopiar/ui/profile/ManageProfileDialog.kt` | `app/src/main/java/com/tavro/ui/profile/ManageProfileDialog.kt` |
| 199 | `app/src/main/java/com/euthopiar/ui/profile/PinComponents.kt` | `app/src/main/java/com/tavro/ui/profile/PinComponents.kt` |
| 200 | `app/src/main/java/com/euthopiar/ui/profile/ProfileAvatarImage.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileAvatarImage.kt` |
| 201 | `app/src/main/java/com/euthopiar/ui/profile/ProfileGlassComponents.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileGlassComponents.kt` |
| 202 | `app/src/main/java/com/euthopiar/ui/profile/ProfileManagementSheet.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileManagementSheet.kt` |
| 203 | `app/src/main/java/com/euthopiar/ui/profile/ProfileScreen.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileScreen.kt` |
| 204 | `app/src/main/java/com/euthopiar/ui/profile/ProfileSelectorSheet.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileSelectorSheet.kt` |
| 205 | `app/src/main/java/com/euthopiar/ui/profile/ProfileStudioSheet.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileStudioSheet.kt` |
| 206 | `app/src/main/java/com/euthopiar/ui/profile/ProfileSubpageScreen.kt` | `app/src/main/java/com/tavro/ui/profile/ProfileSubpageScreen.kt` |
| 207 | `app/src/main/java/com/euthopiar/ui/profile/QuickProfileSwitcherDialog.kt` | `app/src/main/java/com/tavro/ui/profile/QuickProfileSwitcherDialog.kt` |
| 208 | `app/src/main/java/com/euthopiar/ui/search/InPluginSearchOverlay.kt` | `app/src/main/java/com/tavro/ui/search/InPluginSearchOverlay.kt` |
| 209 | `app/src/main/java/com/euthopiar/ui/search/SearchComponents.kt` | `app/src/main/java/com/tavro/ui/search/SearchComponents.kt` |
| 210 | `app/src/main/java/com/euthopiar/ui/search/SearchScreen.kt` | `app/src/main/java/com/tavro/ui/search/SearchScreen.kt` |
| 211 | `app/src/main/java/com/euthopiar/ui/search/SearchViewModel.kt` | `app/src/main/java/com/tavro/ui/search/SearchViewModel.kt` |
| 212 | `app/src/main/java/com/euthopiar/ui/settings/PluginManagerScreen.kt` | `app/src/main/java/com/tavro/ui/settings/PluginManagerScreen.kt` |
| 213 | `app/src/main/java/com/euthopiar/ui/settings/PluginManagerViewModel.kt` | `app/src/main/java/com/tavro/ui/settings/PluginManagerViewModel.kt` |
| 214 | `app/src/main/java/com/euthopiar/ui/settings/SettingsRootScreen.kt` | `app/src/main/java/com/tavro/ui/settings/SettingsRootScreen.kt` |
| 215 | `app/src/main/java/com/euthopiar/ui/settings/components/GoogleCloudAccountCard.kt` | `app/src/main/java/com/tavro/ui/settings/components/GoogleCloudAccountCard.kt` |
| 216 | `app/src/main/java/com/euthopiar/ui/settings/components/IntegrationConnectDialogs.kt` | `app/src/main/java/com/tavro/ui/settings/components/IntegrationConnectDialogs.kt` |
| 217 | `app/src/main/java/com/euthopiar/ui/settings/components/SettingsOverhaulComponents.kt` | `app/src/main/java/com/tavro/ui/settings/components/SettingsOverhaulComponents.kt` |
| 218 | `app/src/main/java/com/euthopiar/ui/settings/models/SettingsModels.kt` | `app/src/main/java/com/tavro/ui/settings/models/SettingsModels.kt` |
| 219 | `app/src/main/java/com/euthopiar/ui/settings/pages/AboutSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/AboutSettingsPage.kt` |
| 220 | `app/src/main/java/com/euthopiar/ui/settings/pages/AppearanceSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/AppearanceSettingsPage.kt` |
| 221 | `app/src/main/java/com/euthopiar/ui/settings/pages/AppearanceSettingsViewModel.kt` | `app/src/main/java/com/tavro/ui/settings/pages/AppearanceSettingsViewModel.kt` |
| 222 | `app/src/main/java/com/euthopiar/ui/settings/pages/CatalogRegionsSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/CatalogRegionsSettingsPage.kt` |
| 223 | `app/src/main/java/com/euthopiar/ui/settings/pages/IntegrationsSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/IntegrationsSettingsPage.kt` |
| 224 | `app/src/main/java/com/euthopiar/ui/settings/pages/IntegrationsSettingsViewModel.kt` | `app/src/main/java/com/tavro/ui/settings/pages/IntegrationsSettingsViewModel.kt` |
| 225 | `app/src/main/java/com/euthopiar/ui/settings/pages/PlaybackSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/PlaybackSettingsPage.kt` |
| 226 | `app/src/main/java/com/euthopiar/ui/settings/pages/PlaybackSettingsViewModel.kt` | `app/src/main/java/com/tavro/ui/settings/pages/PlaybackSettingsViewModel.kt` |
| 227 | `app/src/main/java/com/euthopiar/ui/settings/pages/PluginsSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/PluginsSettingsPage.kt` |
| 228 | `app/src/main/java/com/euthopiar/ui/settings/pages/RepoPluginsScreen.kt` | `app/src/main/java/com/tavro/ui/settings/pages/RepoPluginsScreen.kt` |
| 229 | `app/src/main/java/com/euthopiar/ui/settings/pages/StorageSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/StorageSettingsPage.kt` |
| 230 | `app/src/main/java/com/euthopiar/ui/settings/pages/StorageSettingsViewModel.kt` | `app/src/main/java/com/tavro/ui/settings/pages/StorageSettingsViewModel.kt` |
| 231 | `app/src/main/java/com/euthopiar/ui/settings/pages/SupportEuthopiarSheet.kt` | `app/src/main/java/com/tavro/ui/settings/pages/SupportTavroSheet.kt` |
| 232 | `app/src/main/java/com/euthopiar/ui/settings/pages/TvCompanionSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/TvCompanionSettingsPage.kt` |
| 233 | `app/src/main/java/com/euthopiar/ui/settings/pages/UpdateSettingsPage.kt` | `app/src/main/java/com/tavro/ui/settings/pages/UpdateSettingsPage.kt` |
| 234 | `app/src/main/java/com/euthopiar/ui/settings/plugins/PluginsGlassComponents.kt` | `app/src/main/java/com/tavro/ui/settings/plugins/PluginsGlassComponents.kt` |
| 235 | `app/src/main/java/com/euthopiar/ui/settings/plugins/ProviderDetailSheet.kt` | `app/src/main/java/com/tavro/ui/settings/plugins/ProviderDetailSheet.kt` |
| 236 | `app/src/main/java/com/euthopiar/ui/settings/search/SettingsSearch.kt` | `app/src/main/java/com/tavro/ui/settings/search/SettingsSearch.kt` |
| 237 | `app/src/main/java/com/euthopiar/ui/splash/AppIgnitionSequence.kt` | `app/src/main/java/com/tavro/ui/splash/AppIgnitionSequence.kt` |
| 238 | `app/src/main/java/com/euthopiar/ui/splash/AppLaunchCoordinator.kt` | `app/src/main/java/com/tavro/ui/splash/AppLaunchCoordinator.kt` |
| 239 | `app/src/main/java/com/euthopiar/ui/splash/CinematicSplashScreen.kt` | `app/src/main/java/com/tavro/ui/splash/CinematicSplashScreen.kt` |
| 240 | `app/src/main/java/com/euthopiar/ui/theme/Adaptive.kt` | `app/src/main/java/com/tavro/ui/theme/Adaptive.kt` |
| 241 | `app/src/main/java/com/euthopiar/ui/theme/Color.kt` | `app/src/main/java/com/tavro/ui/theme/Color.kt` |
| 242 | `app/src/main/java/com/euthopiar/ui/theme/Dimens.kt` | `app/src/main/java/com/tavro/ui/theme/Dimens.kt` |
| 243 | `app/src/main/java/com/euthopiar/ui/theme/GlassDefaults.kt` | `app/src/main/java/com/tavro/ui/theme/GlassDefaults.kt` |
| 244 | `app/src/main/java/com/euthopiar/ui/theme/ItemRemovalMotion.kt` | `app/src/main/java/com/tavro/ui/theme/ItemRemovalMotion.kt` |
| 245 | `app/src/main/java/com/euthopiar/ui/theme/LiquidGlass.kt` | `app/src/main/java/com/tavro/ui/theme/LiquidGlass.kt` |
| 246 | `app/src/main/java/com/euthopiar/ui/theme/LiquidGlassEffects.kt` | `app/src/main/java/com/tavro/ui/theme/LiquidGlassEffects.kt` |
| 247 | `app/src/main/java/com/euthopiar/ui/theme/LiquidGlassTokens.kt` | `app/src/main/java/com/tavro/ui/theme/LiquidGlassTokens.kt` |
| 248 | `app/src/main/java/com/euthopiar/ui/theme/Motion.kt` | `app/src/main/java/com/tavro/ui/theme/Motion.kt` |
| 249 | `app/src/main/java/com/euthopiar/ui/theme/Scrims.kt` | `app/src/main/java/com/tavro/ui/theme/Scrims.kt` |
| 250 | `app/src/main/java/com/euthopiar/ui/theme/Shape.kt` | `app/src/main/java/com/tavro/ui/theme/Shape.kt` |
| 251 | `app/src/main/java/com/euthopiar/ui/theme/SubtitleColors.kt` | `app/src/main/java/com/tavro/ui/theme/SubtitleColors.kt` |
| 252 | `app/src/main/java/com/euthopiar/ui/theme/EuthopiarGlassTokens.kt` | `app/src/main/java/com/tavro/ui/theme/TavroGlassTokens.kt` |
| 253 | `app/src/main/java/com/euthopiar/ui/theme/EuthopiarHeaderTokens.kt` | `app/src/main/java/com/tavro/ui/theme/TavroHeaderTokens.kt` |
| 254 | `app/src/main/java/com/euthopiar/ui/theme/Theme.kt` | `app/src/main/java/com/tavro/ui/theme/Theme.kt` |
| 255 | `app/src/main/java/com/euthopiar/ui/theme/Type.kt` | `app/src/main/java/com/tavro/ui/theme/Type.kt` |
| 256 | `app/src/main/java/com/euthopiar/ui/tv/TvCompanionSheet.kt` | `app/src/main/java/com/tavro/ui/tv/TvCompanionSheet.kt` |
| 257 | `app/src/main/java/com/euthopiar/ui/tv/TvRemotePadComponents.kt` | `app/src/main/java/com/tavro/ui/tv/TvRemotePadComponents.kt` |
| 258 | `app/src/main/java/com/euthopiar/ui/util/ActivityExtensions.kt` | `app/src/main/java/com/tavro/ui/util/ActivityExtensions.kt` |
| 259 | `app/src/main/java/com/euthopiar/ui/util/ConnectivityObserver.kt` | `app/src/main/java/com/tavro/ui/util/ConnectivityObserver.kt` |
| 260 | `app/src/main/java/com/euthopiar/ui/util/PosterColorExtractor.kt` | `app/src/main/java/com/tavro/ui/util/PosterColorExtractor.kt` |
| 261 | `app/src/main/java/com/euthopiar/ui/util/TrimTransparentTransformation.kt` | `app/src/main/java/com/tavro/ui/util/TrimTransparentTransformation.kt` |
| 262 | `app/src/main/java/com/euthopiar/ui/util/UserMessages.kt` | `app/src/main/java/com/tavro/ui/util/UserMessages.kt` |
| 263 | `app/src/main/java/com/euthopiar/ui/walkthrough/SpotlightWalkthroughOverlay.kt` | `app/src/main/java/com/tavro/ui/walkthrough/SpotlightWalkthroughOverlay.kt` |
| 264 | `app/src/main/java/com/euthopiar/ui/walkthrough/WalkthroughCoordinator.kt` | `app/src/main/java/com/tavro/ui/walkthrough/WalkthroughCoordinator.kt` |
| 265 | `app/src/main/res/layout/euthopiar_player_view.xml` | `app/src/main/res/layout/tavro_player_view.xml` |
| 266 | `app/src/test/java/com/euthopiar/Android10CompatibilityTest.kt` | `app/src/test/java/com/tavro/Android10CompatibilityTest.kt` |
| 267 | `app/src/test/java/com/euthopiar/data/cache/AppCacheManagerTest.kt` | `app/src/test/java/com/tavro/data/cache/AppCacheManagerTest.kt` |
| 268 | `app/src/test/java/com/euthopiar/data/gifts/AnimatedPixelAvatarCatalogTest.kt` | `app/src/test/java/com/tavro/data/gifts/AnimatedPixelAvatarCatalogTest.kt` |
| 269 | `app/src/test/java/com/euthopiar/data/gifts/GiftBoxAndFeatureGateTest.kt` | `app/src/test/java/com/tavro/data/gifts/GiftBoxAndFeatureGateTest.kt` |
| 270 | `app/src/test/java/com/euthopiar/data/gifts/GiftExclusivityAndPreferencesTest.kt` | `app/src/test/java/com/tavro/data/gifts/GiftExclusivityAndPreferencesTest.kt` |
| 271 | `app/src/test/java/com/euthopiar/data/local/AtomicJsonStoreTest.kt` | `app/src/test/java/com/tavro/data/local/AtomicJsonStoreTest.kt` |
| 272 | `app/src/test/java/com/euthopiar/data/local/ContinueWatchingDeduplicationTest.kt` | `app/src/test/java/com/tavro/data/local/ContinueWatchingDeduplicationTest.kt` |
| 273 | `app/src/test/java/com/euthopiar/data/preferences/PreferencesKeyMappingTest.kt` | `app/src/test/java/com/tavro/data/preferences/PreferencesKeyMappingTest.kt` |
| 274 | `app/src/test/java/com/euthopiar/data/repository/PlaylistRepositoryIntegrityTest.kt` | `app/src/test/java/com/tavro/data/repository/PlaylistRepositoryIntegrityTest.kt` |
| 275 | `app/src/test/java/com/euthopiar/data/repository/TopTenRepositoryTest.kt` | `app/src/test/java/com/tavro/data/repository/TopTenRepositoryTest.kt` |
| 276 | `app/src/test/java/com/euthopiar/data/sync/SupabaseSyncOptimizationTest.kt` | `app/src/test/java/com/tavro/data/sync/SupabaseSyncOptimizationTest.kt` |
| 277 | `app/src/test/java/com/euthopiar/data/sync/TrackerSyncOverlapTest.kt` | `app/src/test/java/com/tavro/data/sync/TrackerSyncOverlapTest.kt` |
| 278 | `app/src/test/java/com/euthopiar/data/tv/TvCompanionPersistenceTest.kt` | `app/src/test/java/com/tavro/data/tv/TvCompanionPersistenceTest.kt` |
| 279 | `app/src/test/java/com/euthopiar/data/tv/TvCompanionProtocolTest.kt` | `app/src/test/java/com/tavro/data/tv/TvCompanionProtocolTest.kt` |
| 280 | `app/src/test/java/com/euthopiar/download/BatchDownloadCoordinatorTest.kt` | `app/src/test/java/com/tavro/download/BatchDownloadCoordinatorTest.kt` |
| 281 | `app/src/test/java/com/euthopiar/download/DownloadBatch1IntegrityTest.kt` | `app/src/test/java/com/tavro/download/DownloadBatch1IntegrityTest.kt` |
| 282 | `app/src/test/java/com/euthopiar/download/DownloadRegressionV111Test.kt` | `app/src/test/java/com/tavro/download/DownloadRegressionV111Test.kt` |
| 283 | `app/src/test/java/com/euthopiar/download/DownloadResilienceAndSelfHealingTest.kt` | `app/src/test/java/com/tavro/download/DownloadResilienceAndSelfHealingTest.kt` |
| 284 | `app/src/test/java/com/euthopiar/download/DownloadStoragePreflightAndOrphanCleanupTest.kt` | `app/src/test/java/com/tavro/download/DownloadStoragePreflightAndOrphanCleanupTest.kt` |
| 285 | `app/src/test/java/com/euthopiar/download/MultiEpisodeBatchDownloadTest.kt` | `app/src/test/java/com/tavro/download/MultiEpisodeBatchDownloadTest.kt` |
| 286 | `app/src/test/java/com/euthopiar/ui/components/GlassOverlayLayeringAndIsolationTest.kt` | `app/src/test/java/com/tavro/ui/components/GlassOverlayLayeringAndIsolationTest.kt` |
| 287 | `app/src/test/java/com/euthopiar/ui/components/HeroCarouselOrientationTest.kt` | `app/src/test/java/com/tavro/ui/components/HeroCarouselOrientationTest.kt` |
| 288 | `app/src/test/java/com/euthopiar/ui/components/HeroCarouselOverhaulTest.kt` | `app/src/test/java/com/tavro/ui/components/HeroCarouselOverhaulTest.kt` |
| 289 | `app/src/test/java/com/euthopiar/ui/components/ReleaseChangelogParserTest.kt` | `app/src/test/java/com/tavro/ui/components/ReleaseChangelogParserTest.kt` |
| 290 | `app/src/test/java/com/euthopiar/ui/details/AmbientBackdropTrailerTest.kt` | `app/src/test/java/com/tavro/ui/details/AmbientBackdropTrailerTest.kt` |
| 291 | `app/src/test/java/com/euthopiar/ui/details/MediaDetailsImprovementsTest.kt` | `app/src/test/java/com/tavro/ui/details/MediaDetailsImprovementsTest.kt` |
| 292 | `app/src/test/java/com/euthopiar/ui/details/PlaybackTargetLiveTvTest.kt` | `app/src/test/java/com/tavro/ui/details/PlaybackTargetLiveTvTest.kt` |
| 293 | `app/src/test/java/com/euthopiar/ui/details/downloads/DownloadEditorialTest.kt` | `app/src/test/java/com/tavro/ui/details/downloads/DownloadEditorialTest.kt` |
| 294 | `app/src/test/java/com/euthopiar/ui/home/CatalogRowDeduplicationTest.kt` | `app/src/test/java/com/tavro/ui/home/CatalogRowDeduplicationTest.kt` |
| 295 | `app/src/test/java/com/euthopiar/ui/home/HomeAnimeTabTest.kt` | `app/src/test/java/com/tavro/ui/home/HomeAnimeTabTest.kt` |
| 296 | `app/src/test/java/com/euthopiar/ui/home/HomeLoadingTimingTest.kt` | `app/src/test/java/com/tavro/ui/home/HomeLoadingTimingTest.kt` |
| 297 | `app/src/test/java/com/euthopiar/ui/home/HomeScreenVirtualizationTest.kt` | `app/src/test/java/com/tavro/ui/home/HomeScreenVirtualizationTest.kt` |
| 298 | `app/src/test/java/com/euthopiar/ui/library/LibraryRedesignTest.kt` | `app/src/test/java/com/tavro/ui/library/LibraryRedesignTest.kt` |
| 299 | `app/src/test/java/com/euthopiar/ui/library/UndoAndNavbarConcentricGeometryTest.kt` | `app/src/test/java/com/tavro/ui/library/UndoAndNavbarConcentricGeometryTest.kt` |
| 300 | `app/src/test/java/com/euthopiar/ui/navigation/FloatingNavbarSlideTest.kt` | `app/src/test/java/com/tavro/ui/navigation/FloatingNavbarSlideTest.kt` |
| 301 | `app/src/test/java/com/euthopiar/ui/navigation/NavigationRoutingTest.kt` | `app/src/test/java/com/tavro/ui/navigation/NavigationRoutingTest.kt` |
| 302 | `app/src/test/java/com/euthopiar/ui/onboarding/OnboardingScreenTest.kt` | `app/src/test/java/com/tavro/ui/onboarding/OnboardingScreenTest.kt` |
| 303 | `app/src/test/java/com/euthopiar/ui/onboarding/OnboardingViewModelTest.kt` | `app/src/test/java/com/tavro/ui/onboarding/OnboardingViewModelTest.kt` |
| 304 | `app/src/test/java/com/euthopiar/ui/player/AdaptiveStreamQualitySelectionTest.kt` | `app/src/test/java/com/tavro/ui/player/AdaptiveStreamQualitySelectionTest.kt` |
| 305 | `app/src/test/java/com/euthopiar/ui/player/AudioDspAndMotionTest.kt` | `app/src/test/java/com/tavro/ui/player/AudioDspAndMotionTest.kt` |
| 306 | `app/src/test/java/com/euthopiar/ui/player/DisguisedHlsDataSourceTest.kt` | `app/src/test/java/com/tavro/ui/player/DisguisedHlsDataSourceTest.kt` |
| 307 | `app/src/test/java/com/euthopiar/ui/player/PlayerControlsModernizationTest.kt` | `app/src/test/java/com/tavro/ui/player/PlayerControlsModernizationTest.kt` |
| 308 | `app/src/test/java/com/euthopiar/ui/player/PlayerPlaybackSeekingTest.kt` | `app/src/test/java/com/tavro/ui/player/PlayerPlaybackSeekingTest.kt` |
| 309 | `app/src/test/java/com/euthopiar/ui/player/PlayerResolutionAndHudTest.kt` | `app/src/test/java/com/tavro/ui/player/PlayerResolutionAndHudTest.kt` |
| 310 | `app/src/test/java/com/euthopiar/ui/player/PlayerSmartFailoverTest.kt` | `app/src/test/java/com/tavro/ui/player/PlayerSmartFailoverTest.kt` |
| 311 | `app/src/test/java/com/euthopiar/ui/player/QualityPreferenceTest.kt` | `app/src/test/java/com/tavro/ui/player/QualityPreferenceTest.kt` |
| 312 | `app/src/test/java/com/euthopiar/ui/player/SanitizingDashManifestParserTest.kt` | `app/src/test/java/com/tavro/ui/player/SanitizingDashManifestParserTest.kt` |
| 313 | `app/src/test/java/com/euthopiar/ui/player/StreamingPlaybackRegressionTest.kt` | `app/src/test/java/com/tavro/ui/player/StreamingPlaybackRegressionTest.kt` |
| 314 | `app/src/test/java/com/euthopiar/ui/player/SubtitleParserTest.kt` | `app/src/test/java/com/tavro/ui/player/SubtitleParserTest.kt` |
| 315 | `app/src/test/java/com/euthopiar/ui/player/TieredStreamSelectionTest.kt` | `app/src/test/java/com/tavro/ui/player/TieredStreamSelectionTest.kt` |
| 316 | `app/src/test/java/com/euthopiar/ui/player/VideoDecoderSelectorPolicyTest.kt` | `app/src/test/java/com/tavro/ui/player/VideoDecoderSelectorPolicyTest.kt` |
| 317 | `app/src/test/java/com/euthopiar/ui/player/sequential/EbmlClusterStreamScannerTest.kt` | `app/src/test/java/com/tavro/ui/player/sequential/EbmlClusterStreamScannerTest.kt` |
| 318 | `app/src/test/java/com/euthopiar/ui/player/sequential/LoopbackMatroskaExtractorsFactoryTest.kt` | `app/src/test/java/com/tavro/ui/player/sequential/LoopbackMatroskaExtractorsFactoryTest.kt` |
| 319 | `app/src/test/java/com/euthopiar/ui/player/sequential/SequentialMatroskaExtractorsFactoryTest.kt` | `app/src/test/java/com/tavro/ui/player/sequential/SequentialMatroskaExtractorsFactoryTest.kt` |
| 320 | `app/src/test/java/com/euthopiar/ui/player/sequential/SequentialStreamManagerTest.kt` | `app/src/test/java/com/tavro/ui/player/sequential/SequentialStreamManagerTest.kt` |
| 321 | `app/src/test/java/com/euthopiar/ui/player/subtitles/AssSubtitleParserTest.kt` | `app/src/test/java/com/tavro/ui/player/subtitles/AssSubtitleParserTest.kt` |
| 322 | `app/src/test/java/com/euthopiar/ui/profile/ProfileLockSessionTest.kt` | `app/src/test/java/com/tavro/ui/profile/ProfileLockSessionTest.kt` |
| 323 | `app/src/test/java/com/euthopiar/ui/screenshot/VisualRegressionScalingTest.kt` | `app/src/test/java/com/tavro/ui/screenshot/VisualRegressionScalingTest.kt` |
| 324 | `app/src/test/java/com/euthopiar/ui/search/SearchViewModelTest.kt` | `app/src/test/java/com/tavro/ui/search/SearchViewModelTest.kt` |
| 325 | `app/src/test/java/com/euthopiar/ui/settings/SettingsPagesOverhaulTest.kt` | `app/src/test/java/com/tavro/ui/settings/SettingsPagesOverhaulTest.kt` |
| 326 | `app/src/test/java/com/euthopiar/ui/settings/StorageSettingsCacheCalculationTest.kt` | `app/src/test/java/com/tavro/ui/settings/StorageSettingsCacheCalculationTest.kt` |
| 327 | `app/src/test/java/com/euthopiar/ui/settings/plugins/PluginsCrashDetectionTest.kt` | `app/src/test/java/com/tavro/ui/settings/plugins/PluginsCrashDetectionTest.kt` |
| 328 | `app/src/test/java/com/euthopiar/ui/settings/plugins/PluginsRedesignLogicTest.kt` | `app/src/test/java/com/tavro/ui/settings/plugins/PluginsRedesignLogicTest.kt` |
| 329 | `app/src/test/java/com/euthopiar/ui/splash/AppIgnitionMotionTest.kt` | `app/src/test/java/com/tavro/ui/splash/AppIgnitionMotionTest.kt` |
| 330 | `app/src/test/java/com/euthopiar/ui/theme/AdaptiveLayoutTest.kt` | `app/src/test/java/com/tavro/ui/theme/AdaptiveLayoutTest.kt` |
| 331 | `app/src/test/java/com/euthopiar/ui/theme/ItemRemovalMotionTest.kt` | `app/src/test/java/com/tavro/ui/theme/ItemRemovalMotionTest.kt` |
| 332 | `app/src/test/java/com/euthopiar/ui/theme/LiquidAndAppleHazeTokensTest.kt` | `app/src/test/java/com/tavro/ui/theme/LiquidAndAppleHazeTokensTest.kt` |
| 333 | `app/src/test/java/com/euthopiar/ui/theme/MotionAdaptiveTest.kt` | `app/src/test/java/com/tavro/ui/theme/MotionAdaptiveTest.kt` |
| 334 | `app/src/test/java/com/euthopiar/ui/theme/PressableSemanticsTest.kt` | `app/src/test/java/com/tavro/ui/theme/PressableSemanticsTest.kt` |
| 335 | `app/src/test/java/com/euthopiar/ui/theme/TouchTargetAndScalingTest.kt` | `app/src/test/java/com/tavro/ui/theme/TouchTargetAndScalingTest.kt` |
| 336 | `app/src/test/java/com/euthopiar/ui/theme/TvAdaptiveTest.kt` | `app/src/test/java/com/tavro/ui/theme/TvAdaptiveTest.kt` |
| 337 | `app/src/test/java/com/euthopiar/ui/theme/WindowBlurAndLaunchCoordinatorTest.kt` | `app/src/test/java/com/tavro/ui/theme/WindowBlurAndLaunchCoordinatorTest.kt` |
| 338 | `app/src/test/java/com/euthopiar/ui/tv/TvRemotePadMathTest.kt` | `app/src/test/java/com/tavro/ui/tv/TvRemotePadMathTest.kt` |
| 339 | `app/src/test/java/com/euthopiar/ui/util/ActivityExtensionsTest.kt` | `app/src/test/java/com/tavro/ui/util/ActivityExtensionsTest.kt` |
| 340 | `app/src/test/java/com/euthopiar/ui/walkthrough/WalkthroughCoordinatorTest.kt` | `app/src/test/java/com/tavro/ui/walkthrough/WalkthroughCoordinatorTest.kt` |

</details>

<details><summary>core (121)</summary>

| # | Old path | New path |
|---:|---|---|
| 1 | `core/src/main/java/com/euthopiar/core/addons/AddonManifestParser.kt` | `core/src/main/java/com/tavro/core/addons/AddonManifestParser.kt` |
| 2 | `core/src/main/java/com/euthopiar/core/addons/AddonMetaParser.kt` | `core/src/main/java/com/tavro/core/addons/AddonMetaParser.kt` |
| 3 | `core/src/main/java/com/euthopiar/core/addons/AddonModels.kt` | `core/src/main/java/com/tavro/core/addons/AddonModels.kt` |
| 4 | `core/src/main/java/com/euthopiar/core/addons/AddonRepository.kt` | `core/src/main/java/com/tavro/core/addons/AddonRepository.kt` |
| 5 | `core/src/main/java/com/euthopiar/core/addons/AddonTransportUrls.kt` | `core/src/main/java/com/tavro/core/addons/AddonTransportUrls.kt` |
| 6 | `core/src/main/java/com/euthopiar/core/addons/HomeCatalogDefinitions.kt` | `core/src/main/java/com/tavro/core/addons/HomeCatalogDefinitions.kt` |
| 7 | `core/src/main/java/com/euthopiar/core/addons/HomeCatalogParser.kt` | `core/src/main/java/com/tavro/core/addons/HomeCatalogParser.kt` |
| 8 | `core/src/main/java/com/euthopiar/core/aniskip/AniSkipClient.kt` | `core/src/main/java/com/tavro/core/aniskip/AniSkipClient.kt` |
| 9 | `core/src/main/java/com/euthopiar/core/browser/BrowserResolver.kt` | `core/src/main/java/com/tavro/core/browser/BrowserResolver.kt` |
| 10 | `core/src/main/java/com/euthopiar/core/browser/HeadlessWebResolver.kt` | `core/src/main/java/com/tavro/core/browser/HeadlessWebResolver.kt` |
| 11 | `core/src/main/java/com/euthopiar/core/debrid/AllDebridAndTorBoxClients.kt` | `core/src/main/java/com/tavro/core/debrid/AllDebridAndTorBoxClients.kt` |
| 12 | `core/src/main/java/com/euthopiar/core/debrid/DebridManager.kt` | `core/src/main/java/com/tavro/core/debrid/DebridManager.kt` |
| 13 | `core/src/main/java/com/euthopiar/core/debrid/DebridModels.kt` | `core/src/main/java/com/tavro/core/debrid/DebridModels.kt` |
| 14 | `core/src/main/java/com/euthopiar/core/debrid/RealDebridClient.kt` | `core/src/main/java/com/tavro/core/debrid/RealDebridClient.kt` |
| 15 | `core/src/main/java/com/euthopiar/core/dsl/ScraperDsl.kt` | `core/src/main/java/com/tavro/core/dsl/ScraperDsl.kt` |
| 16 | `core/src/main/java/com/euthopiar/core/extractor/ExtractorApi.kt` | `core/src/main/java/com/tavro/core/extractor/ExtractorApi.kt` |
| 17 | `core/src/main/java/com/euthopiar/core/extractor/ExtractorRegistry.kt` | `core/src/main/java/com/tavro/core/extractor/ExtractorRegistry.kt` |
| 18 | `core/src/main/java/com/euthopiar/core/extractor/FilemoonExtractor.kt` | `core/src/main/java/com/tavro/core/extractor/FilemoonExtractor.kt` |
| 19 | `core/src/main/java/com/euthopiar/core/extractor/StreamTapeExtractor.kt` | `core/src/main/java/com/tavro/core/extractor/StreamTapeExtractor.kt` |
| 20 | `core/src/main/java/com/euthopiar/core/gifts/CosmeticSanitizer.kt` | `core/src/main/java/com/tavro/core/gifts/CosmeticSanitizer.kt` |
| 21 | `core/src/main/java/com/euthopiar/core/gifts/Es256ReceiptVerifier.kt` | `core/src/main/java/com/tavro/core/gifts/Es256ReceiptVerifier.kt` |
| 22 | `core/src/main/java/com/euthopiar/core/gifts/GiftClockGuard.kt` | `core/src/main/java/com/tavro/core/gifts/GiftClockGuard.kt` |
| 23 | `core/src/main/java/com/euthopiar/core/gifts/GiftEntitlementResolver.kt` | `core/src/main/java/com/tavro/core/gifts/GiftEntitlementResolver.kt` |
| 24 | `core/src/main/java/com/euthopiar/core/gifts/GiftModels.kt` | `core/src/main/java/com/tavro/core/gifts/GiftModels.kt` |
| 25 | `core/src/main/java/com/euthopiar/core/gifts/SupabaseGiftClient.kt` | `core/src/main/java/com/tavro/core/gifts/SupabaseGiftClient.kt` |
| 26 | `core/src/main/java/com/euthopiar/core/js/JsBindings.kt` | `core/src/main/java/com/tavro/core/js/JsBindings.kt` |
| 27 | `core/src/main/java/com/euthopiar/core/js/JsPluginStorage.kt` | `core/src/main/java/com/tavro/core/js/JsPluginStorage.kt` |
| 28 | `core/src/main/java/com/euthopiar/core/js/JsRuntime.kt` | `core/src/main/java/com/tavro/core/js/JsRuntime.kt` |
| 29 | `core/src/main/java/com/euthopiar/core/js/JsUniversalPlugin.kt` | `core/src/main/java/com/tavro/core/js/JsUniversalPlugin.kt` |
| 30 | `core/src/main/java/com/euthopiar/core/js/PluginModels.kt` | `core/src/main/java/com/tavro/core/js/PluginModels.kt` |
| 31 | `core/src/main/java/com/euthopiar/core/js/PluginRuntime.kt` | `core/src/main/java/com/tavro/core/js/PluginRuntime.kt` |
| 32 | `core/src/main/java/com/euthopiar/core/js/crypto/CryptoBridge.kt` | `core/src/main/java/com/tavro/core/js/crypto/CryptoBridge.kt` |
| 33 | `core/src/main/java/com/euthopiar/core/js/crypto/PluginCrypto.kt` | `core/src/main/java/com/tavro/core/js/crypto/PluginCrypto.kt` |
| 34 | `core/src/main/java/com/euthopiar/core/js/dom/DomBridge.kt` | `core/src/main/java/com/tavro/core/js/dom/DomBridge.kt` |
| 35 | `core/src/main/java/com/euthopiar/core/js/host/HostFunctions.kt` | `core/src/main/java/com/tavro/core/js/host/HostFunctions.kt` |
| 36 | `core/src/main/java/com/euthopiar/core/js/host/HostModule.kt` | `core/src/main/java/com/tavro/core/js/host/HostModule.kt` |
| 37 | `core/src/main/java/com/euthopiar/core/js/network/FetchBridge.kt` | `core/src/main/java/com/tavro/core/js/network/FetchBridge.kt` |
| 38 | `core/src/main/java/com/euthopiar/core/js/network/HttpRequestRaw.kt` | `core/src/main/java/com/tavro/core/js/network/HttpRequestRaw.kt` |
| 39 | `core/src/main/java/com/euthopiar/core/js/network/UrlBridge.kt` | `core/src/main/java/com/tavro/core/js/network/UrlBridge.kt` |
| 40 | `core/src/main/java/com/euthopiar/core/js/wasm/WasmBridge.kt` | `core/src/main/java/com/tavro/core/js/wasm/WasmBridge.kt` |
| 41 | `core/src/main/java/com/euthopiar/core/matcher/MatchScorer.kt` | `core/src/main/java/com/tavro/core/matcher/MatchScorer.kt` |
| 42 | `core/src/main/java/com/euthopiar/core/model/ContentRegionPreset.kt` | `core/src/main/java/com/tavro/core/model/ContentRegionPreset.kt` |
| 43 | `core/src/main/java/com/euthopiar/core/model/HostApi.kt` | `core/src/main/java/com/tavro/core/model/HostApi.kt` |
| 44 | `core/src/main/java/com/euthopiar/core/model/MatchHints.kt` | `core/src/main/java/com/tavro/core/model/MatchHints.kt` |
| 45 | `core/src/main/java/com/euthopiar/core/model/MediaIdentity.kt` | `core/src/main/java/com/tavro/core/model/MediaIdentity.kt` |
| 46 | `core/src/main/java/com/euthopiar/core/model/MediaModels.kt` | `core/src/main/java/com/tavro/core/model/MediaModels.kt` |
| 47 | `core/src/main/java/com/euthopiar/core/model/PluginModels.kt` | `core/src/main/java/com/tavro/core/model/PluginModels.kt` |
| 48 | `core/src/main/java/com/euthopiar/core/model/StreamEmission.kt` | `core/src/main/java/com/tavro/core/model/StreamEmission.kt` |
| 49 | `core/src/main/java/com/euthopiar/core/model/UniversalPlugin.kt` | `core/src/main/java/com/tavro/core/model/UniversalPlugin.kt` |
| 50 | `core/src/main/java/com/euthopiar/core/network/AppUserAgent.kt` | `core/src/main/java/com/tavro/core/network/AppUserAgent.kt` |
| 51 | `core/src/main/java/com/euthopiar/core/network/BandwidthEstimator.kt` | `core/src/main/java/com/tavro/core/network/BandwidthEstimator.kt` |
| 52 | `core/src/main/java/com/euthopiar/core/network/ChallengeDetector.kt` | `core/src/main/java/com/tavro/core/network/ChallengeDetector.kt` |
| 53 | `core/src/main/java/com/euthopiar/core/network/DohDns.kt` | `core/src/main/java/com/tavro/core/network/DohDns.kt` |
| 54 | `core/src/main/java/com/euthopiar/core/network/PlayerPlaybackNetworking.kt` | `core/src/main/java/com/tavro/core/network/PlayerPlaybackNetworking.kt` |
| 55 | `core/src/main/java/com/euthopiar/core/network/WebViewCookieJar.kt` | `core/src/main/java/com/tavro/core/network/WebViewCookieJar.kt` |
| 56 | `core/src/main/java/com/euthopiar/core/p2p/P2pModels.kt` | `core/src/main/java/com/tavro/core/p2p/P2pModels.kt` |
| 57 | `core/src/main/java/com/euthopiar/core/p2p/P2pSettingsRepository.kt` | `core/src/main/java/com/tavro/core/p2p/P2pSettingsRepository.kt` |
| 58 | `core/src/main/java/com/euthopiar/core/p2p/P2pStreamingEngine.kt` | `core/src/main/java/com/tavro/core/p2p/P2pStreamingEngine.kt` |
| 59 | `core/src/main/java/com/euthopiar/core/registry/PluginRegistry.kt` | `core/src/main/java/com/tavro/core/registry/PluginRegistry.kt` |
| 60 | `core/src/main/java/com/euthopiar/core/repository/ProviderRepository.kt` | `core/src/main/java/com/tavro/core/repository/ProviderRepository.kt` |
| 61 | `core/src/main/java/com/euthopiar/core/streams/AudioLanguageDiscovery.kt` | `core/src/main/java/com/tavro/core/streams/AudioLanguageDiscovery.kt` |
| 62 | `core/src/main/java/com/euthopiar/core/streams/RefreshableSource.kt` | `core/src/main/java/com/tavro/core/streams/RefreshableSource.kt` |
| 63 | `core/src/main/java/com/euthopiar/core/streams/StreamFetchSupport.kt` | `core/src/main/java/com/tavro/core/streams/StreamFetchSupport.kt` |
| 64 | `core/src/main/java/com/euthopiar/core/streams/StreamModels.kt` | `core/src/main/java/com/tavro/core/streams/StreamModels.kt` |
| 65 | `core/src/main/java/com/euthopiar/core/streams/StreamParser.kt` | `core/src/main/java/com/tavro/core/streams/StreamParser.kt` |
| 66 | `core/src/main/java/com/euthopiar/core/streams/StreamsRepository.kt` | `core/src/main/java/com/tavro/core/streams/StreamsRepository.kt` |
| 67 | `core/src/main/java/com/euthopiar/core/subtitle/external/SubDlClient.kt` | `core/src/main/java/com/tavro/core/subtitle/external/SubDlClient.kt` |
| 68 | `core/src/main/java/com/euthopiar/core/sync/simkl/SimklClient.kt` | `core/src/main/java/com/tavro/core/sync/simkl/SimklClient.kt` |
| 69 | `core/src/main/java/com/euthopiar/core/sync/simkl/SimklModels.kt` | `core/src/main/java/com/tavro/core/sync/simkl/SimklModels.kt` |
| 70 | `core/src/main/java/com/euthopiar/core/sync/supabase/SupabaseAuthClient.kt` | `core/src/main/java/com/tavro/core/sync/supabase/SupabaseAuthClient.kt` |
| 71 | `core/src/main/java/com/euthopiar/core/sync/supabase/SupabaseModels.kt` | `core/src/main/java/com/tavro/core/sync/supabase/SupabaseModels.kt` |
| 72 | `core/src/main/java/com/euthopiar/core/sync/supabase/SupabaseRestClient.kt` | `core/src/main/java/com/tavro/core/sync/supabase/SupabaseRestClient.kt` |
| 73 | `core/src/main/java/com/euthopiar/core/sync/supabase/SupabaseTokenAuthenticator.kt` | `core/src/main/java/com/tavro/core/sync/supabase/SupabaseTokenAuthenticator.kt` |
| 74 | `core/src/main/java/com/euthopiar/core/sync/trakt/TraktClient.kt` | `core/src/main/java/com/tavro/core/sync/trakt/TraktClient.kt` |
| 75 | `core/src/main/java/com/euthopiar/core/sync/trakt/TraktModels.kt` | `core/src/main/java/com/tavro/core/sync/trakt/TraktModels.kt` |
| 76 | `core/src/main/java/com/euthopiar/core/trailer/InAppYouTubeExtractor.kt` | `core/src/main/java/com/tavro/core/trailer/InAppYouTubeExtractor.kt` |
| 77 | `core/src/main/java/com/euthopiar/core/trailer/TrailerExtractionPlatform.kt` | `core/src/main/java/com/tavro/core/trailer/TrailerExtractionPlatform.kt` |
| 78 | `core/src/main/java/com/euthopiar/core/trailer/TrailerPlaybackResolver.kt` | `core/src/main/java/com/tavro/core/trailer/TrailerPlaybackResolver.kt` |
| 79 | `core/src/main/java/com/euthopiar/core/trailer/TrailerPlaybackSource.kt` | `core/src/main/java/com/tavro/core/trailer/TrailerPlaybackSource.kt` |
| 80 | `core/src/main/java/com/euthopiar/core/util/AppSessionManager.kt` | `core/src/main/java/com/tavro/core/util/AppSessionManager.kt` |
| 81 | `core/src/main/java/com/euthopiar/core/util/CharsetNormalizer.kt` | `core/src/main/java/com/tavro/core/util/CharsetNormalizer.kt` |
| 82 | `core/src/main/java/com/euthopiar/core/util/JsUnpacker.kt` | `core/src/main/java/com/tavro/core/util/JsUnpacker.kt` |
| 83 | `core/src/main/java/com/euthopiar/core/util/ParallelEngine.kt` | `core/src/main/java/com/tavro/core/util/ParallelEngine.kt` |
| 84 | `core/src/main/java/com/euthopiar/core/util/TmdbBridge.kt` | `core/src/main/java/com/tavro/core/util/TmdbBridge.kt` |
| 85 | `core/src/test/java/com/euthopiar/core/addons/AddonManifestParserTest.kt` | `core/src/test/java/com/tavro/core/addons/AddonManifestParserTest.kt` |
| 86 | `core/src/test/java/com/euthopiar/core/addons/AddonMetaParserTest.kt` | `core/src/test/java/com/tavro/core/addons/AddonMetaParserTest.kt` |
| 87 | `core/src/test/java/com/euthopiar/core/addons/AddonRepositoryUrlNormalizationTest.kt` | `core/src/test/java/com/tavro/core/addons/AddonRepositoryUrlNormalizationTest.kt` |
| 88 | `core/src/test/java/com/euthopiar/core/addons/CncVerseAddonRegressionTest.kt` | `core/src/test/java/com/tavro/core/addons/CncVerseAddonRegressionTest.kt` |
| 89 | `core/src/test/java/com/euthopiar/core/browser/BrowserResolverTest.kt` | `core/src/test/java/com/tavro/core/browser/BrowserResolverTest.kt` |
| 90 | `core/src/test/java/com/euthopiar/core/dsl/ScraperDslTest.kt` | `core/src/test/java/com/tavro/core/dsl/ScraperDslTest.kt` |
| 91 | `core/src/test/java/com/euthopiar/core/extractor/ExtractorRegistryTest.kt` | `core/src/test/java/com/tavro/core/extractor/ExtractorRegistryTest.kt` |
| 92 | `core/src/test/java/com/euthopiar/core/gifts/GiftCoreEngineTest.kt` | `core/src/test/java/com/tavro/core/gifts/GiftCoreEngineTest.kt` |
| 93 | `core/src/test/java/com/euthopiar/core/js/EmbedExtractorTest.kt` | `core/src/test/java/com/tavro/core/js/EmbedExtractorTest.kt` |
| 94 | `core/src/test/java/com/euthopiar/core/js/FetchBridgeConsolidationTest.kt` | `core/src/test/java/com/tavro/core/js/FetchBridgeConsolidationTest.kt` |
| 95 | `core/src/test/java/com/euthopiar/core/js/JsBindingsPolyfillTest.kt` | `core/src/test/java/com/tavro/core/js/JsBindingsPolyfillTest.kt` |
| 96 | `core/src/test/java/com/euthopiar/core/js/PluginRuntimeStructuredMetadataTest.kt` | `core/src/test/java/com/tavro/core/js/PluginRuntimeStructuredMetadataTest.kt` |
| 97 | `core/src/test/java/com/euthopiar/core/js/crypto/PluginCryptoHexTest.kt` | `core/src/test/java/com/tavro/core/js/crypto/PluginCryptoHexTest.kt` |
| 98 | `core/src/test/java/com/euthopiar/core/matcher/MatchScorerTest.kt` | `core/src/test/java/com/tavro/core/matcher/MatchScorerTest.kt` |
| 99 | `core/src/test/java/com/euthopiar/core/model/MediaEnrichmentTest.kt` | `core/src/test/java/com/tavro/core/model/MediaEnrichmentTest.kt` |
| 100 | `core/src/test/java/com/euthopiar/core/model/MediaItemImmutabilityTest.kt` | `core/src/test/java/com/tavro/core/model/MediaItemImmutabilityTest.kt` |
| 101 | `core/src/test/java/com/euthopiar/core/network/DohDnsTest.kt` | `core/src/test/java/com/tavro/core/network/DohDnsTest.kt` |
| 102 | `core/src/test/java/com/euthopiar/core/network/PlayerPlaybackNetworkingTest.kt` | `core/src/test/java/com/tavro/core/network/PlayerPlaybackNetworkingTest.kt` |
| 103 | `core/src/test/java/com/euthopiar/core/p2p/P2pHardenedDownloaderTest.kt` | `core/src/test/java/com/tavro/core/p2p/P2pHardenedDownloaderTest.kt` |
| 104 | `core/src/test/java/com/euthopiar/core/p2p/P2pMagnetTest.kt` | `core/src/test/java/com/tavro/core/p2p/P2pMagnetTest.kt` |
| 105 | `core/src/test/java/com/euthopiar/core/p2p/P2pMultiSeasonPackGuardTest.kt` | `core/src/test/java/com/tavro/core/p2p/P2pMultiSeasonPackGuardTest.kt` |
| 106 | `core/src/test/java/com/euthopiar/core/p2p/P2pStreamPolicyTest.kt` | `core/src/test/java/com/tavro/core/p2p/P2pStreamPolicyTest.kt` |
| 107 | `core/src/test/java/com/euthopiar/core/registry/PluginRegistryTest.kt` | `core/src/test/java/com/tavro/core/registry/PluginRegistryTest.kt` |
| 108 | `core/src/test/java/com/euthopiar/core/repository/GlobalSearchSpeedAndDedupTest.kt` | `core/src/test/java/com/tavro/core/repository/GlobalSearchSpeedAndDedupTest.kt` |
| 109 | `core/src/test/java/com/euthopiar/core/streams/StreamParserAndSortingTest.kt` | `core/src/test/java/com/tavro/core/streams/StreamParserAndSortingTest.kt` |
| 110 | `core/src/test/java/com/euthopiar/core/sync/AniSkipAndSubDlTest.kt` | `core/src/test/java/com/tavro/core/sync/AniSkipAndSubDlTest.kt` |
| 111 | `core/src/test/java/com/euthopiar/core/sync/SupabaseAddonModelAndSerializationTest.kt` | `core/src/test/java/com/tavro/core/sync/SupabaseAddonModelAndSerializationTest.kt` |
| 112 | `core/src/test/java/com/euthopiar/core/sync/TraktAndDebridTest.kt` | `core/src/test/java/com/tavro/core/sync/TraktAndDebridTest.kt` |
| 113 | `core/src/test/java/com/euthopiar/core/util/CharsetNormalizerTest.kt` | `core/src/test/java/com/tavro/core/util/CharsetNormalizerTest.kt` |
| 114 | `core/src/test/java/com/euthopiar/core/util/ContentBridgeTest.kt` | `core/src/test/java/com/tavro/core/util/ContentBridgeTest.kt` |
| 115 | `core/src/test/java/com/euthopiar/core/util/JsUnpackerTest.kt` | `core/src/test/java/com/tavro/core/util/JsUnpackerTest.kt` |
| 116 | `core/src/test/java/com/euthopiar/core/util/MultiRegionCatalogTest.kt` | `core/src/test/java/com/tavro/core/util/MultiRegionCatalogTest.kt` |
| 117 | `core/src/test/java/com/euthopiar/core/util/ParallelEngineTest.kt` | `core/src/test/java/com/tavro/core/util/ParallelEngineTest.kt` |
| 118 | `core/src/test/java/com/euthopiar/core/util/StreamEmissionFlowTest.kt` | `core/src/test/java/com/tavro/core/util/StreamEmissionFlowTest.kt` |
| 119 | `core/src/test/java/com/euthopiar/core/util/TmdbBridgeAnimeTest.kt` | `core/src/test/java/com/tavro/core/util/TmdbBridgeAnimeTest.kt` |
| 120 | `core/src/test/java/com/euthopiar/core/util/TmdbBridgeConsolidationTest.kt` | `core/src/test/java/com/tavro/core/util/TmdbBridgeConsolidationTest.kt` |
| 121 | `core/src/test/java/com/euthopiar/core/util/TmdbQuotaOptimizationTest.kt` | `core/src/test/java/com/tavro/core/util/TmdbQuotaOptimizationTest.kt` |

</details>

## Modified

| # | Path |
|---:|---|
| 1 | `.github/workflows/ci.yml` |
| 2 | `.github/workflows/release.yml` |
| 3 | `.gitignore` |
| 4 | `CHANGELOG.md` |
| 5 | `PRIVACY.md` |
| 6 | `README.md` |
| 7 | `app/build.gradle.kts` |
| 8 | `app/proguard-rules.pro` |
| 9 | `app/src/main/AndroidManifest.xml` |
| 10 | `app/src/main/ic_launcher-playstore.png` |
| 11 | `app/src/main/res/drawable/app_logo.png` |
| 12 | `app/src/main/res/mipmap-hdpi/ic_launcher.png` |
| 13 | `app/src/main/res/mipmap-hdpi/ic_launcher_foreground.png` |
| 14 | `app/src/main/res/mipmap-hdpi/ic_launcher_monochrome.png` |
| 15 | `app/src/main/res/mipmap-hdpi/ic_launcher_round.png` |
| 16 | `app/src/main/res/mipmap-mdpi/ic_launcher.png` |
| 17 | `app/src/main/res/mipmap-mdpi/ic_launcher_foreground.png` |
| 18 | `app/src/main/res/mipmap-mdpi/ic_launcher_monochrome.png` |
| 19 | `app/src/main/res/mipmap-mdpi/ic_launcher_round.png` |
| 20 | `app/src/main/res/mipmap-xhdpi/ic_launcher.png` |
| 21 | `app/src/main/res/mipmap-xhdpi/ic_launcher_foreground.png` |
| 22 | `app/src/main/res/mipmap-xhdpi/ic_launcher_monochrome.png` |
| 23 | `app/src/main/res/mipmap-xhdpi/ic_launcher_round.png` |
| 24 | `app/src/main/res/mipmap-xxhdpi/ic_launcher.png` |
| 25 | `app/src/main/res/mipmap-xxhdpi/ic_launcher_foreground.png` |
| 26 | `app/src/main/res/mipmap-xxhdpi/ic_launcher_monochrome.png` |
| 27 | `app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png` |
| 28 | `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` |
| 29 | `app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png` |
| 30 | `app/src/main/res/mipmap-xxxhdpi/ic_launcher_monochrome.png` |
| 31 | `app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png` |
| 32 | `app/src/main/res/values-v31/themes.xml` |
| 33 | `app/src/main/res/values/strings.xml` |
| 34 | `app/src/main/res/values/themes.xml` |
| 35 | `auth/trakt/index.html` |
| 36 | `core/build.gradle.kts` |
| 37 | `core/consumer-rules.pro` |
| 38 | `gradlew` |
| 39 | `index.html` |
| 40 | `privacy/index.html` |
| 41 | `settings.gradle.kts` |

## Added

| # | Path |
|---:|---|
| 1 | `BLOCKERS.md` |
| 2 | `FEATURE_INVENTORY.md` |
| 3 | `FILES_CHANGED.md` |
| 4 | `LICENSE` |
| 5 | `NOTICE.md` |
| 6 | `PARITY_CHECKLIST.md` |
| 7 | `assets/tavro-logo.png` |
| 8 | `core/src/main/java/com/tavro/core/plugin/UniversalPlugin.kt` |
| 9 | `verify_migration.py` |

## Deleted

| # | Path | Why |
|---:|---|---|
| 1 | `App logo/Official_Application_logo.png` | replaced by generated TAVRO launcher art (see `app/src/main/res/drawable/app_logo.png`) |
| 2 | `App logo/Official_Application_logo.png_2K_20261015211914.jpg` | replaced by generated TAVRO launcher art |
| 3 | `core/src/main/java/com/euthopiar/core/plugin/UniversalPlugin.kt` | upstream dead code: zero references in `core`'s sources; never compiled into `core` (moved to history only) |
| 4 | `app/src/main/java/com/tavro/ui/components/DonationReminderDialog.kt` | renamed from Euthopiar in the rebrand (row 59), then removed in P4 BMC popup cleanup (`4dc0987`) |
