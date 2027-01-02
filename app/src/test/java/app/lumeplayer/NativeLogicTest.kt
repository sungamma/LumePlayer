package app.lumeplayer

import app.lumeplayer.data.CollectionLogic
import app.lumeplayer.data.ServerAddressLogic
import app.lumeplayer.data.MoviePilotConfig
import app.lumeplayer.data.MoviePilotLogic
import app.lumeplayer.data.DetailLogic
import app.lumeplayer.data.DownloadLogic
import app.lumeplayer.data.DownloadEntry
import app.lumeplayer.data.DownloadStatus
import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.Person
import app.lumeplayer.data.QuickMenuLogic
import app.lumeplayer.data.ResumeLogic
import app.lumeplayer.data.SelectionLogic
import app.lumeplayer.data.ProxyConfig
import app.lumeplayer.data.ProxyLogic
import app.lumeplayer.data.DownloadPathLogic
import app.lumeplayer.data.WatchlistEntry
import app.lumeplayer.data.WatchlistLogic
import app.lumeplayer.data.DisplayLogic
import app.lumeplayer.data.LibraryVisibilityLogic
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaStream
import app.lumeplayer.data.LibraryFilter
import app.lumeplayer.data.LibraryPaging
import app.lumeplayer.data.LibraryQuery
import app.lumeplayer.data.HomeLogic
import app.lumeplayer.data.HomeCacheLogic
import app.lumeplayer.data.HomeCacheStore
import app.lumeplayer.data.HomeSnapshot
import app.lumeplayer.data.PageCacheLogic
import app.lumeplayer.data.PageCacheStore
import app.lumeplayer.data.HomeSection
import app.lumeplayer.data.HomeSectionConfigLogic
import app.lumeplayer.data.HistoryLogic
import app.lumeplayer.data.DominantColorLogic
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.SearchHint
import app.lumeplayer.data.SearchHistoryLogic
import app.lumeplayer.data.SearchLogic
import app.lumeplayer.data.SearchMatchLogic
import app.lumeplayer.data.ServerKind
import app.lumeplayer.data.ServerSession
import app.lumeplayer.data.SavedServer
import app.lumeplayer.data.ServerAccountsLogic
import app.lumeplayer.data.AggregateLogic
import app.lumeplayer.data.SyncCrypto
import app.lumeplayer.data.SyncEndpointLogic
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.SubtitleAlignLogic
import app.lumeplayer.data.SubtitleCue
import app.lumeplayer.data.SubtitleParser
import app.lumeplayer.data.PairPayload
import app.lumeplayer.data.PairingCrypto
import app.lumeplayer.data.PairingLogic
import app.lumeplayer.data.QualityLogic
import app.lumeplayer.data.NetworkIdentityLogic
import app.lumeplayer.data.ReportQueueEntry
import app.lumeplayer.data.ReportQueueLogic
import app.lumeplayer.ui.ImageExportLogic
import app.lumeplayer.player.CastLogic
import app.lumeplayer.player.FrameRateLogic
import app.lumeplayer.player.AudioPassthroughLogic
import app.lumeplayer.ui.AnimationLogic
import app.lumeplayer.ui.GlassLogic
import app.lumeplayer.ui.InterfaceStyle
import app.lumeplayer.ui.HomeBackdropLogic
import app.lumeplayer.ui.ScreensaverLogic
import app.lumeplayer.ui.ScreensaverPoster
import app.lumeplayer.ui.ScreensaverKeyAction
import app.lumeplayer.ui.BlurHashLogic
import app.lumeplayer.ui.PrefetchLogic
import app.lumeplayer.ui.EpisodeJumpLogic
import app.lumeplayer.ui.FocusMemoryLogic
import app.lumeplayer.ui.SkeletonLogic
import app.lumeplayer.data.SearchResults
import app.lumeplayer.data.SearchGroup
import app.lumeplayer.data.LibrarySort
import app.lumeplayer.data.Chapter
import app.lumeplayer.data.ChapterLogic
import app.lumeplayer.data.TrickplayInfo
import app.lumeplayer.data.TrickplayLogic
import app.lumeplayer.data.EndsAtLogic
import app.lumeplayer.data.NextUpLogic
import app.lumeplayer.data.MediaSegment
import app.lumeplayer.data.MusicLogic
import app.lumeplayer.data.MusicTab
import app.lumeplayer.data.RepeatMode
import app.lumeplayer.data.LyricLine
import app.lumeplayer.data.SeriesLogic
import app.lumeplayer.data.SkipLogic
import app.lumeplayer.data.Ticks
import app.lumeplayer.data.UpdateManager
import app.lumeplayer.player.EngineKind
import app.lumeplayer.player.EngineSelector
import app.lumeplayer.player.SubtitleLogic
import app.lumeplayer.player.TrackOption
import app.lumeplayer.player.TrackSelectionLogic
import app.lumeplayer.ui.GestureKind
import app.lumeplayer.ui.PlayerGestureLogic
import app.lumeplayer.ui.PlayerKeyAction
import app.lumeplayer.ui.OrientationMode
import app.lumeplayer.ui.PipLogic
import app.lumeplayer.player.EndedLogic
import app.lumeplayer.player.PlaybackTuningLogic
import app.lumeplayer.ui.PlayerOrientation
import app.lumeplayer.ui.PlayerOrientationLogic
import app.lumeplayer.ui.SeedColorLogic
import app.lumeplayer.ui.ThemeMode
import app.lumeplayer.ui.PlayerRemoteLogic
import app.lumeplayer.ui.RemoteKey
import app.lumeplayer.ui.RemoteSeekLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeLogicTest {
    private fun source(rangeType: String? = null, dvProfile: Int? = null,
                       infinite: Boolean = false) = MediaSource(
        id = "s1", isInfiniteStream = infinite,
        streams = listOf(MediaStream(index = 0, type = "Video",
            videoRangeType = rangeType, dvProfile = dvProfile)),
    )

    @Test fun dolbyVisionDetected() {
        assertTrue(DolbyVision.isDolbyVision(source("DOVI")))
        assertTrue(DolbyVision.isDolbyVision(source("DOVIWithHDR10")))
        assertTrue(DolbyVision.isDolbyVision(source("DOVIWithHLG")))
        assertTrue(DolbyVision.isDolbyVision(source(null, dvProfile = 7)))
        assertTrue(DolbyVision.isDolbyVision(source(null, dvProfile = 8)))
    }

    @Test fun nonDolbyVisionStaysMpv() {
        assertFalse(DolbyVision.isDolbyVision(source("HDR10")))
        assertFalse(DolbyVision.isDolbyVision(source("HDR10Plus")))
        assertFalse(DolbyVision.isDolbyVision(source("SDR")))
        assertFalse(DolbyVision.isDolbyVision(source(null)))
        assertFalse(DolbyVision.isDolbyVision(null))
        assertFalse(DolbyVision.isDolbyVision(source("DOVI", infinite = true)))
    }

    @Test fun engineSelection() {
        assertEquals(EngineKind.DV, EngineSelector.select(source("DOVIWithHDR10")))
        assertEquals(EngineKind.MPV, EngineSelector.select(source("HDR10")))
        assertEquals(EngineKind.MPV, EngineSelector.select(null))
    }

    // 截图样本：Latest 返回顶层数组，条目带 UserData.PlayedPercentage
    private val latestArray = """
        [{"Name":"A Touch of Sin","ServerId":"abc","Id":"9070",
          "Overview":"Four people in different provinces",
          "RunTimeTicks":77861670000,"IsFolder":false,"Type":"Movie",
          "UserData":{"PlayedPercentage":11.30,"PlaybackPositionTicks":8800410000,
            "PlayCount":0,"IsFavorite":false,"Played":false},
          "ImageTags":{"Primary":"tag1"},"BackdropImageTags":["tag2"]},
         {"Name":"No Id Movie","Type":"Movie"},
         {"Name":"Numeric Id","Id":12345,"Type":"Movie"}]
    """.trimIndent()

    @Test fun latestTopLevelArrayParses() {
        val items = EmbyApi.Parser.parseItems(latestArray)
        // 无 Id 的坏条目被跳过，其余正常
        assertEquals(2, items.size)
        assertEquals("9070", items[0].id)
        assertEquals("A Touch of Sin", items[0].name)
        assertEquals(8800410000L, items[0].playbackPositionTicks)
        assertEquals("12345", items[1].id)
    }

    @Test fun itemsWrappedObjectParses() {
        val wrapped = """{"Items":$latestArray,"TotalRecordCount":3}"""
        assertEquals(2, EmbyApi.Parser.parseItems(wrapped).size)
    }

    @Test fun missingFieldsDoNotCrash() {
        val items = EmbyApi.Parser.parseItems(
            """[{"Id":"1"},{"Id":"2","Name":"x","ImageTags":null,"UserData":null}]""")
        assertEquals(2, items.size)
        assertEquals("", items[0].name)
    }

    @Test fun garbageReturnsEmpty() {
        assertTrue(EmbyApi.Parser.parseItems("not json").isEmpty())
        assertTrue(EmbyApi.Parser.parseItems(null).isEmpty())
        assertTrue(EmbyApi.Parser.parseLibraries("{}").isEmpty())
    }

    @Test fun ticksConversion() {
        assertEquals(10_000L, Ticks.msToTicks(1))
        assertEquals(1_000L, Ticks.ticksToMs(10_000_000L))
        assertEquals(3_723_000L, Ticks.ticksToMs(Ticks.msToTicks(3_723_000L)))
        assertEquals("1:02:03", Ticks.formatMs(3_723_000L))
        assertEquals("2:05", Ticks.formatMs(125_000L))
    }

    @Test fun versionComparison() {
        assertTrue(UpdateManager.compareVersions("0.1.2", "0.1.1") > 0)
        assertTrue(UpdateManager.compareVersions("v0.2.0", "0.1.9") > 0)
        assertTrue(UpdateManager.compareVersions("1.0.0", "0.9.9") > 0)
        assertTrue(UpdateManager.compareVersions("0.1.1", "0.1.2") < 0)
        assertEquals(0, UpdateManager.compareVersions("0.1.1", "v0.1.1"))
        assertEquals(0, UpdateManager.compareVersions("0.2", "0.2.0"))
        assertTrue(UpdateManager.compareVersions("0.10.0", "0.9.0") > 0)
    }

    @Test fun apkAssetSelection() {
        val assets = listOf(
            "LumePlayer-v0.1.2-arm64-v8a.apk",
            "LumePlayer-v0.1.2-armeabi-v7a.apk",
            "LumePlayer-v0.1.2-universal.apk",
        )
        assertEquals("LumePlayer-v0.1.2-arm64-v8a.apk",
            UpdateManager.pickApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("LumePlayer-v0.1.2-armeabi-v7a.apk",
            UpdateManager.pickApkAsset(assets, listOf("armeabi-v7a")))
        assertEquals("LumePlayer-v0.1.2-universal.apk",
            UpdateManager.pickApkAsset(assets, listOf("x86_64")))
        assertEquals(null, UpdateManager.pickApkAsset(emptyList(), listOf("arm64-v8a")))
    }

    @Test fun updateResumeDecision() {
        // 有残片 + 206 -> 续传追加
        assertEquals(UpdateManager.ResumeAction.APPEND,
            UpdateManager.resumeAction(1024, 206))
        // 有残片但服务器回 200 全量 -> 从头写
        assertEquals(UpdateManager.ResumeAction.RESTART,
            UpdateManager.resumeAction(1024, 200))
        // 无残片正常下载
        assertEquals(UpdateManager.ResumeAction.RESTART,
            UpdateManager.resumeAction(0, 200))
        // 416 残片已是全量
        assertEquals(UpdateManager.ResumeAction.ALREADY_COMPLETE,
            UpdateManager.resumeAction(1024, 416))
        // 错误码失败重试
        assertEquals(UpdateManager.ResumeAction.FAIL,
            UpdateManager.resumeAction(1024, 500))
        assertEquals(UpdateManager.ResumeAction.FAIL,
            UpdateManager.resumeAction(0, 404))
    }

    @Test fun updateCompletenessCheck() {
        assertTrue(UpdateManager.isComplete(100, 100, null, null))
        assertTrue(!UpdateManager.isComplete(99, 100, null, null))
        assertTrue(!UpdateManager.isComplete(0, 0, null, null))
        assertTrue(UpdateManager.isComplete(100, 0, "ABC", "abc"))
        assertTrue(!UpdateManager.isComplete(100, 100, "abc", "def"))
    }

    private fun episode(season: Int, index: Int, played: Boolean = false,
                        positionTicks: Long = 0) = MediaItem(
        id = "s${season}e$index", name = "第${index}集", type = "Episode",
        seriesId = "series1", seasonId = "season$season",
        parentIndexNumber = season, indexNumber = index,
        playbackPositionTicks = positionTicks, played = played,
    )

    @Test fun continueEpisodePicksInProgressFirst() {
        val eps = listOf(
            episode(1, 1, played = true),
            episode(1, 2, played = true),
            episode(1, 3, positionTicks = 5_000_000_000L),
            episode(1, 4),
        )
        assertEquals("s1e3", SeriesLogic.pickContinueEpisode(eps)?.id)
    }

    @Test fun continueEpisodePicksFirstUnplayedAcrossSeasons() {
        val eps = listOf(
            episode(2, 1), episode(1, 2, played = true), episode(1, 1, played = true),
        )
        // 乱序入参也应按季/集排序后选 S2E1（S1 全看完）
        assertEquals("s2e1", SeriesLogic.pickContinueEpisode(eps)?.id)
    }

    @Test fun continueEpisodeAllPlayedFallsBackToFirst() {
        val eps = listOf(episode(1, 2, played = true), episode(1, 1, played = true))
        assertEquals("s1e1", SeriesLogic.pickContinueEpisode(eps)?.id)
        assertEquals(null, SeriesLogic.pickContinueEpisode(emptyList()))
    }

    @Test fun topEpisodeFollowsSelectedEpisode() {
        val eps = listOf(
            episode(1, 1, played = true),
            episode(1, 2, positionTicks = 5_000_000_000L),
            episode(1, 3), episode(2, 1),
        )
        // 没选过：顶部播继续观看集
        assertEquals("s1e2", SeriesLogic.pickTopEpisode(eps, null)?.id)
        // 选了哪集顶部就播哪集，不再回本季第一集/继续观看集
        assertEquals("s1e3", SeriesLogic.pickTopEpisode(eps, "s1e3")?.id)
        assertEquals("s2e1", SeriesLogic.pickTopEpisode(eps, "s2e1")?.id)
        // 选的集不在列表：回落继续观看
        assertEquals("s1e2", SeriesLogic.pickTopEpisode(eps, "gone")?.id)
        assertEquals(null, SeriesLogic.pickTopEpisode(emptyList(), "s1e1"))
    }

    @Test fun nextEpisodeSameSeason() {
        val eps = listOf(episode(1, 1), episode(1, 2), episode(1, 3))
        assertEquals("s1e2", SeriesLogic.nextEpisode(eps, eps[0])?.id)
        assertEquals("s1e3", SeriesLogic.nextEpisode(eps, eps[1])?.id)
    }

    @Test fun nextEpisodeCrossesSeasonBoundary() {
        val eps = listOf(episode(1, 1), episode(1, 2), episode(2, 1), episode(2, 2))
        // 季末最后一集的下一集是下一季第一集（跨季连播）
        assertEquals("s2e1", SeriesLogic.nextEpisode(eps, eps[1])?.id)
    }

    @Test fun nextEpisodeLastReturnsNull() {
        val eps = listOf(episode(1, 1), episode(2, 1))
        assertEquals(null, SeriesLogic.nextEpisode(eps, eps[1]))
        assertEquals(null, SeriesLogic.nextEpisode(emptyList(), eps[0]))
    }

    @Test fun nextEpisodeHandlesShuffledInput() {
        val eps = listOf(episode(2, 2), episode(1, 2), episode(2, 1), episode(1, 1))
        assertEquals("s1e2", SeriesLogic.nextEpisode(eps, episode(1, 1))?.id)
        assertEquals("s2e1", SeriesLogic.nextEpisode(eps, episode(1, 2))?.id)
        assertEquals(null, SeriesLogic.nextEpisode(eps, episode(2, 2)))
    }

    @Test fun nextEpisodeCurrentNotInListFallsBackToNumbers() {
        val eps = listOf(episode(1, 1), episode(1, 3), episode(2, 1))
        // 当前集不在列表（如 S1E2 数据较旧）：按季/集号取其后第一集
        val missing = episode(1, 2).copy(id = "not-in-list")
        assertEquals("s1e3", SeriesLogic.nextEpisode(eps, missing)?.id)
        val beyond = episode(3, 1).copy(id = "not-in-list")
        assertEquals(null, SeriesLogic.nextEpisode(eps, beyond))
        // 季/集号缺失且不在列表：无法定位
        val unknown = MediaItem(id = "x", name = "?", type = "Episode")
        assertEquals(null, SeriesLogic.nextEpisode(eps, unknown))
    }

    @Test fun pickEpisodeSourcePrefersSameName() {
        val ep = episode(1, 2).copy(mediaSources = listOf(
            MediaSource(id = "a", name = "1080p"),
            MediaSource(id = "b", name = "4K 杜比"),
        ))
        // 沿用上一集的版本名；没有同名/没给偏好时用第一个；无版本返回 null
        assertEquals("b", SeriesLogic.pickEpisodeSource(ep, "4K 杜比")?.id)
        assertEquals("a", SeriesLogic.pickEpisodeSource(ep, "不存在的版本")?.id)
        assertEquals("a", SeriesLogic.pickEpisodeSource(ep, null)?.id)
        assertEquals(null, SeriesLogic.pickEpisodeSource(episode(1, 3), "4K 杜比"))
    }

    @Test fun defaultSubtitlePrefersChinese() {
        val c = listOf(
            SubtitleLogic.Candidate("eng", isDefault = true),
            SubtitleLogic.Candidate("chi", isDefault = false),
        )
        assertEquals(1, SubtitleLogic.pickDefaultIndex(c))
        assertEquals(0, SubtitleLogic.pickDefaultIndex(
            listOf(SubtitleLogic.Candidate("zh-Hans", false),
                   SubtitleLogic.Candidate("eng", true))))
        assertTrue(SubtitleLogic.isChinese("ZHO"))
        assertTrue(SubtitleLogic.isChinese("zh_TW"))
        assertFalse(SubtitleLogic.isChinese("eng"))
        assertFalse(SubtitleLogic.isChinese(null))
    }

    @Test fun defaultSubtitleFallsBackToDefaultFlag() {
        val c = listOf(
            SubtitleLogic.Candidate("eng", isDefault = false),
            SubtitleLogic.Candidate("jpn", isDefault = true),
        )
        assertEquals(1, SubtitleLogic.pickDefaultIndex(c))
    }

    @Test fun defaultSubtitleNoneWhenNoChineseOrDefault() {
        // 与 mpv auto 一致：不强选英文等非预期字幕，用户手动选
        assertEquals(-1, SubtitleLogic.pickDefaultIndex(
            listOf(SubtitleLogic.Candidate("eng", false),
                   SubtitleLogic.Candidate(null, false))))
        assertEquals(-1, SubtitleLogic.pickDefaultIndex(emptyList()))
    }

    @Test fun trackSelectionLabelAndOffState() {
        assertEquals("✓ 简体中文", TrackSelectionLogic.displayLabel("简体中文", true))
        assertEquals("English", TrackSelectionLogic.displayLabel("English", false))
        // 有一条选中 -> 不是关闭状态；一条没选/无轨道 -> 关闭字幕选中
        assertFalse(TrackSelectionLogic.subtitleOffSelected(listOf(
            TrackOption("0:0", "eng", selected = false),
            TrackOption("0:1", "chi", selected = true))))
        assertTrue(TrackSelectionLogic.subtitleOffSelected(listOf(
            TrackOption("0:0", "eng"))))
        assertTrue(TrackSelectionLogic.subtitleOffSelected(emptyList()))
    }

    @Test fun cleanReleaseNotesStripsGithubNoise() {
        val body = """
            ## What's Changed
            * feat: DV 内核字幕渲染 by @sungamma in #12
            * fix: 修复 mpv 加载失败 by @sungamma in https://github.com/sungamma/LumePlayer/pull/13

            ## New Contributors
            * @someone made their first contribution in #12

            **Full Changelog**: https://github.com/sungamma/LumePlayer/compare/v0.1.3...v0.1.4
        """.trimIndent()
        val cleaned = UpdateManager.cleanReleaseNotes(body)
        assertEquals(
            "* feat: DV 内核字幕渲染\n* fix: 修复 mpv 加载失败", cleaned)
    }

    @Test fun cleanReleaseNotesDropsDownloadHintOnly() {
        // 目前 workflow 的发布说明只有下载说明，清洗后应为空，走 commit 兜底
        assertEquals("", UpdateManager.cleanReleaseNotes(
            "下载说明：手机和小米盒子等 64 位设备装 arm64-v8a 版"))
        assertEquals("", UpdateManager.cleanReleaseNotes(null))
        assertEquals("", UpdateManager.cleanReleaseNotes("  \n\n"))
    }

    @Test fun cleanReleaseNotesKeepsChineseEntries() {
        val cleaned = UpdateManager.cleanReleaseNotes(
            "本版更新：\n\n\n• 电视剧季/集\n• [详情页](https://example.com) 补齐\n")
        assertEquals("本版更新：\n\n• 电视剧季/集\n• 详情页 补齐", cleaned)
    }

    @Test fun formatCommitNotesFiltersNoise() {
        val notes = UpdateManager.formatCommitNotes(listOf(
            "feat: DV 内核接字幕渲染\n\n详细说明第二行",
            "chore: 版本升级至 0.1.4",
            "Merge branch 'master'",
            "fix: 修复 mpv 内核加载失败",
            "feat: DV 内核接字幕渲染",
            "",
        ))
        assertEquals(
            "• feat: DV 内核接字幕渲染\n• fix: 修复 mpv 内核加载失败", notes)
    }

    @Test fun remoteKeysSeekAndShowWhenControlsHidden() {
        // 控制栏隐藏：左右快进退、上下呼出、确认暂停/播放并呼出（原有习惯）
        assertEquals(PlayerKeyAction.SeekBack,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Left))
        assertEquals(PlayerKeyAction.SeekForward,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Right))
        assertEquals(PlayerKeyAction.ShowControls,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Up))
        assertEquals(PlayerKeyAction.ShowControls,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Down))
        assertEquals(PlayerKeyAction.TogglePlayAndShow,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Center))
        assertEquals(PlayerKeyAction.Ignore,
            PlayerRemoteLogic.decide(false, false, RemoteKey.Other))
    }

    @Test fun remoteKeysPassToButtonsWhenControlsVisible() {
        // 控制栏显示：方向键/确认键交给按钮区移动焦点与触发，不再拦截做 seek
        for (key in listOf(RemoteKey.Left, RemoteKey.Right, RemoteKey.Up,
                           RemoteKey.Down, RemoteKey.Center)) {
            assertEquals(PlayerKeyAction.PassToControls,
                PlayerRemoteLogic.decide(true, false, key))
        }
        assertEquals(PlayerKeyAction.Ignore,
            PlayerRemoteLogic.decide(true, false, RemoteKey.Other))
    }

    @Test fun remoteKeysPassToDialogAndPlayPauseAlwaysToggles() {
        // 对话框打开时按键归对话框；媒体播放/暂停键任何状态直接切换
        for (key in RemoteKey.values()) {
            assertEquals(PlayerKeyAction.PassToControls,
                PlayerRemoteLogic.decide(true, true, key))
            assertEquals(PlayerKeyAction.PassToControls,
                PlayerRemoteLogic.decide(false, true, key))
        }
        assertEquals(PlayerKeyAction.TogglePlay,
            PlayerRemoteLogic.decide(false, false, RemoteKey.PlayPause))
        assertEquals(PlayerKeyAction.TogglePlay,
            PlayerRemoteLogic.decide(true, false, RemoteKey.PlayPause))
    }

    @Test fun remoteSeekStepsGrowWithStreakAndLongPress() {
        // 单点 10 秒，连点/长按递增，封顶 120 秒
        assertEquals(10_000L, RemoteSeekLogic.streakStepMs(1))
        assertEquals(20_000L, RemoteSeekLogic.streakStepMs(2))
        assertEquals(30_000L, RemoteSeekLogic.streakStepMs(3))
        assertEquals(60_000L, RemoteSeekLogic.streakStepMs(4))
        assertEquals(120_000L, RemoteSeekLogic.streakStepMs(5))
        assertEquals(120_000L, RemoteSeekLogic.streakStepMs(99))
        assertEquals(10_000L, RemoteSeekLogic.longPressStepMs(1))
        assertEquals(20_000L, RemoteSeekLogic.longPressStepMs(5))
        assertEquals(30_000L, RemoteSeekLogic.longPressStepMs(9))
        assertEquals(60_000L, RemoteSeekLogic.longPressStepMs(14))
        assertEquals(120_000L, RemoteSeekLogic.longPressStepMs(30))
        // 连点窗口：同方向 1.5 秒内算连点，换方向/超时不算
        assertTrue(RemoteSeekLogic.inStreakWindow(1000, 2000, 1, 1))
        assertFalse(RemoteSeekLogic.inStreakWindow(1000, 2000, 1, -1))
        assertFalse(RemoteSeekLogic.inStreakWindow(1000, 3000, 1, 1))
        assertFalse(RemoteSeekLogic.inStreakWindow(0, 1000, 1, 1))
    }

    @Test fun controlsAutoHideOnlyWhilePlayingWithoutDialog() {
        assertTrue(PlayerRemoteLogic.shouldAutoHide(true, true, false))
        assertFalse(PlayerRemoteLogic.shouldAutoHide(false, true, false))
        assertFalse(PlayerRemoteLogic.shouldAutoHide(true, false, false))
        assertFalse(PlayerRemoteLogic.shouldAutoHide(true, true, true))
    }

    @Test fun focusRestoreTargetMustStillBeInList() {
        assertEquals("b", PlayerRemoteLogic.restoreTargetId("b", listOf("a", "b")))
        assertEquals(null, PlayerRemoteLogic.restoreTargetId("gone", listOf("a", "b")))
        assertEquals(null, PlayerRemoteLogic.restoreTargetId(null, listOf("a")))
        assertEquals(null, PlayerRemoteLogic.restoreTargetId("a", emptyList()))
    }

    @Test fun focusRestoreKeyBelongsToOneSectionOnly() {
        assertEquals("item1",
            PlayerRemoteLogic.restoreIdForSection("resume:item1", "resume"))
        // 同一条目在「最新添加」板块不重复恢复，避免 requester 挂两处
        assertEquals(null,
            PlayerRemoteLogic.restoreIdForSection("resume:item1", "latest"))
        assertEquals(null, PlayerRemoteLogic.restoreIdForSection(null, "resume"))
        assertEquals(null, PlayerRemoteLogic.restoreIdForSection("resume:", "resume"))
    }

    @Test fun portraitVideoPlaysPortrait() {
        // 手机竖拍 9:16 / 3:4 竖屏播，横屏片保持横屏
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1080, 1920))
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1080, 1440))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 1920, 1080))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 3840, 2160))
    }

    @Test fun squareAndNearSquareStayLandscape() {
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 1080, 1080))
        // 接近方形（宽高比 0.95 / 恰好 0.9）不切竖屏
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 1000, 1050))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 900, 1000))
        // 略低于阈值判竖屏
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 899, 1000))
    }

    @Test fun rotationSwapsWidthHeight() {
        // 横向存储 + 旋转 90/270 = 竖屏显示；竖向存储 + 旋转 = 横屏显示
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1920, 1080, rotationDegrees = 90))
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1920, 1080, rotationDegrees = 270))
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1920, 1080, rotationDegrees = -90))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 1080, 1920, rotationDegrees = 90))
        // 旋转 180 不互换
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, 1080, 1920, rotationDegrees = 180))
        assertEquals(0.5625f,
            PlayerOrientationLogic.displayAspect(1920, 1080, 90)!!, 0.0001f)
    }

    @Test fun orientationModeManualOverride() {
        // 自动：按视频比例
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(OrientationMode.Auto, false, 0.5625f))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(OrientationMode.Auto, false, 1.78f))
        // 手动锁定：不跟随比例
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(
                OrientationMode.Landscape, false, 0.5625f))
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(
                OrientationMode.Portrait, false, 1.78f))
        // TV 任何模式都不干预
        assertEquals(PlayerOrientation.Unspecified,
            PlayerOrientationLogic.decide(OrientationMode.Portrait, true, 0.5f))
        // 循环切换与存储解析（坏值回退自动）
        assertEquals(OrientationMode.Landscape, OrientationMode.Auto.next())
        assertEquals(OrientationMode.Portrait,
            OrientationMode.Landscape.next())
        assertEquals(OrientationMode.Auto, OrientationMode.Portrait.next())
        assertEquals(OrientationMode.Portrait,
            OrientationMode.fromStorage("Portrait"))
        assertEquals(OrientationMode.Auto,
            OrientationMode.fromStorage("garbage"))
        assertEquals(OrientationMode.Auto, OrientationMode.fromStorage(null))
    }

    @Test fun manualOrientationRotatesMismatchedVideo() {
        // 竖拍视频被报成横屏（16:9）：手动竖屏应旋转画面铺满，
        // 有效宽高比取倒数（9:16），不再是中间一小条
        assertTrue(PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Portrait, false, 16f / 9f))
        assertEquals(9f / 16f, PlayerOrientationLogic.effectiveAspect(
            OrientationMode.Portrait, false, 16f / 9f)!!, 0.0001f)
        // 手动横屏 + 竖屏视频同理旋转
        assertTrue(PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Landscape, false, 9f / 16f))
        assertEquals(16f / 9f, PlayerOrientationLogic.effectiveAspect(
            OrientationMode.Landscape, false, 9f / 16f)!!, 0.0001f)
        // 方向与比例一致、自动模式、方形、TV、无尺寸都不旋转
        assertTrue(!PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Portrait, false, 9f / 16f))
        assertTrue(!PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Landscape, false, 16f / 9f))
        assertTrue(!PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Auto, false, 16f / 9f))
        assertTrue(!PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Portrait, false, 1f))
        assertTrue(!PlayerOrientationLogic.shouldRotateVideo(
            OrientationMode.Portrait, true, 16f / 9f))
        assertEquals(null, PlayerOrientationLogic.effectiveAspect(
            OrientationMode.Portrait, false, null))
        assertEquals(1f, PlayerOrientationLogic.effectiveAspect(
            OrientationMode.Portrait, false, 1f)!!, 0.0001f)
    }

    @Test fun downloadLogic() {
        // 键区分服务器/条目/版本
        assertTrue(DownloadLogic.keyFor("A", "1", "s1") !=
            DownloadLogic.keyFor("B", "1", "s1"))
        assertEquals(DownloadLogic.keyFor("A", "1", "s1"),
            DownloadLogic.keyFor("A", "1", "s1"))
        assertEquals("video.mkv", DownloadLogic.fileNameFor("mkv"))
        assertEquals("video.mp4", DownloadLogic.fileNameFor("mp4,m4v"))
        assertEquals("video.mkv", DownloadLogic.fileNameFor(null))
        assertEquals("video.mkv", DownloadLogic.fileNameFor("../evil"))
        assertEquals("1.50 GB", DownloadLogic.formatSize(1610612736))
        // 速度单位自动调整
        assertEquals("0 B/s", DownloadLogic.formatSpeed(0))
        assertEquals("512 B/s", DownloadLogic.formatSpeed(512))
        assertEquals("1.5 KB/s", DownloadLogic.formatSpeed(1536))
        assertEquals("2.50 MB/s",
            DownloadLogic.formatSpeed(2621440))
        assertEquals("1.00 GB/s",
            DownloadLogic.formatSpeed(1073741824))
        // 自动重试退避封顶
        assertEquals(3000L, DownloadLogic.retryDelayMillis(1))
        assertEquals(6000L, DownloadLogic.retryDelayMillis(2))
        assertEquals(60000L, DownloadLogic.retryDelayMillis(20))
        // 编解码往返：条目/版本/流/状态保留，下载中重启变暂停
        val item = MediaItem("id1", "片名", "Episode",
            seriesName = "剧", seriesId = "s", indexNumber = 3,
            parentIndexNumber = 1, serverKey = "A")
        val source = MediaSource("src1", container = "mkv",
            sizeBytes = 1000, streams = listOf(
                MediaStream(0, "Video", codec = "hevc",
                    videoRangeType = "DOVI", dvProfile = 7,
                    width = 3840, height = 2160),
                MediaStream(2, "Subtitle", codec = "srt",
                    language = "chi", isExternal = true)))
        val entry = DownloadEntry("k1", item, source, "video.mkv",
            subtitleFiles = listOf("sub-2.srt"), totalBytes = 1000,
            downloadedBytes = 400, status = DownloadStatus.Downloading)
        val decoded = DownloadLogic.decode(
            DownloadLogic.encode(listOf(entry)))
        assertEquals(1, decoded.size)
        assertEquals(DownloadStatus.Paused, decoded[0].status)
        assertEquals("剧", decoded[0].item.seriesName)
        assertEquals(7, decoded[0].source?.videoStream?.dvProfile)
        assertEquals(listOf("sub-2.srt"), decoded[0].subtitleFiles)
        assertEquals(0.4f, decoded[0].progress, 0.001f)
        assertTrue(DownloadLogic.decode("bad").isEmpty())
        // 整季批量：已下载/进行中跳过不重复，暂停/失败续传
        assertEquals(DownloadLogic.BatchAction.Enqueue,
            DownloadLogic.batchAction(null))
        assertEquals(DownloadLogic.BatchAction.SkipDone,
            DownloadLogic.batchAction(DownloadStatus.Done))
        assertEquals(DownloadLogic.BatchAction.SkipActive,
            DownloadLogic.batchAction(DownloadStatus.Downloading))
        assertEquals(DownloadLogic.BatchAction.SkipActive,
            DownloadLogic.batchAction(DownloadStatus.Queued))
        assertEquals(DownloadLogic.BatchAction.Resume,
            DownloadLogic.batchAction(DownloadStatus.Paused))
        assertEquals(DownloadLogic.BatchAction.Resume,
            DownloadLogic.batchAction(DownloadStatus.Failed))
    }

    @Test fun selectionLogic() {
        val keys = listOf("e1", "e2", "e3", "e4", "e5")
        // 点选切换
        assertEquals(setOf("e2"), SelectionLogic.toggle(emptySet(), "e2"))
        assertEquals(emptySet<String>(),
            SelectionLogic.toggle(setOf("e2"), "e2"))
        // 全选/取消全选
        assertEquals(keys.toSet(), SelectionLogic.selectAll(keys))
        assertEquals(keys.toSet(),
            SelectionLogic.toggleAll(setOf("e1"), keys))
        assertEquals(emptySet<String>(),
            SelectionLogic.toggleAll(keys.toSet(), keys))
        // 选到此处：锚点到目标整段并入，原已选保留（正/反向）
        assertEquals(setOf("e1", "e2", "e3", "e4"),
            SelectionLogic.selectToHere(setOf("e1", "e2"), keys, "e2", "e4"))
        assertEquals(setOf("e2", "e3", "e4"),
            SelectionLogic.selectToHere(setOf("e4"), keys, "e4", "e2"))
        // 无锚点只选目标；目标不在列表不改变
        assertEquals(setOf("e3"),
            SelectionLogic.selectToHere(emptySet(), keys, null, "e3"))
        assertEquals(setOf("e1"),
            SelectionLogic.selectToHere(setOf("e1"), keys, "e1", "nope"))
    }

    @Test fun proxyLogic() {
        // 关代理=直连，永远合法
        assertEquals(null, ProxyLogic.validate(ProxyConfig()))
        assertEquals(java.net.Proxy.NO_PROXY,
            ProxyLogic.toJavaProxy(ProxyConfig()))
        assertEquals("直连（不走代理）",
            ProxyLogic.describe(ProxyConfig()))
        // 开代理校验主机/端口
        assertTrue(ProxyLogic.validate(
            ProxyConfig(true, "HTTP", "", 7890)) != null)
        assertTrue(ProxyLogic.validate(
            ProxyConfig(true, "HTTP", "127.0.0.1", 0)) != null)
        assertTrue(ProxyLogic.validate(
            ProxyConfig(true, "HTTP", "127.0.0.1", 70000)) != null)
        assertEquals(null, ProxyLogic.validate(
            ProxyConfig(true, "SOCKS", "127.0.0.1", 1080)))
        // 主机归一：协议头/路径/host:port 误粘
        assertEquals("127.0.0.1",
            ProxyLogic.normalizeHost(" http://127.0.0.1:7890/ "))
        assertEquals("proxy.example.com",
            ProxyLogic.normalizeHost("socks5://proxy.example.com"))
        assertEquals("::1", ProxyLogic.normalizeHost("[::1]"))
        // 类型归一与 java 代理类型
        assertEquals(java.net.Proxy.Type.SOCKS, ProxyLogic.toJavaProxy(
            ProxyConfig(true, "socks", "127.0.0.1", 1080)).type())
        assertEquals(java.net.Proxy.Type.HTTP, ProxyLogic.toJavaProxy(
            ProxyConfig(true, "http", "127.0.0.1", 7890)).type())
        // mpv 只支持 HTTP 代理
        assertEquals("http://127.0.0.1:7890", ProxyLogic.mpvProxyUrl(
            ProxyConfig(true, "HTTP", "127.0.0.1", 7890)))
        assertEquals(null, ProxyLogic.mpvProxyUrl(
            ProxyConfig(true, "SOCKS", "127.0.0.1", 1080)))
        assertEquals(null, ProxyLogic.mpvProxyUrl(ProxyConfig()))
        assertEquals("HTTP 代理 127.0.0.1:7890", ProxyLogic.describe(
            ProxyConfig(true, "HTTP", "127.0.0.1", 7890)))
    }

    @Test fun downloadPathLogic() {
        val ep = MediaItem(id = "e1", name = "冰淇淋", type = "Episode",
            seriesName = "爆笑虫子", seasonName = "第 1 季",
            indexNumber = 2, parentIndexNumber = 1, serverKey = "A")
        val src = MediaSource("s1", container = "mkv")
        // 兜底结构：电视剧/剧名/季/剧名 S01E02 集名
        assertEquals("电视剧/爆笑虫子/第 1 季/爆笑虫子 S01E02 冰淇淋.mkv",
            DownloadPathLogic.relativePath(ep, src))
        // 祖先链结构：真实媒体库名/剧名/季名，顺序不限
        val ancestors = listOf(
            MediaItem(id = "season", name = "Season 1", type = "Season"),
            MediaItem(id = "series", name = "爆笑虫子", type = "Series"),
            MediaItem(id = "lib", name = "动画片", type = "CollectionFolder"),
            MediaItem(id = "root", name = "root", type = "UserRootFolder"),
        )
        assertEquals("动画片/爆笑虫子/Season 1/爆笑虫子 S01E02 冰淇淋.mkv",
            DownloadPathLogic.relativePath(ep, src, ancestors))
        // 服务器原文件名优先（源路径/条目路径）
        val srcPath = MediaSource("s2", container = "mkv",
            path = "/media/动画/爆笑虫子/Season 1/Larva.S01E02.mkv")
        assertEquals("动画片/爆笑虫子/Season 1/Larva.S01E02.mkv",
            DownloadPathLogic.relativePath(ep, srcPath, ancestors))
        // 电影兜底：电影/片名 (年)/片名
        val movie = MediaItem(id = "m1", name = "流浪地球",
            type = "Movie", productionYear = 2019, serverKey = "A")
        assertEquals("电影/流浪地球 (2019)/流浪地球.mkv",
            DownloadPathLogic.relativePath(movie, src))
        // 非法字符清洗与同名冲突后缀
        assertEquals("a b c", DownloadPathLogic.sanitizeSegment("a/b:c"))
        assertEquals("未命名", DownloadPathLogic.sanitizeSegment("///"))
        val existing = setOf("电视剧/剧/Season 1/e.mkv",
            "电视剧/剧/Season 1/e (2).mkv")
        assertEquals("电视剧/剧/Season 1/e (3).mkv",
            DownloadPathLogic.dedupeRelativePath(
                "电视剧/剧/Season 1/e.mkv") { it in existing })
        // 字幕与视频同名加语言后缀
        assertEquals("Larva.S01E02.chi.srt",
            DownloadPathLogic.subtitleFileName(
                "动画片/爆笑虫子/Season 1/Larva.S01E02.mkv",
                "chi", 2, "srt"))
        // 旧下载记录兼容：无 relativePath 解码为 null（内部目录）
        val legacy = DownloadLogic.decode(
            "[{\"key\":\"k\",\"fileName\":\"video.mkv\"," +
                "\"item\":{\"id\":\"i1\",\"name\":\"片\"," +
                "\"type\":\"Movie\",\"serverKey\":\"A\"}}]")
        assertEquals(1, legacy.size)
        assertEquals(null, legacy[0].relativePath)
        // 新记录相对路径/存储根往返
        val entry = DownloadEntry("k2", ep, src, "e.mkv",
            relativePath = "动画片/爆笑虫子/Season 1/e.mkv",
            storageRoot = "public")
        val decoded = DownloadLogic.decode(
            DownloadLogic.encode(listOf(entry)))
        assertEquals("动画片/爆笑虫子/Season 1/e.mkv",
            decoded[0].relativePath)
        assertEquals("public", decoded[0].storageRoot)
        assertEquals("第 1 季", decoded[0].item.seasonName)
    }

    @Test fun updatePackageCleanupLogic() {
        assertEquals("0.8.2", UpdateManager.packageVersionOf(
            "LumePlayer-v0.8.2-arm64-v8a.apk"))
        assertEquals("0.8.2", UpdateManager.packageVersionOf(
            "LumePlayer-v0.8.2-universal.apk.part"))
        assertEquals(null, UpdateManager.packageVersionOf("other.apk"))
        // 更新完（当前>=包版本）删除；取消安装（包更新）保留重试
        assertTrue(UpdateManager.shouldDeletePackage(
            "LumePlayer-v0.8.2-arm64-v8a.apk", "0.8.2"))
        assertTrue(UpdateManager.shouldDeletePackage(
            "LumePlayer-v0.8.1-arm64-v8a.apk", "0.8.2"))
        assertTrue(!UpdateManager.shouldDeletePackage(
            "LumePlayer-v0.8.3-arm64-v8a.apk", "0.8.2"))
        assertTrue(!UpdateManager.shouldDeletePackage(
            "random.apk", "0.8.2"))
    }

    @Test fun playbackTuningLogic() {
        val gb = 1024L * 1024 * 1024
        assertTrue(PlaybackTuningLogic.mpvCache(8 * gb).demuxerMaxBytes >
            PlaybackTuningLogic.mpvCache(4 * gb).demuxerMaxBytes)
        assertTrue(PlaybackTuningLogic.mpvCache(4 * gb).demuxerMaxBytes >
            PlaybackTuningLogic.mpvCache(2 * gb).demuxerMaxBytes)
        // 局域网判定
        assertTrue(PlaybackTuningLogic.isLanUrl("http://192.168.1.10:8096"))
        assertTrue(PlaybackTuningLogic.isLanUrl("http://10.0.0.5:8096"))
        assertTrue(PlaybackTuningLogic.isLanUrl("http://172.16.0.2"))
        assertTrue(PlaybackTuningLogic.isLanUrl("http://nas.local:8096"))
        assertTrue(PlaybackTuningLogic.isLanUrl("http://localhost:8096"))
        assertFalse(PlaybackTuningLogic.isLanUrl("https://emby.example.com"))
        assertFalse(PlaybackTuningLogic.isLanUrl("http://8.8.8.8:8096"))
        assertFalse(PlaybackTuningLogic.isLanUrl("http://172.32.0.2"))
        // 局域网起播等待更短
        assertTrue(PlaybackTuningLogic.dvBuffer(true).bufferForPlaybackMs <
            PlaybackTuningLogic.dvBuffer(false).bufferForPlaybackMs)
        // 速度文案与缓冲分级
        assertEquals(null, PlaybackTuningLogic.formatSpeed(0))
        assertEquals("512 KB/s",
            PlaybackTuningLogic.formatSpeed(512 * 1024))
        assertEquals("12.5 MB/s",
            PlaybackTuningLogic.formatSpeed(13107200))
        assertEquals("正在起播…",
            PlaybackTuningLogic.bufferingLabel(false, 1000))
        assertEquals("缓冲中…",
            PlaybackTuningLogic.bufferingLabel(true, 1000))
        assertEquals("网络较慢，正在缓冲…",
            PlaybackTuningLogic.bufferingLabel(true, 9000))
    }

    @Test fun pipLogic() {
        assertTrue(PipLogic.shouldAutoEnter(false, true, false))
        assertFalse(PipLogic.shouldAutoEnter(true, true, false))
        assertFalse(PipLogic.shouldAutoEnter(false, false, false))
        assertFalse(PipLogic.shouldAutoEnter(false, true, true))
        // 比例钳制到系统范围，未知用 16:9
        assertEquals(16f / 9f, PipLogic.pipAspect(null), 0.001f)
        assertEquals(16f / 9f, PipLogic.pipAspect(0f), 0.001f)
        assertEquals(0.5625f, PipLogic.pipAspect(0.5625f), 0.001f)
        assertEquals(PipLogic.MAX_ASPECT, PipLogic.pipAspect(3.5f), 0.001f)
        assertEquals(PipLogic.MIN_ASPECT, PipLogic.pipAspect(0.2f), 0.001f)
        val (num, den) = PipLogic.aspectRational(1.78f)
        assertEquals(1780, num); assertEquals(1000, den)
    }

    @Test fun tvNeverChangesOrientation() {
        assertEquals(PlayerOrientation.Unspecified,
            PlayerOrientationLogic.decide(true, 1080, 1920))
        assertEquals(PlayerOrientation.Unspecified,
            PlayerOrientationLogic.decide(true, 1920, 1080))
        assertEquals(PlayerOrientation.Unspecified,
            PlayerOrientationLogic.decide(true, null as Float?))
    }

    @Test fun unknownSizeKeepsLandscapeUntilCorrected() {
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, null, null))
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 0, 1920))
        assertEquals(null, PlayerOrientationLogic.displayAspect(null, 1920))
        assertEquals(null, PlayerOrientationLogic.displayAspect(1080, 0))
        // 像素宽高比参与计算（变形宽银幕）
        assertEquals(PlayerOrientation.Landscape,
            PlayerOrientationLogic.decide(false, 720, 480,
                pixelAspect = 32f / 27f))
    }

    @Test fun streamRotationParses() {
        val json = """{"Items":[{"Id":"v1","Name":"竖屏视频","Type":"Movie",
          "MediaSources":[{"Id":"s1","MediaStreams":[
            {"Index":0,"Type":"Video","Codec":"h264","Width":1920,"Height":1080,
             "Rotation":90}]}]}]}"""
        val stream = EmbyApi.Parser.parseItems(json)[0]
            .mediaSources[0].videoStream!!
        assertEquals(90, stream.rotation)
        assertEquals(PlayerOrientation.Portrait,
            PlayerOrientationLogic.decide(false, stream.width, stream.height,
                stream.rotation ?: 0))
    }

    @Test fun seasonEpisodeFieldsParse() {
        val json = """{"Items":[
          {"Id":"ep1","Name":"第一集","Type":"Episode","SeriesId":"ser1",
           "SeriesName":"某剧","SeasonId":"sea1","SeasonName":"第 1 季",
           "IndexNumber":1,"ParentIndexNumber":1,"RunTimeTicks":27000000000,
           "Overview":"简介","ImageTags":{"Primary":"t1"},
           "UserData":{"Played":false,"PlaybackPositionTicks":100000000,
             "PlayedPercentage":37.0,"UnplayedItemCount":5}},
          {"Id":"sea1","Name":"第 1 季","Type":"Season","IndexNumber":1,
           "UserData":{"UnplayedItemCount":5}}
        ]}"""
        val items = EmbyApi.Parser.parseItems(json)
        assertEquals(2, items.size)
        val ep = items[0]
        assertEquals("ser1", ep.seriesId)
        assertEquals("sea1", ep.seasonId)
        assertEquals(1, ep.indexNumber)
        assertEquals(0.37f, ep.progressFraction, 0.001f)
        assertEquals(5, items[1].unplayedItemCount)
    }

    @Test fun libraryQueryDefaultsKeepOneCardPerSeries() {
        val params = LibraryQuery().queryParams("lib1", 0, 60)
        assertEquals("lib1", params["ParentId"])
        // 一部剧一张卡：不含 Episode，单集不平铺
        assertEquals("Movie,Series,Video", params["IncludeItemTypes"])
        assertEquals("SortName", params["SortBy"])
        assertEquals("Ascending", params["SortOrder"])
        assertEquals("0", params["StartIndex"])
        assertEquals("60", params["Limit"])
        assertEquals("true", params["EnableTotalRecordCount"])
        // 全部筛选不带已看/收藏/年份参数
        assertFalse(params.containsKey("IsPlayed"))
        assertFalse(params.containsKey("IsFavorite"))
        assertFalse(params.containsKey("Years"))
    }

    @Test fun libraryQuerySortAndFilterParams() {
        val q = LibraryQuery(sort = LibrarySort.CommunityRatingDesc,
            filter = LibraryFilter.Unplayed, year = 2024)
        val params = q.queryParams("lib1", 120, 60)
        assertEquals("CommunityRating", params["SortBy"])
        assertEquals("Descending", params["SortOrder"])
        assertEquals("false", params["IsPlayed"])
        assertEquals("2024", params["Years"])
        assertEquals("120", params["StartIndex"])
        assertTrue(q.toQueryString("lib1", 120, 60)
            .contains("SortBy=CommunityRating&SortOrder=Descending"))
        // 每种排序都有服务器参数；已看/收藏筛选各自成参
        for (sort in LibrarySort.values()) {
            assertTrue(sort.sortBy.isNotBlank() && sort.sortOrder.isNotBlank())
        }
        assertEquals("true", LibraryQuery(filter = LibraryFilter.Played)
            .queryParams("l", 0, 60)["IsPlayed"])
        val fav = LibraryQuery(filter = LibraryFilter.Favorite)
            .queryParams("l", 0, 60)
        assertEquals("true", fav["IsFavorite"])
        assertFalse(fav.containsKey("IsPlayed"))
        assertEquals("DateCreated", LibrarySort.DateCreatedDesc.sortBy)
        assertEquals("ProductionYear", LibrarySort.ProductionYearDesc.sortBy)
        assertEquals("PremiereDate", LibrarySort.PremiereDateDesc.sortBy)
    }

    @Test fun libraryPagingHasMoreAndNextStart() {
        assertTrue(LibraryPaging.hasMore(60, 250, 60))
        assertEquals(60, LibraryPaging.nextStartIndex(60, 250, 60))
        assertFalse(LibraryPaging.hasMore(250, 250, 10))
        assertEquals(null, LibraryPaging.nextStartIndex(250, 250, 10))
        // 总数未知时按本页是否满页判断
        assertTrue(LibraryPaging.hasMore(60, 0, LibraryPaging.PAGE_SIZE))
        assertFalse(LibraryPaging.hasMore(70, 0, 10))
    }

    @Test fun libraryPagingShouldLoadMoreNearBottomOnly() {
        // 滚到末尾 12 条内触发；靠前、加载中、无下一页、未布局都不触发
        assertTrue(LibraryPaging.shouldLoadMore(55, 60, true, false))
        assertFalse(LibraryPaging.shouldLoadMore(10, 60, true, false))
        assertFalse(LibraryPaging.shouldLoadMore(59, 60, true, true))
        assertFalse(LibraryPaging.shouldLoadMore(59, 60, false, false))
        assertFalse(LibraryPaging.shouldLoadMore(-1, 60, true, false))
        assertFalse(LibraryPaging.shouldLoadMore(0, 0, true, false))
    }

    @Test fun libraryPagingMergeDedupesById() {
        val a = MediaItem(id = "a", name = "A", type = "Movie")
        val b = MediaItem(id = "b", name = "B", type = "Series")
        val c = MediaItem(id = "c", name = "C", type = "Movie")
        assertEquals(listOf("a", "b", "c"),
            LibraryPaging.mergePage(listOf(a, b), listOf(b, c)).map { it.id })
    }

    @Test fun itemsPageParsesTotalCountAndFavorite() {
        val json = """{"Items":[
          {"Id":"m1","Name":"片一","Type":"Movie","ProductionYear":2024,
           "UserData":{"Played":true,"IsFavorite":true}},
          {"Id":"s1","Name":"剧一","Type":"Series","UserData":{"Played":false}}
        ],"TotalRecordCount":250,"StartIndex":60}"""
        val page = EmbyApi.Parser.parseItemsPage(json, requestedStartIndex = 60)
        assertEquals(2, page.items.size)
        assertEquals(250, page.totalRecordCount)
        assertEquals(60, page.startIndex)
        assertTrue(page.items[0].isFavorite)
        assertFalse(page.items[1].isFavorite)
        // 缺总数时退回本页条数，不崩
        val bare = EmbyApi.Parser.parseItemsPage("""{"Items":[]}""")
        assertEquals(0, bare.totalRecordCount)
    }

    @Test fun libraryYearsParseDescending() {
        val years = EmbyApi.Parser.parseYears(
            org.json.JSONObject("""{"Years":[2020,2024,2024,0,2022]}"""))
        assertEquals(listOf(2024, 2022, 2020), years)
        assertEquals(emptyList<Int>(), EmbyApi.Parser.parseYears(null))
        assertEquals(emptyList<Int>(),
            EmbyApi.Parser.parseYears(org.json.JSONObject("""{}""")))
    }

    // ---- P1-1 详情页：收藏/已看/演职员/相似/从头播放/版本徽章 ----

    @Test fun detailPeopleAndGenresParse() {
        val json = """{"Id":"m1","Name":"片名","Type":"Movie",
            "Genres":["剧情","犯罪","剧情"],
            "OfficialRating":"PG-13",
            "People":[
              {"Id":"p1","Name":"演员甲","Role":"主角","Type":"Actor","PrimaryImageTag":"t1"},
              {"Id":"p2","Name":"导演乙","Type":"Director"},
              {"Id":"p3","Name":"","Type":"Actor"}],
            "UserData":{"IsFavorite":true,"Played":false,"PlaybackPositionTicks":500}}"""
        val item = EmbyApi.Parser.parseItems("[$json]")[0]
        assertEquals(listOf("剧情", "犯罪"), item.genres)
        assertEquals("PG-13", item.officialRating)
        assertEquals(2, item.people.size)
        assertEquals("主角", item.people[0].roleLabel)
        assertEquals("导演", item.people[1].roleLabel)
        assertTrue(item.isFavorite)
    }

    @Test fun detailNullAndAbnormalFieldsDoNotCrash() {
        // 华语电影类详情闪退防护：服务器显式 null、重复演职员/
        // 类型/版本/流、异常数值都清洗成可渲染的安全值。
        val json = """{"Id":"m-null","Name":null,"Type":"Movie",
            "Overview":null,"ProductionYear":99999,
            "CommunityRating":"NaN","OfficialRating":null,
            "ImageTags":{"Primary":null},"BackdropImageTags":[null],
            "Genres":["剧情",null,"剧情","null",""],
            "People":[
              {"Id":"p1","Name":"演员甲","Role":null,"Type":"Actor"},
              {"Id":"p1","Name":"演员甲","Role":null,"Type":"Actor"},
              {"Id":null,"Name":null,"Type":"Actor"}],
            "MediaSources":[
              {"Id":"s1","Name":null,"Container":"mkv",
               "MediaStreams":[
                 {"Index":0,"Type":null,"Codec":null,"Width":999999},
                 {"Index":0,"Type":null,"Codec":null,"Width":999999}]},
              {"Id":"s1","Name":null,"Container":"mkv",
               "MediaStreams":[]}],
            "UserData":{"PlayedPercentage":"Infinity"}}"""
        val parsed = EmbyApi.Parser.parseItems("[$json]")[0]
        assertEquals("", parsed.name)
        assertEquals(null, parsed.overview)
        assertEquals(null, parsed.primaryImageTag)
        assertEquals(null, parsed.backdropImageTag)
        assertEquals(listOf("剧情"), parsed.genres)
        val safe = DetailLogic.sanitizeForDetail(parsed)
        assertEquals("未命名", safe.name)
        assertEquals(null, safe.productionYear)
        assertEquals(null, safe.communityRating)
        assertEquals(1, safe.people.size)
        assertEquals(1, safe.mediaSources.size)
        assertEquals(1, safe.mediaSources[0].streams.size)
        assertEquals("Other", safe.mediaSources[0].streams[0].type)
        assertEquals(null, safe.mediaSources[0].streams[0].width)
        assertEquals(null, safe.playedPercentage)
        // 横行重复条目去重，避免 Lazy 列表重复 key 闪退
        val dup = listOf(safe, safe,
            safe.copy(serverKey = "other"))
        assertEquals(2, DetailLogic.dedupeItems(dup).size)
    }

    @Test fun favoriteAndPlayedToggleLogic() {
        val item = MediaItem(id = "m1", name = "片", type = "Movie",
            playbackPositionTicks = 12345, playedPercentage = 40.0)
        assertTrue(DetailLogic.hasResume(item))
        assertTrue(DetailLogic.applyFavorite(item, true).isFavorite)
        assertFalse(DetailLogic.applyFavorite(item.copy(isFavorite = true), false).isFavorite)
        // 标已看清进度，不再显示继续播放；取消已看不动
        val played = DetailLogic.applyPlayed(item, true)
        assertTrue(played.played)
        assertEquals(0L, played.playbackPositionTicks)
        assertFalse(DetailLogic.hasResume(played))
        assertFalse(DetailLogic.applyPlayed(played, false).played)
        // 从头播放清零位置但不改已看/收藏状态
        val restart = DetailLogic.restartItem(item.copy(isFavorite = true))
        assertEquals(0L, restart.playbackPositionTicks)
        assertTrue(restart.isFavorite)
        assertEquals("★ 已收藏", DetailLogic.favoriteLabel(true))
        assertEquals("☆ 收藏", DetailLogic.favoriteLabel(false))
        assertEquals("✓ 已看", DetailLogic.playedLabel(true))
        assertEquals("标记已看", DetailLogic.playedLabel(false))
    }

    @Test fun peopleAndSimilarDedupe() {
        val people = listOf(
            Person("p1", "甲", role = "主角", type = "Actor"),
            Person("p1", "甲", role = "主角", type = "Actor"),
            Person("p1", "甲", role = "配角", type = "Actor"),
            Person("p2", "", type = "Actor"),
        )
        assertEquals(2, DetailLogic.displayPeople(people).size)
        val similar = listOf(
            MediaItem(id = "m1", name = "自己", type = "Movie"),
            MediaItem(id = "m2", name = "乙", type = "Movie"),
            MediaItem(id = "m2", name = "乙重复", type = "Movie"),
            MediaItem(id = "m3", name = "丙", type = "Series"),
        )
        assertEquals(listOf("m2", "m3"),
            DetailLogic.filterSimilar(similar, "m1").map { it.id })
    }

    @Test fun sourceBadgesFormat() {
        assertEquals("", DetailLogic.formatFileSize(null))
        assertEquals("500 B", DetailLogic.formatFileSize(500))
        assertEquals("1.5 KB", DetailLogic.formatFileSize(1536))
        assertEquals("12.5 GB", DetailLogic.formatFileSize(13_421_772_800L))
        assertEquals("", DetailLogic.formatBitrate(null))
        assertEquals("25.0 Mbps", DetailLogic.formatBitrate(25_000_000))
        assertEquals("640 kbps", DetailLogic.formatBitrate(640_000))
        assertEquals("4K", DetailLogic.resolutionLabel(3840, 1608))
        assertEquals("1080p", DetailLogic.resolutionLabel(1920, 1080))
        assertEquals("720p", DetailLogic.resolutionLabel(1280, 720))
        assertEquals(null, DetailLogic.resolutionLabel(null, null))
        val source = MediaSource(id = "s1", container = "mkv",
            sizeBytes = 13_421_772_800L, bitrate = 25_000_000,
            streams = listOf(
                MediaStream(index = 0, type = "Video", codec = "hevc",
                    width = 3840, height = 2160, videoRangeType = "DOVIWithHDR10"),
                MediaStream(index = 1, type = "Audio", codec = "truehd",
                    channels = 8, isDefault = true),
                MediaStream(index = 2, type = "Audio", codec = "aac", channels = 2),
            ))
        assertEquals(
            listOf("4K", "3840×2160", "杜比视界", "HEVC", "TrueHD 7.1",
                "MKV", "12.5 GB", "25.0 Mbps"),
            DetailLogic.sourceBadges(source))
        // 无元数据时不产生空徽章
        assertTrue(DetailLogic.sourceBadges(MediaSource(id = "s2")).isEmpty())
        assertEquals("HDR10+", DetailLogic.dynamicRangeLabel(
            MediaStream(index = 0, type = "Video", videoRangeType = "HDR10Plus")))
        assertEquals("E-AC-3 5.1", DetailLogic.audioLabel(
            MediaStream(index = 1, type = "Audio", codec = "eac3", channels = 6)))
    }

    @Test fun homeSectionsAssembleOrderAndEmptyHidden() {
        fun item(id: String, type: String = "Movie") =
            MediaItem(id = id, name = id, type = type)
        val featured = listOf(item("f1"))
        val sections = HomeLogic.assemble(
            resume = listOf(item("r1", "Episode"), item("r1", "Episode")),
            nextUp = emptyList(),
            favorites = listOf(item("fav1", "Series")),
            // 随机里混着已进轮播/收藏的，应被去掉；音频条目不进首页
            random = listOf(item("f1"), item("fav1", "Series"), item("x1"),
                item("a1", "Audio")),
            featured = featured,
            libraryRows = listOf(
                HomeSection(HomeLogic.librarySectionKey("lib1"), "电影最新添加",
                    listOf(item("m1")), unplayedCount = 12),
                HomeSection(HomeLogic.librarySectionKey("lib2"), "空库最新添加",
                    emptyList()),
            ),
            globalLatest = listOf(item("g1")),
        )
        assertEquals(listOf("resume", "favorites", "random", "library:lib1"),
            sections.map { it.key })
        assertEquals(listOf("r1"), sections[0].items.map { it.id })
        assertEquals(listOf("x1"), sections[2].items.map { it.id })
        // 有按库最新时不再显示全局最新，避免重复
        assertTrue(sections.none { it.key == "latest" })
        assertEquals("电影最新添加 · 未看 12",
            HomeLogic.sectionTitle(sections[3].title, sections[3].unplayedCount))
    }

    @Test fun homeLibraryRowsCappedAndLatestFallback() {
        fun item(id: String) = MediaItem(id = id, name = id, type = "Movie")
        val rows = (1..10).map {
            HomeSection(HomeLogic.librarySectionKey("lib$it"), "库$it 最新添加",
                listOf(item("m$it")))
        }
        val capped = HomeLogic.assemble(emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), rows, listOf(item("g1")))
        assertEquals(HomeLogic.MAX_LIBRARY_ROWS, capped.size)
        // 按库最新全空时回退全局最新一行
        val fallback = HomeLogic.assemble(emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(),
            listOf(HomeSection("library:lib1", "空", emptyList())),
            listOf(item("g1"), item("g1")))
        assertEquals(listOf("latest"), fallback.map { it.key })
        assertEquals(listOf("g1"), fallback[0].items.map { it.id })
        // 全空则首页无板块（界面只剩媒体库行）
        assertTrue(HomeLogic.assemble(emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test fun homeFeaturedPickPrefersBackdropAndDedupes() {
        fun item(id: String, type: String = "Movie", backdrop: Boolean = false) =
            MediaItem(id = id, name = id, type = type,
                backdropImageTag = if (backdrop) "tag-$id" else null)
        val featured = HomeLogic.featuredItems(
            random = listOf(item("r1"), item("r2", backdrop = true),
                item("e1", "Episode", backdrop = true)),
            favorites = listOf(item("r2", backdrop = true),
                item("fav1", "Series", backdrop = true)),
            latest = listOf(item("l1")),
            limit = 3,
        )
        // 有背景图优先、去重、单集不进轮播
        assertEquals(listOf("r2", "fav1", "r1"), featured.map { it.id })
        assertEquals(null, HomeLogic.unplayedLabel(null))
        assertEquals(null, HomeLogic.unplayedLabel(0))
        assertEquals("未看 3", HomeLogic.unplayedLabel(3))
        assertEquals("电影", HomeLogic.sectionTitle("电影", null))
        // LibraryView 未看数由界面按 id 对照，不进模型
        assertEquals("lib1", LibraryView("lib1", "电影", "movies").id)
    }

    @Test fun searchHistoryAddDedupeCapAndRemove() {
        var history = emptyList<String>()
        history = SearchHistoryLogic.add(history, " 流浪地球 ")
        history = SearchHistoryLogic.add(history, "三体")
        // 重复搜（忽略大小写）移到最前，不留两条
        history = SearchHistoryLogic.add(history, "avatar")
        history = SearchHistoryLogic.add(history, "Avatar")
        assertEquals(listOf("Avatar", "三体", "流浪地球"), history)
        // 空词不记录
        assertEquals(history, SearchHistoryLogic.add(history, "   "))
        // 上限 12 条，最新在前、最旧被截掉
        var capped = emptyList<String>()
        for (i in 1..15) capped = SearchHistoryLogic.add(capped, "词$i")
        assertEquals(SearchHistoryLogic.MAX_ENTRIES, capped.size)
        assertEquals("词15", capped.first())
        assertEquals("词4", capped.last())
        // 删除一条（忽略大小写）
        assertEquals(listOf("三体", "流浪地球"),
            SearchHistoryLogic.remove(history, "avatar"))
        // 编解码往返；坏数据（空/空白）解出空历史
        assertEquals(history,
            SearchHistoryLogic.decode(SearchHistoryLogic.encode(history)))
        assertTrue(SearchHistoryLogic.decode(null).isEmpty())
        assertTrue(SearchHistoryLogic.decode("  ").isEmpty())
        // 词里的换行被清理，不破坏编码
        assertEquals(listOf("a b"),
            SearchHistoryLogic.add(emptyList(), "a\nb"))
    }

    @Test fun searchGroupingOrderDedupeAndPeople() {
        fun item(id: String, type: String) = MediaItem(id = id, name = id, type = type)
        val results = SearchLogic.group(
            items = listOf(
                item("e1", "Episode"), item("m1", "Movie"), item("s1", "Series"),
                item("m1", "Movie"), item("m2", "Movie"), item("v1", "Video"),
                item("x1", "BoxSet"), item("", "Movie"),
            ),
            people = listOf(
                Person(id = "p1", name = "演员甲"),
                Person(id = "p1", name = "演员甲"),
                Person(id = "", name = "无名氏"),
                Person(id = "p2", name = "导演乙", type = "Director"),
            ),
        )
        // 分组顺序电影→电视剧→合集→单集→视频，空分组不出现
        assertEquals(listOf("电影", "电视剧", "合集", "单集", "视频"),
            results.groups.map { it.title })
        assertEquals(listOf("m1", "m2"), results.groups[0].items.map { it.id })
        assertEquals(listOf("x1"), results.groups[2].items.map { it.id })
        assertEquals(6, results.itemCount)
        assertEquals(listOf("p1", "p2"), results.people.map { it.id })
        assertFalse(results.isEmpty)
        assertTrue(SearchLogic.group(emptyList(), emptyList()).isEmpty)
        assertEquals("演职员", SearchLogic.typeLabel("Person"))
        assertEquals(null, SearchLogic.typeLabel("Unknown"))
        assertTrue(SearchLogic.emptyMessage(" 不存在 ").contains("不存在"))
    }

    @Test fun searchHintsDedupeAndParse() {
        val hints = SearchLogic.dedupeHints(listOf(
            SearchHint("流浪地球", "Movie", 2019),
            SearchHint("流浪地球", "Series"),
            SearchHint("流浪", "Movie"),
            SearchHint("", "Movie"),
        ), query = "流浪")
        // 与输入相同的去掉、同名只留一个、空名去掉
        assertEquals(listOf("流浪地球"), hints.map { it.name })

        val parsed = EmbyApi.Parser.parseSearchHints(
            """{"SearchHints":[{"ItemId":"m1","Name":"流浪地球","Type":"Movie","ProductionYear":2019},{"Name":""},{"Id":"p1","Name":"吴京","Type":"Person"}]}""")
        assertEquals(2, parsed.size)
        assertEquals("m1", parsed[0].itemId)
        assertEquals(2019, parsed[0].productionYear)
        assertEquals("Person", parsed[1].type)
        assertTrue(EmbyApi.Parser.parseSearchHints("not json").isEmpty())
        assertTrue(EmbyApi.Parser.parseSearchHints(null).isEmpty())
    }

    @Test fun searchPeopleParseImageTagsAndType() {
        val people = EmbyApi.Parser.parsePersons(
            """{"Items":[{"Id":"p1","Name":"吴京","Type":"Person","ImageTags":{"Primary":"tag1"}},{"Id":"","Name":"无名"},{"Name":"无id"}]}""")
        assertEquals(1, people.size)
        assertEquals("吴京", people[0].name)
        assertEquals("tag1", people[0].primaryImageTag)
        // Type=Person 不是职务，不显示
        assertEquals(null, people[0].type)
        assertEquals(null, people[0].roleLabel)
        assertTrue(EmbyApi.Parser.parsePersons(null).isEmpty())
    }

    @Test fun libraryCoverTagsAndTypeLabel() {
        val libs = EmbyApi.Parser.parseLibraries(
            """{"Items":[{"Id":"lib1","Name":"电影","CollectionType":"movies","ImageTags":{"Primary":"ptag"},"BackdropImageTags":["btag"]},{"Id":"lib2","Name":"电视剧","CollectionType":"tvshows"}]}""")
        assertEquals(2, libs.size)
        assertEquals("ptag", libs[0].primaryImageTag)
        assertEquals("btag", libs[0].backdropImageTag)
        assertTrue(libs[0].hasCover)
        // 服务器没设封面的库：tag 为空，界面走文字占位
        assertEquals(null, libs[1].primaryImageTag)
        assertFalse(libs[1].hasCover)
        assertEquals("电影", HomeLogic.libraryTypeLabel("movies"))
        assertEquals("电视剧", HomeLogic.libraryTypeLabel("tvshows"))
        assertEquals(null, HomeLogic.libraryTypeLabel("mixed"))
        assertEquals(null, HomeLogic.libraryTypeLabel(null))
    }

    @Test fun jellyfinDetectAndPublicInfoParse() {
        assertEquals(ServerKind.JELLYFIN, ServerKind.detect("Jellyfin Server"))
        assertEquals(ServerKind.EMBY, ServerKind.detect("Emby Server"))
        assertEquals(ServerKind.EMBY, ServerKind.detect(null))
        assertEquals(ServerKind.EMBY, ServerKind.detect(""))
        assertEquals(ServerKind.JELLYFIN, ServerKind.fromStorage("JELLYFIN"))
        assertEquals(ServerKind.EMBY, ServerKind.fromStorage("unknown"))
        assertEquals(ServerKind.EMBY, ServerKind.fromStorage(null))

        val jellyfin = EmbyApi.Parser.parsePublicInfo(
            """{"ServerName":"家里影院","Version":"10.9.11","ProductName":"Jellyfin Server"}""")
        assertEquals(ServerKind.JELLYFIN, jellyfin.kind)
        assertEquals("家里影院", jellyfin.serverName)
        assertEquals("10.9.11", jellyfin.version)
        val emby = EmbyApi.Parser.parsePublicInfo(
            """{"ServerName":"NAS","Version":"4.8.10.0"}""")
        assertEquals(ServerKind.EMBY, emby.kind)
        // 坏数据不抛错，按 Emby 处理
        assertEquals(ServerKind.EMBY,
            EmbyApi.Parser.parsePublicInfo("not json").kind)
        assertEquals(ServerKind.EMBY, EmbyApi.Parser.parsePublicInfo(null).kind)
    }

    @Test fun jellyfinAuthHeaderAndStreamUrl() {
        val withToken = EmbyApi.authHeaderValue(
            "LumePlayer", "Android", "dev1", "0.2.5", "tok123")
        assertTrue(withToken.startsWith("MediaBrowser "))
        assertTrue(withToken.contains("Client=\"LumePlayer\""))
        assertTrue(withToken.contains("Token=\"tok123\""))
        val noToken = EmbyApi.authHeaderValue(
            "LumePlayer", "Android", "dev1", "0.2.5", null)
        assertFalse(noToken.contains("Token="))

        fun session(kind: ServerKind) = ServerSession(
            "http://192.168.1.10:8096", "u1", "wei", "tok123",
            serverName = "家里影院", kind = kind)
        val jellyfinUrl = EmbyApi(session(ServerKind.JELLYFIN))
            .directStreamUrl("item1", "src1")
        assertTrue(jellyfinUrl.contains("api_key=tok123"))
        assertTrue(jellyfinUrl.contains("ApiKey=tok123"))
        val embyUrl = EmbyApi(session(ServerKind.EMBY))
            .directStreamUrl("item1", "src1")
        assertTrue(embyUrl.contains("api_key=tok123"))
        assertFalse(embyUrl.contains("ApiKey="))
        // 设置页文案：有名字带名字，旧版 GUID 不上屏
        assertEquals("Jellyfin · 家里影院",
            session(ServerKind.JELLYFIN).serverLabel)
        assertEquals("Emby", session(ServerKind.EMBY)
            .copy(serverName = "0123456789abcdef0123456789abcdef")
            .serverLabel)
    }

    @Test fun searchContainsAndFuzzyScoring() {
        // wei 的验收用例：搜「虫子」能找到「爆笑虫子」（包含匹配）
        val contains = SearchMatchLogic.score("爆笑虫子", "虫子")!!
        assertTrue(contains >= 80)
        // 精确 > 开头 > 包含
        val exact = SearchMatchLogic.score("爆笑虫子", "爆笑虫子")!!
        val prefix = SearchMatchLogic.score("爆笑虫子", "爆笑")!!
        assertTrue(exact > prefix && prefix > contains)
        // 少字/子序列：爆虫、爆子 都能模糊命中，但分低于包含
        val subseq = SearchMatchLogic.score("爆笑虫子", "爆虫")
        assertTrue(subseq != null && subseq < contains)
        assertTrue(SearchMatchLogic.score("爆笑虫子", "爆子") != null)
        // 拆字全含（顺序不同）也能命中，分最低
        assertTrue(SearchMatchLogic.score("爆笑虫子", "子虫") != null)
        // 完全不相关不命中
        assertEquals(null, SearchMatchLogic.score("爆笑虫子", "三体"))
        assertEquals(null, SearchMatchLogic.score("爆笑虫子", "  "))
    }

    @Test fun searchPinyinAndLatinTolerance() {
        // 拼音首字母与全拼
        assertEquals("bxcz", SearchMatchLogic.pinyinInitials("爆笑虫子"))
        assertEquals("baoxiaochongzi", SearchMatchLogic.fullPinyin("爆笑虫子"))
        assertTrue(SearchMatchLogic.score("爆笑虫子", "bxcz") != null)
        assertTrue(SearchMatchLogic.score("爆笑虫子", "baoxiao") != null)
        assertTrue(SearchMatchLogic.score("爆笑虫子", "chongzi") != null)
        // 拼音分低于中文包含分，不淹没精确结果
        assertTrue(SearchMatchLogic.score("爆笑虫子", "bxcz")!! <
            SearchMatchLogic.score("爆笑虫子", "虫子")!!)
        // 英文大小写/空格/标点容错
        assertTrue(SearchMatchLogic.score("The Matrix", "thematrix") != null)
        assertTrue(SearchMatchLogic.score("蜘蛛侠：英雄归来", "蜘蛛侠 英雄") != null)
        assertTrue(SearchMatchLogic.score("Spider-Man", "spiderman") != null)
    }

    @Test fun searchMergeDedupeAndRanking() {
        fun item(id: String, name: String) =
            MediaItem(id = id, name = name, type = "Series")
        val merged = SearchMatchLogic.mergeResults(
            serverItems = listOf(item("s1", "虫子大作战"), item("s2", "无关标题")),
            localPool = listOf(
                item("l1", "爆笑虫子"), item("s1", "虫子大作战"),
                item("l2", "完全无关"), item("l3", "爆虫历险记"),
            ),
            query = "虫子",
        )
        // 开头命中最前，其次包含；服务器无关标题保底保留；本地无关不进；去重
        assertEquals(listOf("s1", "l1", "s2"), merged.map { it.id })
        // 人物合并：搜「京」本地池补出「吴京」
        val people = SearchMatchLogic.mergePeople(
            serverPeople = emptyList(),
            localPool = listOf(Person("p1", "吴京"), Person("p2", "成龙")),
            query = "京",
        )
        assertEquals(listOf("p1"), people.map { it.id })
    }

    @Test fun gestureClassifyDirection() {
        val w = 1000f; val th = 40f
        // 横滑 seek（左右半屏都一样）
        assertEquals(GestureKind.Seek,
            PlayerGestureLogic.classify(200f, 30f, 200f, w, th))
        assertEquals(GestureKind.Seek,
            PlayerGestureLogic.classify(-200f, -30f, 800f, w, th))
        // 左半屏上下滑亮度、右半屏音量
        assertEquals(GestureKind.Brightness,
            PlayerGestureLogic.classify(20f, -200f, 200f, w, th))
        assertEquals(GestureKind.Volume,
            PlayerGestureLogic.classify(-20f, 200f, 800f, w, th))
        // 位移太小或斜滑方向不占优：不定性
        assertEquals(GestureKind.None,
            PlayerGestureLogic.classify(10f, 10f, 200f, w, th))
        assertEquals(GestureKind.None,
            PlayerGestureLogic.classify(100f, 100f, 200f, w, th))
    }

    @Test fun gestureSeekTarget() {
        // 长片整屏滑动约 2 分钟，半屏 1 分钟
        assertEquals(160_000L, PlayerGestureLogic.seekTargetMs(
            100_000, 500f, 1000f, 3_600_000))
        assertEquals(40_000L, PlayerGestureLogic.seekTargetMs(
            100_000, -500f, 1000f, 3_600_000))
        // 夹在片头/片尾内
        assertEquals(0L, PlayerGestureLogic.seekTargetMs(
            10_000, -1000f, 1000f, 3_600_000))
        assertEquals(3_600_000L, PlayerGestureLogic.seekTargetMs(
            3_590_000, 1000f, 1000f, 3_600_000))
        // 短片整屏封顶为片长一半，不一滑到尾
        assertEquals(45_000L, PlayerGestureLogic.seekTargetMs(
            0, 1000f, 1000f, 90_000))
        // 片长未知不乱跳
        assertEquals(5_000L, PlayerGestureLogic.seekTargetMs(5_000, 500f, 1000f, 0))
    }

    @Test fun gestureSeekVelocitySensitive() {
        val twoHours = 7_200_000L
        // 慢滑精细：2 小时长片整屏慢滑 90 秒，1/20 屏约 4.5 秒
        assertEquals(90_000L, PlayerGestureLogic.seekDeltaMs(
            1000f, 1000f, twoHours, velocityPxPerSec = 100f))
        assertEquals(4_500L, PlayerGestureLogic.seekDeltaMs(
            50f, 1000f, twoHours, velocityPxPerSec = 100f))
        // 快滑大跨度：2.5 屏/秒增益 8，整屏一甩 12 分钟
        assertEquals(720_000L, PlayerGestureLogic.seekDeltaMs(
            1000f, 1000f, twoHours, velocityPxPerSec = 2500f))
        // 中速增益介于两者之间且单调
        val mid = PlayerGestureLogic.seekDeltaMs(
            1000f, 1000f, twoHours, velocityPxPerSec = 1000f)
        assertTrue(mid in 90_001L until 720_000L)
        // 短片灵敏度按片长缩放：10 分钟片整屏慢滑 20 秒
        assertEquals(20_000L, PlayerGestureLogic.seekDeltaMs(
            1000f, 1000f, 600_000, velocityPxPerSec = 100f))
        // 方向与无效输入
        assertEquals(-90_000L, PlayerGestureLogic.seekDeltaMs(
            -1000f, 1000f, twoHours, velocityPxPerSec = -100f))
        assertEquals(0L, PlayerGestureLogic.seekDeltaMs(
            100f, 1000f, 0, velocityPxPerSec = 100f))
    }

    @Test fun seedColorPaletteAndThemeMigration() {
        // 种子色派生：暗色背景深、亮色背景浅，强调色色相跟随种子
        fun lum(argb: Int) = ((argb shr 16) and 0xFF) +
            ((argb shr 8) and 0xFF) + (argb and 0xFF)
        val dark = SeedColorLogic.paletteArgb(0xFFF472B6.toInt(), true)
        val light = SeedColorLogic.paletteArgb(0xFFF472B6.toInt(), false)
        assertTrue(lum(dark[0]) < 150)
        assertTrue(lum(light[0]) > 600)
        assertTrue(lum(dark[4]) > 600)
        assertTrue(lum(light[4]) < 250)
        // 自定义色相往返
        val seed = SeedColorLogic.seedFromHue(120f)
        assertEquals(120f, SeedColorLogic.hueOf(seed), 2f)
        assertTrue(SeedColorLogic.PRESETS.size >= 6)
        // 旧主题值迁移
        assertEquals(ThemeMode.System, ThemeMode.fromStorage("Dynamic"))
        assertEquals(ThemeMode.Dark, ThemeMode.fromStorage("Brand"))
        assertEquals(ThemeMode.Light, ThemeMode.fromStorage("Light"))
        assertEquals(ThemeMode.System, ThemeMode.fromStorage(null))
    }

    @Test fun gestureBrightnessVolumeFraction() {
        // 上滑增大、下滑减小，夹在 0..1
        assertEquals(0.75f, PlayerGestureLogic.adjustedFraction(0.5f, -250f, 1000f), 0.001f)
        assertEquals(0.25f, PlayerGestureLogic.adjustedFraction(0.5f, 250f, 1000f), 0.001f)
        assertEquals(1f, PlayerGestureLogic.adjustedFraction(0.9f, -500f, 1000f), 0.001f)
        assertEquals(0f, PlayerGestureLogic.adjustedFraction(0.1f, 500f, 1000f), 0.001f)
    }

    @Test fun playbackSpeedStepsAndMemoryNormalize() {
        // 档位齐全：0.5 到 3，含 0.75/1.75/2.5
        assertEquals(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f),
            PlayerGestureLogic.SPEEDS)
        assertEquals(1.25f, PlayerGestureLogic.nextSpeed(1f))
        assertEquals(0.5f, PlayerGestureLogic.nextSpeed(3f))
        // 记忆值归一到最近档，脏数据不崩
        assertEquals(1.5f, PlayerGestureLogic.normalizeSpeed(1.4f))
        assertEquals(3f, PlayerGestureLogic.normalizeSpeed(99f))
        assertEquals(0.5f, PlayerGestureLogic.normalizeSpeed(0f))
        assertEquals("1x", PlayerGestureLogic.formatSpeed(1f))
        assertEquals("1.25x", PlayerGestureLogic.formatSpeed(1.25f))
        assertEquals("0.5x", PlayerGestureLogic.formatSpeed(0.5f))
    }

    @Test fun longPressSpeedSides() {
        // 左半屏慢放 0.5，右半屏用设置倍率
        assertEquals(0.5f, PlayerGestureLogic.longPressSpeed(100f, 1000f, 2f))
        assertEquals(2f, PlayerGestureLogic.longPressSpeed(900f, 1000f, 2f))
        assertEquals(2.5f, PlayerGestureLogic.longPressSpeed(900f, 1000f, 2.5f))
        // 设置倍率循环与归一
        assertEquals(2f, PlayerGestureLogic.nextLongPressSpeed(1.5f))
        assertEquals(1.5f, PlayerGestureLogic.nextLongPressSpeed(3f))
        assertEquals(2f, PlayerGestureLogic.normalizeLongPressSpeed(1.9f))
    }

    // ---- P1-5 跳过片头片尾 ----
    private fun ticks(sec: Long) = sec * 10_000_000L

    @Test fun skipFromServerSegmentsFirst() {
        val segs = SkipLogic.resolve(
            segments = listOf(
                MediaSegment("Intro", ticks(10), ticks(100)),
                MediaSegment("Outro", ticks(1300), ticks(1420)),
                MediaSegment("Recap", ticks(0), ticks(10)),
            ),
            chapters = listOf(Chapter("片头", 0, "IntroStart"),
                Chapter("正片", ticks(60), "IntroEnd")),
            durationMs = 1_420_000, isEpisode = true,
            seasonIntroSec = 90, globalIntroSec = 60)
        assertEquals(2, segs.size)
        assertEquals("intro", segs[0].kind)
        assertEquals(10_000L, segs[0].startMs)
        assertEquals(100_000L, segs[0].endMs)
        assertEquals("outro", segs[1].kind)
        assertEquals(1_420_000L, segs[1].endMs)
        assertEquals("跳过片头", SkipLogic.activeAt(segs, 50_000)?.label)
        assertEquals(null, SkipLogic.activeAt(segs, 99_500))
        assertEquals("跳过片尾", SkipLogic.activeAt(segs, 1_350_000)?.label)
    }

    @Test fun skipFromChapterMarkers() {
        val segs = SkipLogic.resolve(emptyList(), listOf(
            Chapter(null, ticks(5), "IntroStart"),
            Chapter(null, ticks(95), "IntroEnd"),
            Chapter(null, ticks(1400), "CreditsStart"),
        ), durationMs = 1_500_000, isEpisode = true)
        assertEquals(2, segs.size)
        assertEquals(5_000L, segs[0].startMs)
        assertEquals(95_000L, segs[0].endMs)
        assertEquals(1_400_000L, segs[1].startMs)
        assertEquals(1_500_000L, segs[1].endMs)
    }

    @Test fun skipFromChapterNames() {
        val segs = SkipLogic.resolve(emptyList(), listOf(
            Chapter("OP", 0), Chapter("A部分", ticks(90)),
            Chapter("B部分", ticks(700)), Chapter("ED", ticks(1380)),
        ), durationMs = 1_470_000, isEpisode = true)
        assertEquals(2, segs.size)
        assertEquals(90_000L, segs[0].endMs)
        assertEquals(1_380_000L, segs[1].startMs)
        // 名字误伤防护：后半段的「片头」不认、普通章节不认
        assertEquals("intro", SkipLogic.classifyChapterName("片头曲"))
        assertEquals("outro", SkipLogic.classifyChapterName("End Credits"))
        assertEquals(null, SkipLogic.classifyChapterName("第一章"))
        // Opening 在标题里仍判 intro，靠前半段位置防护兜底
        assertEquals("intro", SkipLogic.classifyChapterName("Opening Night"))
    }

    @Test fun skipManualSeasonBeatsGlobal() {
        val segs = SkipLogic.resolve(emptyList(), emptyList(),
            durationMs = 1_500_000, isEpisode = true,
            seasonIntroSec = 85, seasonOutroSec = 0,
            globalIntroSec = 60, globalOutroSec = 45)
        assertEquals(2, segs.size)
        assertEquals(85_000L, segs[0].endMs)
        assertEquals(1_455_000L, segs[1].startMs)
        // 电影不套手动秒数；全关时无时段
        assertTrue(SkipLogic.resolve(emptyList(), emptyList(), 1_500_000,
            isEpisode = false, globalIntroSec = 60).isEmpty())
        assertTrue(SkipLogic.resolve(emptyList(), emptyList(), 1_500_000,
            isEpisode = true).isEmpty())
        assertEquals(30, SkipLogic.nextSeconds(0))
        assertEquals(0, SkipLogic.nextSeconds(120))
        assertEquals("关", SkipLogic.formatSeconds(0))
    }

    @Test fun parseMediaSegmentsAndChapters() {
        val segs = EmbyApi.Parser.parseMediaSegments(
            """{"Items":[{"Type":"Intro","StartTicks":100000000,"EndTicks":900000000},
                        {"Type":"Outro","StartTicks":5,"EndTicks":5}]}""")
        assertEquals(1, segs.size)
        assertEquals("Intro", segs[0].type)
        val items = EmbyApi.Parser.parseItems(
            """{"Items":[{"Id":"e1","Name":"第1集","Type":"Episode",
              "Chapters":[{"Name":"片头","StartPositionTicks":0,"MarkerType":"IntroStart"},
                          {"Name":"正片","StartPositionTicks":900000000,"MarkerType":"IntroEnd"}]}]}""")
        assertEquals(2, items[0].chapters.size)
        assertEquals("IntroEnd", items[0].chapters[1].markerType)
    }

    @Test fun subtitleStyleLogic() {
        assertEquals(1, app.lumeplayer.data.SubtitleStyleLogic.nextIndex(0, 4))
        assertEquals(0, app.lumeplayer.data.SubtitleStyleLogic.nextIndex(3, 4))
        assertEquals("#FFFFFFFF",
            app.lumeplayer.data.SubtitleStyleLogic.mpvColor(0xFFFFFFFF.toInt()))
        assertEquals("#66000000",
            app.lumeplayer.data.SubtitleStyleLogic.mpvBackgroundColor(1))
        assertEquals(55, app.lumeplayer.data.SubtitleStyleLogic.mpvFontSize(1))
        assertEquals(10_000L,
            app.lumeplayer.data.SubtitleStyleLogic.clampDelayMs(99_000))
        assertEquals("+1.5 秒（晚出）",
            app.lumeplayer.data.SubtitleStyleLogic.formatDelay(1500))
        assertEquals("-2 秒（提前）",
            app.lumeplayer.data.SubtitleStyleLogic.formatDelay(-2000))
        val normalized = app.lumeplayer.data.SubtitleStyleLogic.normalize(
            app.lumeplayer.data.SubtitleStyle(99, -1, 1, 0))
        assertEquals(3, normalized.sizeIndex)
        assertEquals(0, normalized.colorIndex)
    }

    @Test fun externalSubtitleAndChoiceLogic() {
        assertEquals("srt",
            app.lumeplayer.data.ExternalSubtitleLogic.streamFormat("subrip"))
        assertEquals("ass",
            app.lumeplayer.data.ExternalSubtitleLogic.streamFormat("ASS"))
        assertEquals(null,
            app.lumeplayer.data.ExternalSubtitleLogic.streamFormat("pgssub"))
        assertEquals("vtt",
            app.lumeplayer.data.ExternalSubtitleLogic.localFormat("a.b.VTT"))
        val choice = app.lumeplayer.data.SubtitleChoice.ServerExternal("chi")
        assertEquals(choice, app.lumeplayer.data.SubtitleChoiceLogic.decode(
            app.lumeplayer.data.SubtitleChoiceLogic.encode(choice)))
        assertEquals(app.lumeplayer.data.SubtitleChoice.Off,
            app.lumeplayer.data.SubtitleChoiceLogic.decode("off"))
        assertEquals("series_s1_2",
            app.lumeplayer.data.SubtitleChoiceLogic.memoryKey("s1", 2, "e1"))
        assertEquals("item_m1",
            app.lumeplayer.data.SubtitleChoiceLogic.memoryKey(null, null, "m1"))
        val streams = listOf(
            app.lumeplayer.data.MediaStream(2, "Subtitle", codec = "srt",
                language = "eng", isExternal = true),
            app.lumeplayer.data.MediaStream(3, "Subtitle", codec = "ass",
                language = "chi", isExternal = true),
            app.lumeplayer.data.MediaStream(4, "Subtitle", codec = "srt",
                language = "chi", isExternal = false),
        )
        assertEquals(3, app.lumeplayer.data.SubtitleChoiceLogic
            .matchServerExternal(streams, "chi")?.index)
        assertEquals(2, app.lumeplayer.data.SubtitleChoiceLogic
            .matchServerExternal(streams, null)?.index)
        assertEquals(null, app.lumeplayer.data.SubtitleChoiceLogic
            .matchServerExternal(streams, "jpn"))
    }

    @Test fun subtitleParserSrtVttAss() {
        val srt = app.lumeplayer.data.SubtitleParser.parse(
            "1\n00:00:01,000 --> 00:00:03,500\n你好\n世界\n\n" +
            "2\n00:00:04,000 --> 00:00:05,000\n<i>第二句</i>\n", "srt")
        assertEquals(2, srt.size)
        assertEquals(1000L, srt[0].startMs)
        assertEquals("你好\n世界", srt[0].text)
        assertEquals("第二句",
            app.lumeplayer.data.SubtitleParser.textAt(srt, 4500))
        assertEquals(null, app.lumeplayer.data.SubtitleParser.textAt(srt, 9000))
        val vtt = app.lumeplayer.data.SubtitleParser.parse(
            "WEBVTT\n\n00:01.000 --> 00:02.000\nVTT句\n", "vtt")
        assertEquals(1, vtt.size)
        assertEquals(1000L, vtt[0].startMs)
        val ass = app.lumeplayer.data.SubtitleParser.parse(
            "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, " +
            "MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,," +
            "{\\pos(10,10)}你好,世界\\N第二行\n", "ass")
        assertEquals(1, ass.size)
        assertEquals(1500L, ass[0].startMs)
        assertEquals("你好,世界\n第二行", ass[0].text)
    }

    @Test fun onlineSubtitleLogic() {
        val json = """{"code":0,"data":[
          {"url":"https://x/a.srt","ext":"srt","name":"a.srt",
           "simple_name":"简体[SRT]a","duration":5400000,
           "languages":["简体"],"score":1},
          {"url":"https://x/b.sup","ext":"sup","name":"b.sup",
           "simple_name":"图形","duration":5400000,
           "languages":["简体"],"score":9},
          {"url":"https://x/c.ass","ext":"ass","name":"c.ass",
           "simple_name":"繁体[ASS]c","duration":3600000,
           "languages":["繁体"],"score":5}]} """
        val parsed = app.lumeplayer.data.OnlineSubtitleLogic.parseResponse(json)
        assertEquals(2, parsed.size)
        val ranked = app.lumeplayer.data.OnlineSubtitleLogic
            .rank(parsed, 5_400_000, null)
        assertEquals("a.srt", ranked[0].name)
        assertEquals(emptyList<app.lumeplayer.data.OnlineSubtitleResult>(),
            app.lumeplayer.data.OnlineSubtitleLogic.parseResponse("not json"))
        val ep = MediaItem(id = "e1", name = "第1集", type = "Episode",
            seriesName = "爆笑虫子", parentIndexNumber = 2, indexNumber = 3)
        assertEquals("爆笑虫子 S02E03",
            app.lumeplayer.data.OnlineSubtitleLogic.defaultKeyword(ep))
        val movie = MediaItem(id = "m1", name = "盗梦空间", type = "Movie",
            productionYear = 2010)
        assertEquals("盗梦空间 2010",
            app.lumeplayer.data.OnlineSubtitleLogic.defaultKeyword(movie))
        val choice = app.lumeplayer.data.SubtitleChoice.Online("简体")
        assertEquals(choice, app.lumeplayer.data.SubtitleChoiceLogic.decode(
            app.lumeplayer.data.SubtitleChoiceLogic.encode(choice)))
    }

    @Test fun seriesAudioAndSpeedPreferenceLogic() {
        val logic = app.lumeplayer.data.PlaybackPreferenceLogic
        assertEquals("series_s1", logic.seriesKey("s1"))
        assertEquals(null, logic.seriesKey(" "))
        val pref = app.lumeplayer.data.AudioTrackPreference(
            language = "jpn", codec = "eac3", channels = 6, ordinal = 1)
        assertEquals(pref, logic.decodeAudio(logic.encodeAudio(pref)))
        assertEquals(null, logic.decodeAudio("bad"))

        // 下一集轨道顺序变了：仍按语言+编码+声道找到日语 E-AC-3 5.1
        val candidates = listOf(
            app.lumeplayer.data.AudioTrackCandidate("chi", "aac", 2),
            app.lumeplayer.data.AudioTrackCandidate("ja", "aac", 2),
            app.lumeplayer.data.AudioTrackCandidate("jpn", "ec-3", 6),
        )
        assertEquals(2, logic.pickAudioIndex(pref, candidates))
        // 语言全部对不上时不强选，避免切到完全不同的语言
        assertEquals(-1, logic.pickAudioIndex(pref, listOf(
            app.lumeplayer.data.AudioTrackCandidate("eng", "eac3", 6))))
        // 无语言信息时靠编码+声道兜底
        assertEquals(1, logic.pickAudioIndex(
            app.lumeplayer.data.AudioTrackPreference(
                codec = "truehd", channels = 8, ordinal = 0),
            listOf(
                app.lumeplayer.data.AudioTrackCandidate(null, "aac", 2),
                app.lumeplayer.data.AudioTrackCandidate(null, "mlp", 8),
            )))
        assertEquals("zh", logic.canonicalLanguage("chi"))
        assertEquals("eac3", logic.canonicalCodec("EC-3"))
    }

    @Test fun playbackNegotiationTranscodingUrl() {
        val json = """{"PlaySessionId":"sess1","MediaSources":[
          {"Id":"src1","SupportsDirectPlay":true,
           "SupportsTranscoding":true,
           "TranscodingUrl":"/Videos/item1/master.m3u8?MediaSourceId=src1"},
          {"Id":"src2","SupportsDirectPlay":false,
           "SupportsTranscoding":true,
           "TranscodingUrl":"https://example.test/hls/master.m3u8"}]}"""
        val first = EmbyApi.Parser.parsePlaybackNegotiation(
            json, "src1", "http://192.168.1.10:8096/emby")!!
        assertEquals("sess1", first.playSessionId)
        assertEquals("src1", first.mediaSourceId)
        assertEquals(
            "http://192.168.1.10:8096/emby/Videos/item1/master.m3u8?MediaSourceId=src1",
            first.transcodingUrl)
        assertTrue(first.supportsTranscoding)
        val second = EmbyApi.Parser.parsePlaybackNegotiation(
            json, "src2", "http://192.168.1.10:8096")!!
        assertEquals("https://example.test/hls/master.m3u8",
            second.transcodingUrl)
        assertFalse(second.supportsDirectPlay)
        assertEquals(null, EmbyApi.Parser.parsePlaybackNegotiation(
            """{"MediaSources":[]}""", null, "http://x"))
    }

    private fun account(url: String, userId: String, user: String,
                        kind: ServerKind = ServerKind.EMBY,
                        name: String? = null) = SavedServer(
        ServerSession(url, userId, user, "tok-$userId", name, kind))

    @Test fun serverAccountsUpsertRemoveRename() {
        val a = account("http://192.168.1.10:8096/", "u1", "wei", name = "家里")
        var accounts = ServerAccountsLogic.upsert(emptyList(), a.session)
        // 同服同账号重复登录：更新 token 不新增，备注保留
        accounts = ServerAccountsLogic.rename(accounts, a.key, "客厅")
        val relogin = a.session.copy(accessToken = "tok-new")
        accounts = ServerAccountsLogic.upsert(accounts, relogin)
        assertEquals(1, accounts.size)
        assertEquals("tok-new", accounts[0].session.accessToken)
        assertEquals("客厅", accounts[0].displayName)
        assertEquals("客厅", accounts[0].title)
        // 同服另一账号 + 另一台 Jellyfin 并存
        val b = account("http://192.168.1.10:8096", "u2", "家人")
        val c = account("https://jelly.example.com", "u9", "wei",
            ServerKind.JELLYFIN)
        accounts = ServerAccountsLogic.upsert(accounts, b.session)
        accounts = ServerAccountsLogic.upsert(accounts, c.session)
        assertEquals(3, accounts.size)
        assertEquals("jelly.example.com", accounts[2].title)
        assertTrue(accounts[2].subtitle.contains("Jellyfin"))
        // 删除与当前回退
        val remaining = ServerAccountsLogic.remove(accounts, a.key)
        assertEquals(2, remaining.size)
        assertEquals(b.key,
            ServerAccountsLogic.pickCurrent(remaining, a.key)?.key)
        assertEquals(c.key,
            ServerAccountsLogic.pickCurrent(remaining, c.key)?.key)
    }

    @Test fun serverAccountsPendingPlaceholder() {
        // 扫码连不上先保存待连接占位：编解码不丢、副标题标未登录
        val pending = ServerSession("https://emby.example.com:5443", "",
            "wei", "")
        var accounts = ServerAccountsLogic.upsert(emptyList(), pending, "家里")
        assertEquals(1, accounts.size)
        assertTrue(ServerAccountsLogic.isPending(accounts[0].session))
        assertTrue(accounts[0].subtitle.contains("未登录"))
        val decoded = ServerAccountsLogic.decode(
            ServerAccountsLogic.encode(accounts))
        assertEquals(1, decoded.size)
        assertEquals("家里", decoded[0].displayName)
        // 之后登录成功：占位被替换，不出现两条同服务器
        val logged = ServerSession("https://emby.example.com:5443",
            "u1", "wei", "tok")
        accounts = ServerAccountsLogic.upsert(accounts, logged)
        assertEquals(1, accounts.size)
        assertEquals("tok", accounts[0].session.accessToken)
        // 再次扫码连不上：不覆盖已登录账号的 token
        accounts = ServerAccountsLogic.upsert(accounts, pending)
        assertEquals(1, accounts.size)
        assertEquals("tok", accounts[0].session.accessToken)
    }

    @Test fun serverAccountsEncodeDecodeAndLegacyMigration() {
        val a = account("http://a:8096", "u1", "wei", name = "A服")
        val b = account("http://b:8096", "u2", "家人", ServerKind.JELLYFIN)
        val decoded = ServerAccountsLogic.decode(
            ServerAccountsLogic.encode(listOf(a, b)))
        assertEquals(2, decoded.size)
        assertEquals(a.key, decoded[0].key)
        assertEquals("A服", decoded[0].session.serverName)
        assertEquals(ServerKind.JELLYFIN, decoded[1].session.kind)
        assertTrue(ServerAccountsLogic.decode("not json").isEmpty())
        assertTrue(ServerAccountsLogic.decode(null).isEmpty())
        // 旧单会话迁移：列表为空时旧会话成为唯一账号并设为当前
        val (migrated, key) = ServerAccountsLogic.migrateLegacy(
            emptyList(), null, a.session)
        assertEquals(1, migrated.size)
        assertEquals(a.key, key)
        // 已有列表时不重复加入旧会话
        val (kept, keptKey) = ServerAccountsLogic.migrateLegacy(
            listOf(b), b.key, a.session)
        assertEquals(1, kept.size)
        assertEquals(b.key, keptKey)
    }

    @Test fun aggregateSubsetSelection() {
        val a = account("http://a:8096", "u1", "wei")
        val b = account("http://b:8096", "u2", "家人")
        val c = account("http://c:8096", "u3", "朋友")
        var accounts = listOf(a, b, c)
        // 默认全部参与聚合
        assertEquals(3, ServerAccountsLogic.aggregateAccounts(accounts).size)
        // 只聚合其中两个：取消 c
        accounts = ServerAccountsLogic.setIncludeInAggregate(
            accounts, c.key, false)
        assertEquals(listOf(a.key, b.key),
            ServerAccountsLogic.aggregateAccounts(accounts).map { it.key })
        // 重新勾选恢复
        accounts = ServerAccountsLogic.setIncludeInAggregate(
            accounts, c.key, true)
        assertEquals(3, ServerAccountsLogic.aggregateAccounts(accounts).size)
        // 至少保留一个：只剩 a 时取消 a 不生效
        accounts = ServerAccountsLogic.setIncludeInAggregate(
            accounts, b.key, false)
        accounts = ServerAccountsLogic.setIncludeInAggregate(
            accounts, c.key, false)
        accounts = ServerAccountsLogic.setIncludeInAggregate(
            accounts, a.key, false)
        assertEquals(listOf(a.key),
            ServerAccountsLogic.aggregateAccounts(accounts).map { it.key })
        // 勾选状态编解码保留；旧版 JSON 无字段默认参与
        val decoded = ServerAccountsLogic.decode(
            ServerAccountsLogic.encode(accounts))
        assertEquals(listOf(true, false, false),
            decoded.map { it.includeInAggregate })
        val legacy = ServerAccountsLogic.decode(
            """[{"serverUrl":"http://a:8096","userId":"u1",""" +
            """"userName":"wei","accessToken":"tok"}]""")
        assertEquals(1, legacy.size)
        assertTrue(legacy[0].includeInAggregate)
        // 重复登录更新不丢勾选状态
        val relogin = ServerAccountsLogic.upsert(accounts,
            b.session.copy(accessToken = "tok-new"))
        assertFalse(relogin.first { it.key == b.key }.includeInAggregate)
    }

    @Test fun aggregateMergeInterleavesAndKeepsSameIdAcrossServers() {
        fun item(id: String, server: String) =
            MediaItem(id, "片$id-$server", "Movie", serverKey = server)
        val merged = AggregateLogic.mergeItems(listOf(
            listOf(item("1", "A"), item("2", "A"), item("3", "A")),
            listOf(item("1", "B"), item("4", "B")),
        ))
        // 交错合并；同 id 不同服务器都保留
        assertEquals(listOf("1-A", "1-B", "2-A", "4-B", "3-A"),
            merged.map { it.id + "-" + it.serverKey })
        // 同服务器重复去重
        assertEquals(1, AggregateLogic.mergeItems(listOf(
            listOf(item("1", "A"), item("1", "A")))).size)
        assertEquals(2, AggregateLogic.mergeItems(listOf(
            listOf(item("1", "A"), item("2", "A")),
            listOf(item("1", "B"))), limit = 2).size)
        // 搜索聚合：分组顺序不变，人物合并
        val results = AggregateLogic.mergeSearchResults(listOf(
            SearchResults(listOf(SearchGroup("Movie", "电影",
                listOf(item("1", "A")))),
                listOf(Person("p1", "演员甲", serverKey = "A"))),
            SearchResults(listOf(
                SearchGroup("Series", "电视剧", listOf(
                    MediaItem("2", "剧", "Series", serverKey = "B"))),
                SearchGroup("Movie", "电影", listOf(item("3", "B")))),
                listOf(Person("p1", "演员甲", serverKey = "B"))),
        ))
        assertEquals(listOf("Movie", "Series"),
            results.groups.map { it.key })
        assertEquals(2, results.groups[0].items.size)
        assertEquals(2, results.people.size)
        // 来源标识：单服务器不显示，多服务器显示备注/服务器名
        val a = account("http://a:8096", "u1", "wei", name = "A服")
        val b = account("http://b:8096", "u2", "wei")
        assertEquals(null, AggregateLogic.sourceLabel(a.key, listOf(a)))
        assertEquals("A服", AggregateLogic.sourceLabel(a.key, listOf(a, b)))
    }

    @Test fun castResumeSeekVolumeLogic() {
        // 续播：有进度续播，太靠前/接近片尾从头
        assertEquals(600_000L, CastLogic.resumePositionMs(600_000L * 10_000, 3_600_000L * 10_000))
        assertEquals(0L, CastLogic.resumePositionMs(2_000L * 10_000, 3_600_000L * 10_000))
        assertEquals(0L, CastLogic.resumePositionMs(3_590_000L * 10_000, 3_600_000L * 10_000))
        assertEquals(0L, CastLogic.resumePositionMs(0, null))
        // Seek 目标与进度解析互逆
        assertEquals("1:02:03", CastLogic.seekTarget(3_723_000))
        assertEquals("0:00:00", CastLogic.seekTarget(-5))
        assertEquals(3_723_000L, CastLogic.parseTimeMs("1:02:03"))
        assertEquals(0L, CastLogic.parseTimeMs("NOT_IMPLEMENTED"))
        // 音量钳制与上报节流
        assertEquals(100, CastLogic.clampVolume(150))
        assertEquals(0, CastLogic.clampVolume(-1))
        assertEquals(true, CastLogic.shouldReport(20_000, 5_000, 60_000))
        assertEquals(false, CastLogic.shouldReport(12_000, 5_000, 60_000))
        assertEquals(false, CastLogic.shouldReport(20_000, 5_000, 0))
    }

    @Test fun animationEnhancedDefaultLogic() {
        // 低内存盒子（2GB/4核）默认关，保滚动与焦点流畅
        assertEquals(false, AnimationLogic.defaultEnabled(2048, 4))
        assertEquals(false, AnimationLogic.defaultEnabled(3072, 8))
        // 4GB 但只有 4 核也算低性能
        assertEquals(false, AnimationLogic.defaultEnabled(4096, 4))
        // 高性能手机默认开
        assertEquals(true, AnimationLogic.defaultEnabled(12288, 8))
        assertEquals(true, AnimationLogic.defaultEnabled(6144, 6))
        // 取不到内存时只看核数
        assertEquals(false, AnimationLogic.defaultEnabled(0, 4))
        assertEquals(true, AnimationLogic.defaultEnabled(0, 8))
        // 手动选择优先于启发式
        assertEquals(true, AnimationLogic.resolve(true, 2048, 4))
        assertEquals(false, AnimationLogic.resolve(false, 12288, 8))
        assertEquals(false, AnimationLogic.resolve(null, 2048, 4))
    }

    @Test fun glassBlurResolveLogic() {
        // 真玻璃档 + 高性能 + Android 12+ + 动画增强开：模糊生效
        assertEquals(true, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, true, 34, 12288, 8))
        assertEquals(true, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, true, 31, 6144, 6))
        // 原始/轻量档不模糊
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.Original, true, 34, 12288, 8))
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.LightGlass, true, 34, 12288, 8))
        // 动画增强关自动降级轻量
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, false, 34, 12288, 8))
        // API<31（Android 11 及以下）降级轻量
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, true, 30, 12288, 8))
        // 低性能（≤3GB / ≤4GB 少核）降级，盒子保流畅
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, true, 34, 2048, 4))
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.TrueGlass, true, 34, 4096, 4))
        assertEquals(true, GlassLogic.isLowPerformance(3072, 8))
        assertEquals(false, GlassLogic.isLowPerformance(8192, 8))
        // 界面风格存储解析：没选过/坏值默认真玻璃（降级兜底）
        assertEquals(InterfaceStyle.Original,
            InterfaceStyle.fromStorage("Original"))
        assertEquals(InterfaceStyle.LightGlass,
            InterfaceStyle.fromStorage("LightGlass"))
        assertEquals(InterfaceStyle.TrueGlass,
            InterfaceStyle.fromStorage(null))
        assertEquals(InterfaceStyle.TrueGlass,
            InterfaceStyle.fromStorage("bogus"))
        assertEquals(InterfaceStyle.LiquidGlass,
            InterfaceStyle.fromStorage("LiquidGlass"))
        // 液态玻璃：高性能+API31+动画开才折射，低性能/盒子降级
        assertEquals(true, GlassLogic.resolveLiquidEnabled(
            InterfaceStyle.LiquidGlass, true, 34, 12288, 8))
        assertEquals(false, GlassLogic.resolveLiquidEnabled(
            InterfaceStyle.LiquidGlass, true, 34, 2048, 4))
        assertEquals(false, GlassLogic.resolveLiquidEnabled(
            InterfaceStyle.LiquidGlass, true, 30, 12288, 8))
        assertEquals(false, GlassLogic.resolveLiquidEnabled(
            InterfaceStyle.LiquidGlass, false, 34, 12288, 8))
        assertEquals(false, GlassLogic.resolveLiquidEnabled(
            InterfaceStyle.TrueGlass, true, 34, 12288, 8))
        // 液态档降级时模糊判定同样关（回退轻量）
        assertEquals(false, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.LiquidGlass, true, 34, 2048, 4))
        assertEquals(true, GlassLogic.resolveBlurEnabled(
            InterfaceStyle.LiquidGlass, true, 34, 12288, 8))
        // 染色混合与明暗判定
        assertEquals(0xFF000000.toInt(),
            GlassLogic.mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(),
            GlassLogic.mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 1f))
        assertEquals(0xFF7F7F7F.toInt(),
            GlassLogic.mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(true, GlassLogic.isDarkArgb(0xFF0B0E14.toInt()))
        assertEquals(false, GlassLogic.isDarkArgb(0xFFF2F5FA.toInt()))
    }

    @Test fun musicQueueLogic() {
        // 顺序播放/列表循环/关循环到队尾
        assertEquals(1, MusicLogic.nextIndex(3, 0, false, RepeatMode.Off) { 0 })
        assertEquals(null, MusicLogic.nextIndex(3, 2, false, RepeatMode.Off) { 0 })
        assertEquals(0, MusicLogic.nextIndex(3, 2, false, RepeatMode.All) { 0 })
        // 单曲循环回自己
        assertEquals(1, MusicLogic.nextIndex(3, 1, false, RepeatMode.One) { 0 })
        // 随机不抽到当前曲
        assertEquals(2, MusicLogic.nextIndex(3, 1, true, RepeatMode.All) { 1 })
        assertEquals(0, MusicLogic.nextIndex(3, 1, true, RepeatMode.All) { 0 })
        // 上一首队首绕回/停住
        assertEquals(2, MusicLogic.prevIndex(3, 0, RepeatMode.All))
        assertEquals(0, MusicLogic.prevIndex(3, 0, RepeatMode.Off))
        assertEquals(0, MusicLogic.prevIndex(3, 1, RepeatMode.Off))
        // 循环模式轮换
        assertEquals(RepeatMode.All, RepeatMode.Off.next())
        assertEquals(RepeatMode.One, RepeatMode.All.next())
        assertEquals(RepeatMode.Off, RepeatMode.One.next())
    }

    @Test fun musicTrackSortAndLabels() {
        fun track(id: String, disc: Int?, no: Int?) = MediaItem(
            id = id, name = id, type = "Audio",
            parentIndexNumber = disc, indexNumber = no,
            artists = listOf("歌手"), album = "专辑")
        val sorted = MusicLogic.sortTracks(listOf(
            track("b", 1, 2), track("a", 1, 1), track("c", 2, 1),
            track("d", null, null)))
        assertEquals(listOf("a", "b", "c", "d"), sorted.map { it.id })
        assertEquals("歌手 · 专辑", MusicLogic.trackSubtitle(sorted[0]))
        assertEquals("3:05", MusicLogic.formatDuration(185L * 10_000_000))
        assertEquals("1:02:03", MusicLogic.formatDuration(3723L * 10_000_000))
        assertEquals("--:--", MusicLogic.formatDuration(null))
        assertTrue(MusicLogic.isMusicLibrary("music"))
        assertFalse(MusicLogic.isMusicLibrary("movies"))
        assertEquals("MusicAlbum", MusicTab.Albums.itemType)
        // 重复条目去重保序（多音乐库/聚合重复返回会让 Lazy 列表
        // key 冲突崩溃）；不同服务器同 id 不算重复
        val dup = MusicLogic.dedupeItems(listOf(
            track("a", 1, 1).copy(serverKey = "s1"),
            track("a", 1, 1).copy(serverKey = "s1"),
            track("a", 1, 1).copy(serverKey = "s2"),
            track("b", 1, 2).copy(serverKey = "s1"),
        ))
        assertEquals(listOf("s1|a", "s2|a", "s1|b"),
            dup.map { it.serverKey + "|" + it.id })
    }

    @Test fun musicLyricsParseAndCurrentLine() {
        val lines = EmbyApi.Parser.parseLyrics(
            """{"Lyrics":[{"Text":"第一句","Start":0},
            {"Text":"第二句","Start":50000000},
            {"Text":"  ","Start":60000000},
            {"Text":"第三句","Start":100000000}]}""")
        assertEquals(3, lines.size)
        assertEquals(0, MusicLogic.currentLyricIndex(lines, 0))
        assertEquals(1, MusicLogic.currentLyricIndex(lines, 60_000_000))
        assertEquals(2, MusicLogic.currentLyricIndex(lines, 999_000_000))
        // 无时间轴纯文本不高亮
        assertEquals(-1, MusicLogic.currentLyricIndex(
            listOf(LyricLine(0, "a"), LyricLine(0, "b")), 100))
        // 音乐条目字段解析
        val item = EmbyApi.Parser.parseItems(
            """{"Items":[{"Id":"1","Name":"歌","Type":"Audio",
            "Album":"专辑","AlbumId":"a1","Artists":["歌手"],
            "AlbumArtist":"专辑歌手","IndexNumber":3,
            "ParentIndexNumber":1,"ChildCount":0}]}""").first()
        assertEquals("专辑", item.album)
        assertEquals("歌手", item.artistLabel)
        assertTrue(item.isAudio)
    }

    @Test fun endedLogicPeakFallbackAndTailTrigger() {
        // 播完后引擎位置归零、轮询冲掉最后已知位置：靠峰值判定播完，
        // 不误判提前结束（真机不连播根因之一）
        val finished = EndedLogic.decide(
            rawPosMs = 0, lastPosMs = 0, peakPosMs = 2_699_000,
            rawDurMs = 0, lastDurMs = 2_700_000)
        assertTrue(finished is EndedLogic.Decision.Finished)
        // 远未播完就结束（断流）：提前结束，不连播
        val early = EndedLogic.decide(
            rawPosMs = 60_000, lastPosMs = 60_000, peakPosMs = 60_000,
            rawDurMs = 2_700_000, lastDurMs = 2_700_000)
        assertTrue(early is EndedLogic.Decision.TooEarly)
        // 时长未知不当提前结束
        assertTrue(EndedLogic.decide(0, 0, 0, 0, 0)
            is EndedLogic.Decision.Finished)
        // 峰值只增不减，归零不冲掉
        assertEquals(100L, EndedLogic.updatedPeak(100, 0))
        assertEquals(200L, EndedLogic.updatedPeak(100, 200))
        // 集尾兜底：EOF 暂停（非用户暂停）进最后窗口要触发——
        // mpv keep-open 片尾正是这个状态，旧条件要求正在播放而漏触发
        assertTrue(EndedLogic.shouldTriggerTail(
            isEpisode = true, hasStartedPlaying = true,
            positionMs = 2_699_000, durationMs = 2_700_000,
            userPaused = false, alreadyEnded = false))
        // 用户手动暂停在片尾不抢播下一集
        assertFalse(EndedLogic.shouldTriggerTail(
            isEpisode = true, hasStartedPlaying = true,
            positionMs = 2_699_000, durationMs = 2_700_000,
            userPaused = true, alreadyEnded = false))
        // 未进窗口 / 电影 / 已处理过 / 还没真正开始播都不触发
        assertFalse(EndedLogic.shouldTriggerTail(true, true,
            2_600_000, 2_700_000, false, false))
        assertFalse(EndedLogic.shouldTriggerTail(false, true,
            2_699_000, 2_700_000, false, false))
        assertFalse(EndedLogic.shouldTriggerTail(true, true,
            2_699_000, 2_700_000, false, true))
        assertFalse(EndedLogic.shouldTriggerTail(true, false,
            2_699_000, 2_700_000, false, false))
        assertFalse(EndedLogic.shouldTriggerTail(true, true,
            0, 0, false, false))
    }

    @Test fun endedLogicStartGuardPreventsEpisodeSkipping() {
        val dur = 2_700_000L
        // 连跳场景：新集刚切过来（起播 2 秒、从头播），位置却被
        // 上一集片尾污染到最后窗口——集尾兜底不得触发
        assertFalse(EndedLogic.shouldTriggerTail(
            isEpisode = true, hasStartedPlaying = true,
            positionMs = dur - 500, durationMs = dur,
            userPaused = false, alreadyEnded = false,
            elapsedSinceLoadMs = 2_000, startPositionMs = 0))
        // 保护期过后位置仍在片尾：真实片尾照常触发，不漏连播
        assertTrue(EndedLogic.shouldTriggerTail(
            isEpisode = true, hasStartedPlaying = true,
            positionMs = dur - 500, durationMs = dur,
            userPaused = false, alreadyEnded = false,
            elapsedSinceLoadMs = EndedLogic.START_GUARD_MS,
            startPositionMs = 0))
        // 本集就是从片尾附近续播：保护期内也允许触发
        assertTrue(EndedLogic.shouldTriggerTail(
            isEpisode = true, hasStartedPlaying = true,
            positionMs = dur - 500, durationMs = dur,
            userPaused = false, alreadyEnded = false,
            elapsedSinceLoadMs = 2_000, startPositionMs = dur - 20_000))
        // 残留 EOF：起播保护期内峰值远未到片尾，结束信号拦截
        assertTrue(EndedLogic.isGuardedEnded(
            elapsedSinceLoadMs = 1_000, peakPosMs = 3_000,
            durationMs = dur))
        // 时长未知时保护期内也拦截（否则按播完处理会连跳）
        assertTrue(EndedLogic.isGuardedEnded(
            elapsedSinceLoadMs = 1_000, peakPosMs = 0, durationMs = 0))
        // 峰值已真实到片尾（拖到结尾/续播片尾）：不拦截
        assertFalse(EndedLogic.isGuardedEnded(
            elapsedSinceLoadMs = 1_000, peakPosMs = dur - 10_000,
            durationMs = dur))
        // 保护期过后正常播完：不拦截
        assertFalse(EndedLogic.isGuardedEnded(
            elapsedSinceLoadMs = EndedLogic.START_GUARD_MS,
            peakPosMs = dur, durationMs = dur))
        assertFalse(EndedLogic.isGuardedEnded(
            elapsedSinceLoadMs = 2_700_000, peakPosMs = 60_000,
            durationMs = dur))
    }

    @Test fun musicDedupeBlankIdAndLazyKeysUnique() {
        fun item(id: String, server: String = "s1") = MediaItem(
            id = id, name = id, type = "MusicArtist", serverKey = server)
        // 空 id 条目丢弃（点进去拉不到详情/拼不出地址，只会闪退）
        val deduped = MusicLogic.dedupeItems(listOf(
            item(""), item("a"), item("a"), item("a", "s2"), item(" ")))
        assertEquals(listOf("s1|a", "s2|a"),
            deduped.map { it.serverKey + "|" + it.id })
        // 重复条目进列表 key 也唯一（下标打头），不同种类不撞
        val dup = listOf(item("a"), item("a"), item("a"))
        val keys = dup.mapIndexed { i, it ->
            MusicLogic.lazyKey("track", i, it) }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(MusicLogic.lazyKey("track", 0, item("a")) !=
            MusicLogic.lazyKey("card", 0, item("a")))
        // 专辑行 key：行号+行内身份，换行内容 key 必变
        val row1 = MusicLogic.albumRowKey(0, listOf(item("a"), item("b")))
        val row2 = MusicLogic.albumRowKey(0, listOf(item("c"), item("b")))
        val row3 = MusicLogic.albumRowKey(1, listOf(item("a"), item("b")))
        assertTrue(row1 != row2 && row1 != row3)
    }

    @Test fun syncEndpointCustomBaseLogic() {
        // 地址由用户自设：补协议头、去末尾斜杠，局域网也可
        assertEquals("https://sync.example.com",
            SyncEndpointLogic.normalizeBase("sync.example.com/"))
        assertEquals("https://sync.example.com",
            SyncEndpointLogic.normalizeBase(" https://sync.example.com "))
        assertEquals("http://192.168.1.10:3000",
            SyncEndpointLogic.normalizeBase("http://192.168.1.10:3000/"))
        // 空/不合法不发请求
        assertEquals(null, SyncEndpointLogic.normalizeBase(null))
        assertEquals(null, SyncEndpointLogic.normalizeBase(""))
        assertEquals(null, SyncEndpointLogic.normalizeBase("没点"))
        assertEquals(null, SyncEndpointLogic.normalizeBase("ftp://x.example.com"))
        // 本机填写优先，没填用构建注入默认值
        assertEquals("https://a.example.com",
            SyncEndpointLogic.effectiveBase("https://a.example.com", "https://b.example.com"))
        assertEquals("https://b.example.com",
            SyncEndpointLogic.effectiveBase("", "https://b.example.com"))
        assertEquals(null, SyncEndpointLogic.effectiveBase(null, ""))
        // 网络层失败判定（错误文案不带具体域名）
        assertTrue(SyncEndpointLogic.isNetworkError(
            java.net.UnknownHostException("sync.example.com")))
        assertTrue(SyncEndpointLogic.isNetworkError(
            RuntimeException("wrap", java.io.IOException("io",
                java.net.SocketTimeoutException("timeout")))))
        assertFalse(SyncEndpointLogic.isNetworkError(
            IllegalStateException("编程错误")))
        val msg = SyncEndpointLogic.errorMessage(
            java.net.SocketTimeoutException("timeout"))
        assertTrue(msg.contains("连接超时"))
        assertTrue(msg.contains("同步服务地址"))
        assertEquals(15L, SyncEndpointLogic.TIMEOUT_SEC)
    }

    @Test fun quickMenuLogic() {
        fun item(type: String) = MediaItem(id = "1", name = "片", type = type)
        // 下载只给单条目，整剧不给（逐集长按下载）
        assertTrue(QuickMenuLogic.canDownload(item("Movie")))
        assertTrue(QuickMenuLogic.canDownload(item("Episode")))
        assertTrue(QuickMenuLogic.canDownload(item("Video")))
        assertFalse(QuickMenuLogic.canDownload(item("Series")))
        assertFalse(QuickMenuLogic.canDownload(item("Audio")))
        // 已看切换含整剧
        assertTrue(QuickMenuLogic.canTogglePlayed(item("Series")))
        assertTrue(QuickMenuLogic.canTogglePlayed(item("Movie")))
        assertFalse(QuickMenuLogic.canTogglePlayed(item("MusicAlbum")))
        assertEquals("收藏", QuickMenuLogic.favoriteActionLabel(false))
        assertEquals("取消收藏", QuickMenuLogic.favoriteActionLabel(true))
        assertEquals("标记已看", QuickMenuLogic.playedActionLabel(false))
        assertEquals("取消已看", QuickMenuLogic.playedActionLabel(true))
    }

    @Test fun watchlistLogic() {
        val movie = MediaItem(id = "m1", name = "电影\"甲\"\n乙|丙",
            type = "Movie", productionYear = 2024,
            primaryImageTag = "tag-m1", backdropImageTag = "bg-m1",
            primaryBlurHash = "blur", serverKey = "srvA")
        val series = MediaItem(id = "s1", name = "剧", type = "Series",
            serverKey = "srvB")
        val episode = MediaItem(id = "e1", name = "第1集",
            type = "Episode", seriesId = "s1", seriesName = "剧",
            parentIndexNumber = 1, indexNumber = 1, serverKey = "srvB")
        // 可加范围：影视给，音乐/人物不给；长按菜单文案与收藏区分
        assertTrue(WatchlistLogic.canAdd(movie))
        assertTrue(WatchlistLogic.canAdd(series))
        assertTrue(WatchlistLogic.canAdd(episode))
        assertFalse(WatchlistLogic.canAdd(
            movie.copy(type = "Audio")))
        assertFalse(WatchlistLogic.canAdd(movie.copy(id = "")))
        assertTrue(QuickMenuLogic.canToggleWatchlist(movie))
        assertEquals("加入想看", QuickMenuLogic.watchlistActionLabel(false))
        assertEquals("移出想看", QuickMenuLogic.watchlistActionLabel(true))
        // 条目没带 serverKey 时用连接账号键兜底（详情/长按菜单）
        val fallback = WatchlistLogic.entryFor(
            movie.copy(serverKey = ""), "srvA", addedAt = 10)!!
        assertEquals("srvA", fallback.serverKey)
        assertEquals(null, WatchlistLogic.entryFor(
            movie.copy(type = "MusicAlbum"), "srvA"))
        // 切换：加入→在清单，重复加入刷新快照移到最前，再切换移出
        var entries = emptyList<WatchlistEntry>()
        val (afterAdd, inAfterAdd) =
            WatchlistLogic.toggle(entries, movie, addedAt = 100)
        entries = afterAdd
        assertTrue(inAfterAdd)
        assertTrue(WatchlistLogic.contains(entries, movie))
        entries = WatchlistLogic.add(entries,
            WatchlistLogic.entryFor(series, addedAt = 200)!!)
        assertEquals(listOf("s1", "m1"), entries.map { it.itemId })
        entries = WatchlistLogic.add(entries,
            WatchlistLogic.entryFor(movie.copy(name = "新片名"),
                addedAt = 300)!!)
        assertEquals(listOf("m1", "s1"), entries.map { it.itemId })
        assertEquals("新片名", entries[0].name)
        val (afterRemove, inAfterRemove) =
            WatchlistLogic.toggle(entries, movie, addedAt = 400)
        assertFalse(inAfterRemove)
        assertEquals(listOf("s1"), afterRemove.map { it.itemId })
        // 同 id 不同服务器互不影响（聚合多服务器）
        val sameIdOther = movie.copy(serverKey = "srvB")
        val both = WatchlistLogic.add(afterAdd,
            WatchlistLogic.entryFor(sameIdOther, addedAt = 500)!!)
        assertEquals(2, both.size)
        assertEquals(listOf("srvB"),
            WatchlistLogic.remove(both, "srvA", "m1")
                .map { it.serverKey })
        // 编解码往返：特殊字符片名、海报 tag、单集季集信息不丢
        val decoded = WatchlistLogic.decode(WatchlistLogic.encode(
            listOf(WatchlistLogic.entryFor(movie, addedAt = 100)!!,
                WatchlistLogic.entryFor(episode, addedAt = 200)!!)))
        assertEquals(listOf("e1", "m1"), decoded.map { it.itemId })
        assertEquals(movie.name, decoded[1].name)
        assertEquals("tag-m1", decoded[1].primaryImageTag)
        assertEquals(2024, decoded[1].productionYear)
        assertEquals("剧", decoded[0].seriesName)
        assertEquals(1, decoded[0].indexNumber)
        // 解码容错：空/坏 JSON/坏条目/未知类型跳过，同条取新
        assertTrue(WatchlistLogic.decode(null).isEmpty())
        assertTrue(WatchlistLogic.decode("").isEmpty())
        assertTrue(WatchlistLogic.decode("不是JSON").isEmpty())
        assertTrue(WatchlistLogic.decode("{}").isEmpty())
        val tolerant = WatchlistLogic.decode(
            """[{"itemId":"x","type":"Audio","addedAt":1},""" +
            """{"type":"Movie","addedAt":2},""" +
            """{"serverKey":"srvA","itemId":"m1","name":"旧",""" +
            """"type":"Movie","addedAt":3},""" +
            """{"serverKey":"srvA","itemId":"m1","name":"新",""" +
            """"type":"Movie","addedAt":9}]""")
        assertEquals(listOf("新"), tolerant.map { it.name })
        // 同步合并：并集、同条取新快照、按最近加入倒序
        val merged = WatchlistLogic.merge(
            listOf(WatchlistLogic.entryFor(movie, addedAt = 100)!!),
            listOf(WatchlistLogic.entryFor(
                    movie.copy(name = "云端新名"), addedAt = 300)!!,
                WatchlistLogic.entryFor(series, addedAt = 200)!!))
        assertEquals(listOf("m1", "s1"), merged.map { it.itemId })
        assertEquals("云端新名", merged[0].name)
        // 上限：超了丢最旧
        val many = (1..WatchlistLogic.MAX_ENTRIES + 5).map {
            WatchlistEntry(serverKey = "srvA", itemId = "m$it",
                name = "片$it", type = "Movie", addedAt = it.toLong())
        }
        val capped = WatchlistLogic.sorted(many)
        assertEquals(WatchlistLogic.MAX_ENTRIES, capped.size)
        assertEquals("m${WatchlistLogic.MAX_ENTRIES + 5}",
            capped.first().itemId)
    }

    @Test fun watchlistHomeAndSyncCompat() {
        fun item(id: String, serverKey: String) =
            MediaItem(id = id, name = id, type = "Movie",
                serverKey = serverKey)
        val entries = listOf(
            WatchlistEntry("srvA", "a1", "甲", "Movie", addedAt = 300),
            WatchlistEntry("srvB", "b1", "乙", "Movie", addedAt = 200),
            WatchlistEntry("", "old1", "旧条目", "Movie", addedAt = 100),
        )
        // 聚合：可见服务器混排、最近加入在前，空 serverKey 归当前
        val aggregated = WatchlistLogic.visibleItems(
            entries, setOf("srvA", "srvB"), "srvA")
        assertEquals(listOf("a1", "b1", "old1"),
            aggregated.map { it.id })
        assertEquals("srvA", aggregated[2].serverKey)
        // 单服务器：只看当前一台（空 serverKey 旧条目归当前），
        // 其它服务器条目保留不删、切回去还在
        assertEquals(listOf("b1", "old1"), WatchlistLogic.visibleItems(
            entries, setOf("srvB"), "srvB").map { it.id })
        assertTrue(WatchlistLogic.visibleItems(
            entries, emptySet(), null).isEmpty())
        // 首页组装：想看行在收藏后、随机行排除已想看、空清单不显示
        val sections = HomeLogic.assemble(
            resume = emptyList(), nextUp = emptyList(),
            favorites = listOf(item("fav1", "srvA")),
            random = listOf(item("a1", "srvA"), item("x1", "srvA")),
            featured = emptyList(), libraryRows = emptyList(),
            globalLatest = listOf(item("g1", "srvA")),
            watchlist = listOf(item("a1", "srvA")))
        assertEquals(listOf("favorites", "watchlist", "random", "latest"),
            sections.map { it.key })
        assertEquals("想看清单", sections[1].title)
        assertEquals(listOf("x1"), sections[2].items.map { it.id })
        assertTrue(HomeLogic.assemble(
            emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList()).isEmpty())
        // 首页移出想看：只动想看行，空行消失，其它行不动
        val afterRemove = WatchlistLogic.removeFromSection(
            sections, item("a1", "srvA"))
        assertEquals(listOf("favorites", "random", "latest"),
            afterRemove.map { it.key })
        // 旧版板块配置没有 watchlist 键：插到收藏后并显示，可隐藏
        val oldConfig = HomeSectionConfigLogic.parse(
            "featured:1,libraries:1,resume:1,nextup:1," +
                "favorites:1,random:1,library:1")
        assertEquals(
            listOf("featured", "libraries", "resume", "nextup",
                "favorites", "watchlist", "collections", "random",
                "library"),
            oldConfig.map { it.first })
        assertTrue(HomeSectionConfigLogic.isVisible(
            oldConfig, "watchlist"))
        assertEquals("想看清单",
            HomeSectionConfigLogic.LABELS["watchlist"])
        val hidden = HomeSectionConfigLogic.toggle(oldConfig, "watchlist")
        assertEquals(listOf("favorites"),
            HomeSectionConfigLogic.orderSections(
                listOf(HomeSection("favorites", "收藏", emptyList()),
                    HomeSection("watchlist", "想看清单", emptyList())),
                hidden).map { it.key })
        // settings 合并：想看走条目并集，其它键仍本机优先；
        // 旧版 settings（无清单键）合并后保留本机清单
        fun settingsJson(watchlist: List<WatchlistEntry>?,
                         theme: String): String {
            val obj = org.json.JSONObject()
            obj.put("theme_mode", org.json.JSONObject()
                .put("t", "s").put("v", theme))
            if (watchlist != null) {
                obj.put("watchlist_entries", org.json.JSONObject()
                    .put("t", "s")
                    .put("v", WatchlistLogic.encode(watchlist)))
            }
            return obj.toString()
        }
        val local = settingsJson(listOf(
            WatchlistEntry("srvA", "a1", "甲", "Movie", addedAt = 100)),
            "Dark")
        val remote = settingsJson(listOf(
            WatchlistEntry("srvB", "b1", "乙", "Movie", addedAt = 200)),
            "Light")
        val mergedJson = org.json.JSONObject(
            PlayerSettings.mergeJson(local, remote))
        assertEquals("Dark", mergedJson.getJSONObject("theme_mode")
            .getString("v"))
        assertEquals(listOf("b1", "a1"), WatchlistLogic.decode(
            mergedJson.getJSONObject("watchlist_entries")
                .getString("v")).map { it.itemId })
        val mergedOld = org.json.JSONObject(PlayerSettings.mergeJson(
            local, settingsJson(null, "Light")))
        assertEquals(listOf("a1"), WatchlistLogic.decode(
            mergedOld.getJSONObject("watchlist_entries")
                .getString("v")).map { it.itemId })
        val mergedFromOldLocal = org.json.JSONObject(
            PlayerSettings.mergeJson(settingsJson(null, "Dark"), remote))
        assertEquals(listOf("b1"), WatchlistLogic.decode(
            mergedFromOldLocal.getJSONObject("watchlist_entries")
                .getString("v")).map { it.itemId })
    }

    @Test fun homeSectionConfigLogic() {
        // 默认：全部显示、默认顺序
        val def = HomeSectionConfigLogic.parse(null)
        assertEquals(HomeSectionConfigLogic.DEFAULT_KEYS,
            def.map { it.first })
        assertTrue(def.all { it.second })
        // 解析容错：未知键丢弃、缺失补末尾、0=隐藏
        val parsed = HomeSectionConfigLogic.parse(
            "resume:0,unknown:1,featured:1")
        assertEquals("resume", parsed[0].first)
        assertFalse(parsed[0].second)
        assertEquals("featured", parsed[1].first)
        assertEquals(HomeSectionConfigLogic.DEFAULT_KEYS.size, parsed.size)
        // 编码往返
        assertEquals(parsed, HomeSectionConfigLogic.parse(
            HomeSectionConfigLogic.encode(parsed)))
        // 显隐切换与移动（含越界不动）
        val toggled = HomeSectionConfigLogic.toggle(def, "random")
        assertFalse(HomeSectionConfigLogic.isVisible(toggled, "random"))
        assertTrue(HomeSectionConfigLogic.isVisible(toggled, "resume"))
        val moved = HomeSectionConfigLogic.move(def, "resume", -1)
        assertEquals("resume", moved[1].first)
        assertEquals(def, HomeSectionConfigLogic.move(def, "featured", -1))
        assertEquals(def, HomeSectionConfigLogic.move(def, "library", 1))
        // 板块归组与排序：library 行与 latest 同组，隐藏组不出现
        assertEquals("library",
            HomeSectionConfigLogic.groupKey("library:abc"))
        assertEquals("library", HomeSectionConfigLogic.groupKey("latest"))
        fun section(key: String) = HomeSection(key, key, emptyList())
        val sections = listOf(section("resume"), section("library:a"),
            section("favorites"), section("library:b"))
        val config = HomeSectionConfigLogic.parse(
            "favorites:1,library:1,resume:0")
        assertEquals(listOf("favorites", "library:a", "library:b"),
            HomeSectionConfigLogic.orderSections(sections, config)
                .map { it.key })
    }

    @Test fun historyLogic() {
        fun ep(id: String, series: String, date: String?,
               played: Boolean = true, season: Int = 1, index: Int = 1) =
            MediaItem(id = id, name = "第${index}集", type = "Episode",
                seriesId = series, seriesName = "剧$series",
                parentIndexNumber = season, indexNumber = index,
                played = played, lastPlayedDate = date)
        val movie = MediaItem(id = "m1", name = "电影", type = "Movie",
            played = true, productionYear = 2024,
            lastPlayedDate = "2026-12-30T20:00:00Z")
        val unwatched = MediaItem(id = "m2", name = "没看", type = "Movie")
        val entries = HistoryLogic.group(listOf(
            ep("e1", "s1", "2026-12-28T10:00:00Z", index = 1),
            ep("e2", "s1", "2026-12-31T09:00:00Z", index = 2),
            ep("e3", "s2", "2026-12-20T10:00:00Z"),
            movie, unwatched), today = "2026-12-31")
        // 按剧聚合：s1 两集合并，未看条目不进记录，按最近倒序
        assertEquals(3, entries.size)
        assertEquals("剧s1", entries[0].title)
        assertEquals(2, entries[0].episodeCount)
        assertEquals("e2", entries[0].representative.id)
        assertEquals("今天", entries[0].dateLabel)
        assertEquals("电影", entries[1].title)
        assertEquals("昨天", entries[1].dateLabel)
        assertEquals("更早", entries[2].dateLabel)
        assertTrue(HistoryLogic.subtitle(entries[0]).contains("看过 2 集"))
        assertTrue(HistoryLogic.subtitle(entries[0]).contains("最近 S1E2"))
        assertTrue(HistoryLogic.subtitle(entries[1]).contains("已看完"))
        // 日期差：跨月/跨年/闰年
        assertEquals(1, HistoryLogic.daysBetween("2026-12-31", "2027-01-01"))
        assertEquals(2, HistoryLogic.daysBetween("2024-02-28", "2024-03-01"))
        assertEquals(1, HistoryLogic.daysBetween("2026-02-28", "2026-03-01"))
        assertEquals(null, HistoryLogic.daysBetween("bad", "2026-01-01"))
        assertEquals("本周",
            HistoryLogic.dateLabel("2026-12-25T00:00:00Z", "2026-12-31"))
        assertEquals("更早", HistoryLogic.dateLabel(null, "2026-12-31"))
    }

    @Test fun dominantColorLogic() {
        fun argb(r: Int, g: Int, b: Int) =
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        // 大面积蓝色 + 少量红色 + 灰黑白噪点：主导色应偏蓝
        val pixels = IntArray(1000) { i ->
            when {
                i < 600 -> argb(30, 80, 200)
                i < 700 -> argb(220, 40, 40)
                i < 800 -> argb(128, 128, 128)
                i < 900 -> argb(5, 5, 5)
                else -> argb(250, 250, 250)
            }
        }
        val dominant = DominantColorLogic.fromPixels(pixels)!!
        val r = (dominant shr 16) and 0xFF
        val b = dominant and 0xFF
        assertTrue("主导色应偏蓝 r=$r b=$b", b > r + 50)
        // 全灰/空图取不到色
        assertEquals(null, DominantColorLogic.fromPixels(
            IntArray(100) { argb(120, 120, 120) }))
        assertEquals(null, DominantColorLogic.fromPixels(IntArray(0)))
        // 氛围调整：暗色压暗、亮色提亮，色相保留（蓝仍占优）
        val darkAmb = DominantColorLogic.ambienceArgb(dominant, dark = true)
        val lightAmb = DominantColorLogic.ambienceArgb(dominant, dark = false)
        fun lightness(c: Int): Float {
            val rr = ((c shr 16) and 0xFF) / 255f
            val gg = ((c shr 8) and 0xFF) / 255f
            val bb = (c and 0xFF) / 255f
            return (maxOf(rr, gg, bb) + minOf(rr, gg, bb)) / 2f
        }
        assertTrue(lightness(darkAmb) < 0.35f)
        assertTrue(lightness(lightAmb) > 0.7f)
        assertTrue((darkAmb and 0xFF) > ((darkAmb shr 16) and 0xFF))
    }

    @Test fun chapterLogic() {
        fun chapter(name: String?, startSec: Long) = Chapter(
            name = name, startTicks = startSec * 10_000_000)
        val raw = listOf(
            chapter("正片", 120), chapter(null, 0),
            chapter("片头", 0), chapter("高潮", 3600),
            chapter("负数", -5))
        val display = ChapterLogic.displayChapters(raw)
        // 排序 + 同起点去重（保第一个）+ 负数丢弃
        assertEquals(listOf(null, "正片", "高潮"),
            display.map { it.name })
        assertEquals("章节 1", ChapterLogic.chapterLabel(display[0], 0))
        assertEquals("正片", ChapterLogic.chapterLabel(display[1], 1))
        assertEquals(120_000L, ChapterLogic.chapterStartMs(display[1]))
        // 当前章节判定
        assertEquals(-1, ChapterLogic.currentIndex(
            listOf(chapter("a", 60)), 30_000))
        assertEquals(0, ChapterLogic.currentIndex(display, 0))
        assertEquals(1, ChapterLogic.currentIndex(display, 600_000))
        assertEquals(2, ChapterLogic.currentIndex(display, 7_200_000))
    }

    @Test fun configSyncCryptoRoundTrip() {
        val mk = SyncCrypto.randomBytes(32)
        val recovery = SyncCrypto.randomBytes(32)
        val salt = SyncCrypto.randomBytes(16)
        // 恢复密钥 Base32 往返（容忍小写/无连字符）
        val text = SyncCrypto.recoveryKeyToText(recovery)
        assertTrue(SyncCrypto.recoveryKeyFromText(text)!!.contentEquals(recovery))
        assertTrue(SyncCrypto.recoveryKeyFromText(
            text.replace("-", "").lowercase())!!.contentEquals(recovery))
        assertEquals(null, SyncCrypto.recoveryKeyFromText("太短"))
        // 双包裹都能解开同一 MK（PBKDF2 600k 在 CI 上耗时，单测只验 HKDF 包裹）
        val byRecovery = SyncCrypto.wrapKey(
            SyncCrypto.hkdf(recovery, salt, "lumeplayer-recovery"), mk)
        assertTrue(SyncCrypto.unwrapKey(
            SyncCrypto.hkdf(recovery, salt, "lumeplayer-recovery"),
            byRecovery).contentEquals(mk))
        // 配置加解密往返
        val (iv, ct) = SyncCrypto.encryptConfig(mk, "{\"服务器\":1}")
        assertEquals("{\"服务器\":1}", SyncCrypto.decryptConfig(mk, iv, ct))
        // 设置合并：键并集、本机优先
        val merged = PlayerSettings.mergeJson(
            "{\"a\":{\"t\":\"b\",\"v\":true}}",
            "{\"a\":{\"t\":\"b\",\"v\":false},\"b\":{\"t\":\"i\",\"v\":3}}")
        assertTrue(merged.contains("\"v\":true"))
        assertTrue(merged.contains("\"b\""))
    }

    @Test fun focusMemoryLogic() {
        val keys = listOf("a", "b", "c")
        // 原条目还在：回原位；没了：落同位置邻居（钳制）；空列表/无意图：null
        assertEquals("b", FocusMemoryLogic.fallbackKey("b", keys))
        assertEquals("b", FocusMemoryLogic.fallbackKey("x", keys, 1))
        assertEquals("c", FocusMemoryLogic.fallbackKey("x", keys, 99))
        assertEquals("a", FocusMemoryLogic.fallbackKey("x", keys, -3))
        assertEquals(null, FocusMemoryLogic.fallbackKey(null, keys))
        assertEquals(null, FocusMemoryLogic.fallbackKey("a", emptyList()))
        // 移除后邻居：下一个优先，末尾落上一个，只剩一个返回 null
        assertEquals("c", FocusMemoryLogic.neighborAfterRemoval(keys, "b"))
        assertEquals("b", FocusMemoryLogic.neighborAfterRemoval(keys, "c"))
        assertEquals(null,
            FocusMemoryLogic.neighborAfterRemoval(listOf("a"), "a"))
        assertEquals("a", FocusMemoryLogic.neighborAfterRemoval(keys, "x"))
        // 行间保持列：同列，目标行更短钳到末列，空行 -1
        assertEquals(2, FocusMemoryLogic.columnIndex(2, 5))
        assertEquals(1, FocusMemoryLogic.columnIndex(4, 2))
        assertEquals(-1, FocusMemoryLogic.columnIndex(0, 0))
        // 可见区间判定
        assertTrue(FocusMemoryLogic.isVisibleIndex(3, listOf(2, 3, 4)))
        assertTrue(!FocusMemoryLogic.isVisibleIndex(9, listOf(2, 3, 4)))
        assertTrue(!FocusMemoryLogic.isVisibleIndex(-1, listOf(0, 1)))
    }

    @Test fun skeletonLogic() {
        // 延迟250ms才显示骨架：快加载不闪现
        assertTrue(!SkeletonLogic.shouldShowSkeleton(0))
        assertTrue(!SkeletonLogic.shouldShowSkeleton(249))
        assertTrue(SkeletonLogic.shouldShowSkeleton(250))
        assertTrue(SkeletonLogic.shouldShowSkeleton(2000))
        // 列数与 GridCells.Adaptive 一致（格宽+间距装得下几列）
        assertEquals(1, SkeletonLogic.columnsForWidth(100f, 170f, 10f))
        assertEquals(5, SkeletonLogic.columnsForWidth(920f, 170f, 10f))
        assertEquals(3, SkeletonLogic.columnsForWidth(360f, 104f, 10f))
        assertEquals(1, SkeletonLogic.columnsForWidth(0f, 104f, 10f))
        // 呼吸透明度三角波 0.45..0.8，越界钳制
        assertEquals(0.45f, SkeletonLogic.pulseAlpha(0f), 0.001f)
        assertEquals(0.8f, SkeletonLogic.pulseAlpha(0.5f), 0.001f)
        assertEquals(0.45f, SkeletonLogic.pulseAlpha(1f), 0.001f)
        assertEquals(0.45f, SkeletonLogic.pulseAlpha(-1f), 0.001f)
    }

    @Test fun resumeRemoveLogic() {
        val ep = MediaItem(id = "e1", name = "第1集", type = "Episode",
            seriesId = "s1", serverKey = "srv")
        val movie = MediaItem(id = "m1", name = "电影", type = "Movie",
            serverKey = "srv")
        // 单集按整剧隐藏，电影按自身；带服务器区分
        assertEquals("srv|s1", ResumeLogic.keyFor(ep))
        assertEquals("srv|m1", ResumeLogic.keyFor(movie))
        // 编解码容错去重、增删
        assertEquals(listOf("a", "b"),
            ResumeLogic.decode("a\n b \na\n\n"))
        assertEquals(listOf("b", "a"),
            ResumeLogic.addHidden(listOf("a", "b"), "a"))
        assertEquals(listOf("a"),
            ResumeLogic.removeHidden(listOf("a", "b"), "b"))
        // 过滤继续观看：隐藏的剧整部不出现，其它保留
        val ep2 = ep.copy(id = "e2")
        assertEquals(listOf(movie), ResumeLogic.filterVisible(
            listOf(ep, ep2, movie), listOf("srv|s1")))
        assertEquals(listOf(ep, movie), ResumeLogic.filterVisible(
            listOf(ep, movie), emptyList()))
        // 首页板块移除：resume/nextup 同条目去掉，空板块消失，其它行不动
        val sections = listOf(
            HomeSection("resume", "继续观看", listOf(ep, movie)),
            HomeSection("nextup", "接下来", listOf(ep)),
            HomeSection("favorites", "收藏", listOf(ep)))
        val after = ResumeLogic.removeFromSections(sections, ep)
        assertEquals(listOf("resume", "favorites"), after.map { it.key })
        assertEquals(listOf(movie), after[0].items)
        // 长按菜单移除入口只在继续观看语境给
        assertTrue(QuickMenuLogic.canRemoveFromResume(ep, true))
        assertTrue(!QuickMenuLogic.canRemoveFromResume(ep, false))
        assertTrue(!QuickMenuLogic.canRemoveFromResume(
            ep.copy(type = "Series"), true))
    }

    @Test fun displayLogic() {
        // overscan 边距钳制与百分比换算
        assertEquals(2, DisplayLogic.DEFAULT_OVERSCAN_PERCENT)
        assertEquals(0, DisplayLogic.clampOverscan(-1))
        assertEquals(5, DisplayLogic.clampOverscan(9))
        assertEquals(19.2f, DisplayLogic.paddingDp(960f, 2), 0.01f)
        assertEquals(0f, DisplayLogic.paddingDp(960f, 0), 0.01f)
        assertEquals(48f, DisplayLogic.paddingDp(960f, 5), 0.01f)
        // TV 字号三档
        assertEquals(listOf("标准", "大", "特大"),
            DisplayLogic.FONT_TIER_LABELS)
        assertEquals(1f, DisplayLogic.fontScale(0), 0.001f)
        assertEquals(1.15f, DisplayLogic.fontScale(1), 0.001f)
        assertEquals(1.3f, DisplayLogic.fontScale(2), 0.001f)
        assertEquals(1.3f, DisplayLogic.fontScale(99), 0.001f)
        assertEquals(1f, DisplayLogic.fontScale(-1), 0.001f)
    }

    @Test fun libraryVisibilityAndLastPosition() {
        val movieLib = LibraryView(id = "1", name = "电影",
            collectionType = "movies", serverKey = "srv")
        val showLib = LibraryView(id = "2", name = "剧集",
            collectionType = "tvshows", serverKey = "srv")
        val otherLib = LibraryView(id = "1", name = "电影",
            collectionType = "movies", serverKey = "other")
        // 隐藏键带服务器：同 id 不同服务器互不影响
        var hidden = LibraryVisibilityLogic.hide(emptyList(),
            LibraryVisibilityLogic.keyFor(movieLib))
        assertEquals(listOf(showLib, otherLib),
            LibraryVisibilityLogic.visibleLibraries(
                listOf(movieLib, showLib, otherLib), hidden))
        assertEquals(listOf(movieLib),
            LibraryVisibilityLogic.hiddenLibraries(
                listOf(movieLib, showLib, otherLib), hidden))
        hidden = LibraryVisibilityLogic.unhide(hidden,
            LibraryVisibilityLogic.keyFor(movieLib))
        assertEquals(3, LibraryVisibilityLogic.visibleLibraries(
            listOf(movieLib, showLib, otherLib), hidden).size)
        // 编解码容错
        assertEquals(listOf("a|1", "b|2"),
            LibraryVisibilityLogic.decodeHidden("a|1\n b|2 \na|1"))
        // 上次位置：页签与媒体库往返，名字带特殊字符不串
        val tabOnly = LibraryVisibilityLogic.decodeLastPosition(
            LibraryVisibilityLogic.encodeLastPosition("Music", null))
        assertEquals("Music", tabOnly?.tab)
        assertEquals(null, tabOnly?.library)
        val weird = movieLib.copy(name = "电\t影\n库\\x")
        val withLib = LibraryVisibilityLogic.decodeLastPosition(
            LibraryVisibilityLogic.encodeLastPosition("Libraries", weird))
        assertEquals("Libraries", withLib?.tab)
        assertEquals(weird.name, withLib?.library?.name)
        assertEquals("srv", withLib?.library?.serverKey)
        assertEquals("movies", withLib?.library?.collectionType)
        // 坏数据不崩：未知页签/空串返回 null
        assertEquals(null,
            LibraryVisibilityLogic.decodeLastPosition("Nope"))
        assertEquals(null, LibraryVisibilityLogic.decodeLastPosition(""))
        assertEquals(null, LibraryVisibilityLogic.decodeLastPosition(null))
        assertEquals("Home", LibraryVisibilityLogic.decodeLastPosition(
            LibraryVisibilityLogic.encodeLastPosition("Nope", null))?.tab)
    }

    @Test fun trickplayPickAndLocate() {
        fun info(src: String, w: Int, count: Int = 250) = TrickplayInfo(
            mediaSourceId = src, width = w, height = w * 9 / 16,
            tileWidth = 10, tileHeight = 10, thumbnailCount = count,
            intervalMs = 10_000)
        // 优先当前媒体源；宽度选 >=320 的最小档
        val infos = listOf(info("other", 320), info("cur", 640),
            info("cur", 320), info("cur", 160))
        assertEquals(320, TrickplayLogic.pick(infos, "cur")?.width)
        assertEquals("cur", TrickplayLogic.pick(infos, "cur")?.mediaSourceId)
        // 当前源没有档位时用其它源兜底；全小于目标选最大档
        assertEquals("other", TrickplayLogic.pick(infos, "missing")
            ?.mediaSourceId)
        assertEquals(160, TrickplayLogic.pick(
            listOf(info("a", 160), info("a", 120)), "a")?.width)
        assertEquals(null, TrickplayLogic.pick(emptyList(), "a"))
        assertEquals(null, TrickplayLogic.pick(
            listOf(info("a", 320).copy(thumbnailCount = 0)), "a"))
        // 坐标：0 秒第 0 张图集左上角；第 100 张缩略图进第 1 张图集
        val picked = info("cur", 320)
        assertEquals(0, TrickplayLogic.locate(picked, 0)?.tileIndex)
        assertEquals(0, TrickplayLogic.locate(picked, 9_999)?.thumbnailIndex)
        val t100 = TrickplayLogic.locate(picked, 1_000_000)
        assertEquals(100, t100?.thumbnailIndex)
        assertEquals(1, t100?.tileIndex)
        assertEquals(0, t100?.column); assertEquals(0, t100?.row)
        // 第 123 张：第 1 张图集内第 23 格 = 第 3 列第 2 行（0 起）
        val t123 = TrickplayLogic.locate(picked, 1_230_000)
        assertEquals(3, t123?.column); assertEquals(2, t123?.row)
        // 超过末尾钳制到最后一张；负位置钳制到 0
        assertEquals(249, TrickplayLogic.locate(picked, 99_000_000)
            ?.thumbnailIndex)
        assertEquals(0, TrickplayLogic.locate(picked, -5_000)
            ?.thumbnailIndex)
        // 降级章节图：取不晚于目标的最近带图章节下标
        val chapters = listOf(
            Chapter("片头", 0, imageTag = "a"),
            Chapter("正片", 90L * 10_000_000, imageTag = null),
            Chapter("高潮", 600L * 10_000_000, imageTag = "b"),
            Chapter("片尾", 1_200L * 10_000_000, imageTag = "c"),
        )
        assertEquals(0, TrickplayLogic.fallbackChapterIndex(chapters, 60_000))
        assertEquals(2, TrickplayLogic.fallbackChapterIndex(chapters, 700_000))
        assertEquals(3, TrickplayLogic.fallbackChapterIndex(chapters, 9_999_999))
        assertEquals(null, TrickplayLogic.fallbackChapterIndex(
            listOf(Chapter("x", 100L * 10_000_000, imageTag = "a")), 1_000))
        assertEquals(null, TrickplayLogic.fallbackChapterIndex(
            emptyList(), 1_000))
    }

    @Test fun endsAtLogicWithSpeed() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        // 北京时间 2026-12-31 21:00，剩 35 分钟内容 1 倍速 -> 21:35
        val now = java.time.ZonedDateTime.of(2026, 12, 31, 21, 0, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals("预计 21:35 结束", EndsAtLogic.label(
            now, 0, 35 * 60_000L, 1f, zone))
        // 2 倍速剩余真实时间减半
        assertEquals("预计 21:17 结束", EndsAtLogic.label(
            now, 0, 35 * 60_000L, 2f, zone))
        // 已播一半
        assertEquals("预计 21:17 结束", EndsAtLogic.label(
            now, 35 * 30_000L, 35 * 60_000L, 1f, zone))
        // 跨天加次日
        val late = java.time.ZonedDateTime.of(2026, 12, 31, 23, 50, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals("预计 次日 00:20 结束", EndsAtLogic.label(
            late, 0, 30 * 60_000L, 1f, zone))
        // 时长未知/已播完不显示；倍速异常按 1 倍
        assertEquals(null, EndsAtLogic.label(now, 0, 0, 1f, zone))
        assertEquals(null, EndsAtLogic.label(now, 100, 100, 1f, zone))
        assertEquals(60_000L, EndsAtLogic.remainingRealMs(0, 60_000, 0f))
        assertEquals("还剩 32 分钟",
            EndsAtLogic.remainingLabel(0, 32 * 60_000L, 1f))
        assertEquals("还剩 1 小时 5 分钟",
            EndsAtLogic.remainingLabel(0, 130 * 60_000L, 2f))
        assertEquals(null, EndsAtLogic.remainingLabel(0, 0, 1f))
    }

    @Test fun nextUpPreEndLogic() {
        val dur = 45 * 60_000L
        // 有片尾段（最后 90 秒）在片尾开始出卡；无标记最后 20 秒
        assertEquals(dur - 90_000, NextUpLogic.triggerAtMs(dur, dur - 90_000))
        assertEquals(dur - 20_000, NextUpLogic.triggerAtMs(dur, null))
        // 片尾段异常长最多提前 3 分钟；太短的视频不出卡
        assertEquals(dur - 180_000, NextUpLogic.triggerAtMs(dur, 60_000))
        assertEquals(null, NextUpLogic.triggerAtMs(15_000, null))
        fun show(pos: Long, playing: Boolean = true,
                 userPaused: Boolean = false, dismissed: Boolean = false,
                 hasNext: Boolean = true, auto: Boolean = true) =
            NextUpLogic.shouldShowPreEnd(
                isEpisode = true, autoPlayNext = auto, hasNext = hasNext,
                hasStartedPlaying = true, playing = playing,
                userPaused = userPaused, dismissed = dismissed,
                alreadyEnded = false, positionMs = pos, durationMs = dur,
                outroStartMs = dur - 90_000)
        assertEquals(false, show(dur - 91_000))
        assertEquals(true, show(dur - 90_000))
        assertEquals(true, show(dur - 1_000))
        // 手动暂停/已取消/无下一集/关连播都不弹卡不抢播
        assertEquals(false, show(dur - 30_000, userPaused = true))
        assertEquals(false, show(dur - 30_000, playing = false))
        assertEquals(false, show(dur - 30_000, dismissed = true))
        assertEquals(false, show(dur - 30_000, hasNext = false))
        assertEquals(false, show(dur - 30_000, auto = false))
        // 倒回触发点之前收起（2 秒迟滞内不收）
        assertEquals(true, NextUpLogic.shouldHidePreEnd(
            dur - 95_000, dur, dur - 90_000))
        assertEquals(false, NextUpLogic.shouldHidePreEnd(
            dur - 91_000, dur, dur - 90_000))
        // 倒计时按倍速折算向上取整
        assertEquals(90, NextUpLogic.countdownSec(dur - 90_000, dur, 1f))
        assertEquals(45, NextUpLogic.countdownSec(dur - 90_000, dur, 2f))
        assertEquals(1, NextUpLogic.countdownSec(dur - 100, dur, 1f))
        assertEquals(0, NextUpLogic.countdownSec(dur, dur, 1f))
        // 自动跳片尾让位：连播开且有下一集或已取消时让位，否则照旧
        assertEquals(true, NextUpLogic.outroSkipYieldsToCard(
            true, true, hasNext = true, dismissed = false))
        assertEquals(true, NextUpLogic.outroSkipYieldsToCard(
            true, true, hasNext = false, dismissed = true))
        assertEquals(false, NextUpLogic.outroSkipYieldsToCard(
            true, true, hasNext = false, dismissed = false))
        assertEquals(false, NextUpLogic.outroSkipYieldsToCard(
            true, false, hasNext = true, dismissed = false))
        assertEquals(false, NextUpLogic.outroSkipYieldsToCard(
            false, true, hasNext = true, dismissed = false))
    }

    @Test fun homeFocusBackdropLogic() {
        // 默认跟随动画增强：低性能设备动画增强默认关，焦点背景默认也关
        assertEquals(true, HomeBackdropLogic.resolveEnabled(null, true))
        assertEquals(false, HomeBackdropLogic.resolveEnabled(null, false))
        // 手动选择优先于动画增强联动
        assertEquals(true, HomeBackdropLogic.resolveEnabled(true, false))
        assertEquals(false, HomeBackdropLogic.resolveEnabled(false, true))
        // 只在 TV 跟踪焦点，手机触摸不触发
        assertEquals(true, HomeBackdropLogic.shouldTrack(isTv = true, enabled = true))
        assertEquals(false, HomeBackdropLogic.shouldTrack(isTv = false, enabled = true))
        assertEquals(false, HomeBackdropLogic.shouldTrack(isTv = true, enabled = false))
        // 动画增强关时不淡入、直接切换
        assertEquals(HomeBackdropLogic.FADE_MS, HomeBackdropLogic.fadeMs(true))
        assertEquals(0, HomeBackdropLogic.fadeMs(false))
        // 停留防抖：满 300ms 且与已显示不同才切换，快速划过不切换
        assertEquals(false, HomeBackdropLogic.shouldSwitch("a", "b", 0))
        assertEquals(false, HomeBackdropLogic.shouldSwitch("a", "b", 299))
        assertEquals(true, HomeBackdropLogic.shouldSwitch("a", "b", 300))
        assertEquals(true, HomeBackdropLogic.shouldSwitch(null, "b", 300))
        assertEquals(false, HomeBackdropLogic.shouldSwitch("b", "b", 10_000))
        assertEquals(false, HomeBackdropLogic.shouldSwitch("a", null, 10_000))
        // 同行预取：左右各 2 个、由近到远、不含中心不越界
        assertEquals(listOf(4, 6, 3, 7), HomeBackdropLogic.preloadIndices(5, 10))
        assertEquals(listOf(1, 2), HomeBackdropLogic.preloadIndices(0, 10))
        assertEquals(listOf(8, 7), HomeBackdropLogic.preloadIndices(9, 10))
        assertEquals(emptyList<Int>(), HomeBackdropLogic.preloadIndices(0, 1))
        assertEquals(emptyList<Int>(), HomeBackdropLogic.preloadIndices(5, 0))
        assertEquals(emptyList<Int>(), HomeBackdropLogic.preloadIndices(-1, 10))
        // 背景信息行缺项省略
        assertEquals("2024  ·  ★ 8.5  ·  科幻 / 冒险",
            HomeBackdropLogic.metaLine(2024, 8.5, listOf("科幻", "冒险")))
        assertEquals("", HomeBackdropLogic.metaLine(null, null, emptyList()))
        assertEquals("2024", HomeBackdropLogic.metaLine(2024, 0.0, listOf("")))
    }

    @Test fun episodeJumpRangesAndTarget() {
        // 100 集长季切 5 个范围，文案用真实集号
        val eps = (1..100).map { episode(1, it) }
        val ranges = EpisodeJumpLogic.ranges(eps)
        assertEquals(5, ranges.size)
        assertEquals("1-20", ranges[0].label)
        assertEquals("21-40", ranges[1].label)
        assertEquals("81-100", ranges[4].label)
        assertEquals(80, ranges[4].startIndex)
        assertEquals(99, ranges[4].endIndex)
        // 尾段不满 20 集、空表、集号缺失时用季内序号
        assertEquals("21-25", EpisodeJumpLogic.ranges(eps.take(25))[1].label)
        assertEquals(emptyList<EpisodeJumpLogic.EpisodeRange>(),
            EpisodeJumpLogic.ranges(emptyList()))
        val noNumber = listOf(episode(1, 1).copy(indexNumber = null),
            episode(1, 2).copy(indexNumber = null))
        assertEquals("1-2", EpisodeJumpLogic.ranges(noNumber)[0].label)
        // 定位集所在范围与季内下标；不在本季返回 -1 不强行滚动
        assertEquals(0, EpisodeJumpLogic.rangeIndexFor(0, 100))
        assertEquals(2, EpisodeJumpLogic.rangeIndexFor(56, 100))
        assertEquals(4, EpisodeJumpLogic.rangeIndexFor(99, 100))
        assertEquals(4, EpisodeJumpLogic.rangeIndexFor(500, 100))
        assertEquals(0, EpisodeJumpLogic.rangeIndexFor(3, 0))
        assertEquals(56, EpisodeJumpLogic.targetIndexInSeason(eps, eps[56]))
        assertEquals(-1, EpisodeJumpLogic.targetIndexInSeason(eps,
            episode(2, 1)))
        assertEquals(-1, EpisodeJumpLogic.targetIndexInSeason(eps, null))
        // 短季不显示范围/网格，长季才显示
        assertEquals(false, EpisodeJumpLogic.showJumpUi(20))
        assertEquals(true, EpisodeJumpLogic.showJumpUi(21))
        assertEquals(10, EpisodeJumpLogic.gridColumns(isTv = true))
        assertEquals(5, EpisodeJumpLogic.gridColumns(isTv = false))
    }

    @Test fun episodeJumpBadgePageAndDigit() {
        // 徽章：有进度=继续观看，未看=下一集，全看完回第一集=从头看
        assertEquals("▶ 继续观看", EpisodeJumpLogic.targetBadge(
            episode(1, 3, positionTicks = 5_000_000_000L)))
        assertEquals("▶ 下一集", EpisodeJumpLogic.targetBadge(episode(1, 4)))
        assertEquals("▶ 从头看", EpisodeJumpLogic.targetBadge(
            episode(1, 1, played = true)))
        // 翻页键一次跳一个范围（20 集），夹在首末集之间
        assertEquals(20, EpisodeJumpLogic.pageJumpIndex(0, 100, true))
        assertEquals(99, EpisodeJumpLogic.pageJumpIndex(90, 100, true))
        assertEquals(0, EpisodeJumpLogic.pageJumpIndex(10, 100, false))
        assertEquals(36, EpisodeJumpLogic.pageJumpIndex(56, 100, false))
        assertEquals(-1, EpisodeJumpLogic.pageJumpIndex(0, 0, true))
        // 数字键按集号直达：87 集两键到位；不存在/非法输入不乱跳
        val eps = (1..100).map { episode(1, it) }
        assertEquals(86, EpisodeJumpLogic.indexForEpisodeNumber(eps, 87))
        assertEquals(0, EpisodeJumpLogic.indexForEpisodeNumber(eps, 1))
        assertEquals(-1, EpisodeJumpLogic.indexForEpisodeNumber(eps, 101))
        assertEquals(-1, EpisodeJumpLogic.indexForEpisodeNumber(eps, 0))
        // 集号不从 1 起（如特别篇编号）按真实集号匹配
        val offset = (0..9).map { episode(1, it) }
        assertEquals(5, EpisodeJumpLogic.indexForEpisodeNumber(offset, 5))
    }

    @Test fun frameRatePickMode() {
        fun mode(id: Int, hz: Float, w: Int = 3840, h: Int = 2160) =
            FrameRateLogic.ModeOption(id, w, h, hz)
        val modes = listOf(mode(1, 60f), mode(2, 59.94f), mode(3, 24f),
            mode(4, 23.976f), mode(5, 50f), mode(6, 120f),
            mode(7, 24f, 1920, 1080))
        val current60 = modes[0]
        // 23.976 电影在 60Hz：切最小整数倍 23.976（不切 2.5 倍的 59.94，
        // 不改分辨率切 1080p 的 24）
        assertEquals(4, FrameRateLogic.pickMode(23.976f, modes, current60)?.modeId)
        // 24p 切 24；25p 切 50（无 25 模式时 2 倍）；30p 在 60 已匹配不切
        assertEquals(3, FrameRateLogic.pickMode(24f, modes, current60)?.modeId)
        assertEquals(5, FrameRateLogic.pickMode(25f, modes, current60)?.modeId)
        assertEquals(null, FrameRateLogic.pickMode(30f, modes, current60))
        assertEquals(null, FrameRateLogic.pickMode(60f, modes, current60))
        // 25p 在 50Hz、23.976 在 119.88 已匹配不切（免黑屏）
        assertEquals(null, FrameRateLogic.pickMode(25f, modes, modes[4]))
        assertEquals(null, FrameRateLogic.pickMode(23.976f,
            listOf(mode(8, 119.88f)), mode(8, 119.88f)))
        // 无合适模式/帧率未知/离谱帧率：不切不崩
        assertEquals(null, FrameRateLogic.pickMode(23.976f,
            listOf(current60), current60))
        assertEquals(null, FrameRateLogic.pickMode(null, modes, current60))
        assertEquals(null, FrameRateLogic.pickMode(0f, modes, current60))
        assertEquals(null, FrameRateLogic.pickMode(240f, modes, current60))
        assertEquals(null, FrameRateLogic.pickMode(24f, modes, null))
        // 29.97 在 60Hz 已是约 2 倍不切；在 50Hz 时 30Hz 模式算匹配
        assertEquals(null, FrameRateLogic.pickMode(29.97f, modes, current60))
        assertEquals(9, FrameRateLogic.pickMode(29.97f,
            listOf(modes[4], mode(9, 30f)), modes[4])?.modeId)
        assertEquals("23.976", FrameRateLogic.formatFps(23.976f))
        assertEquals("24", FrameRateLogic.formatFps(24f))
    }

    @Test fun audioPassthroughSpdifAndDescribe() {
        // 开关关：一律本机解码（空串）
        assertEquals("", AudioPassthroughLogic.mpvSpdif(false,
            listOf("ac3", "truehd")))
        // 开关开但设备只报告 AC3/EAC3：只直通这两个，其余本机解码
        assertEquals("ac3,eac3", AudioPassthroughLogic.mpvSpdif(true,
            listOf("AC3", "eac3", "pcm")))
        // 设备一个都不支持（如手机扬声器）：空串降级解码不无声
        assertEquals("", AudioPassthroughLogic.mpvSpdif(true, listOf("pcm")))
        assertEquals("", AudioPassthroughLogic.mpvSpdif(true, emptyList()))
        // 别名归一：mlp→truehd、dtshd→dts-hd，固定顺序
        assertEquals("dts-hd,truehd", AudioPassthroughLogic.mpvSpdif(true,
            listOf("mlp", "dtshd")))
        assertEquals(true, AudioPassthroughLogic.isPassthroughCodec("TrueHD"))
        assertEquals(false, AudioPassthroughLogic.isPassthroughCodec("aac"))
        assertEquals(false, AudioPassthroughLogic.isPassthroughCodec(null))
        // 界面说明三态
        assertEquals("直通功放/电视解码", AudioPassthroughLogic.describe(
            true, "eac3", listOf("eac3")))
        assertEquals("本机解码（设备未报告支持该编码直通）",
            AudioPassthroughLogic.describe(true, "truehd", listOf("ac3")))
        assertEquals("本机解码（直通未开启）",
            AudioPassthroughLogic.describe(false, "ac3", listOf("ac3")))
        assertEquals("本机解码（该编码不直通）",
            AudioPassthroughLogic.describe(true, "flac", listOf("ac3")))
    }

    @Test fun blurHashDecodeValidAndSolidColor() {
        // 1x1 分量纯红：直流色 FF0000，解出每像素都应接近纯红
        val red = BlurHashLogic.decode("00TI:j", 8, 8)!!
        assertEquals(64, red.size)
        for (pixel in red) {
            assertEquals(0xFF, pixel ushr 24)
            assertTrue(((pixel shr 16) and 0xFF) > 240)
            assertTrue(((pixel shr 8) and 0xFF) < 16)
            assertTrue((pixel and 0xFF) < 16)
        }
        // 常见 4x3 分量串结构合法、能解出整幅小图且不全同色
        val hash = "LEHV6nWB2yk8pyo0adR*.7kCMdnj"
        assertTrue(BlurHashLogic.isValid(hash))
        val pixels = BlurHashLogic.decode(hash)!!
        assertEquals(BlurHashLogic.DECODE_SIZE *
            BlurHashLogic.DECODE_SIZE, pixels.size)
        assertTrue(pixels.distinct().size > 8)
        assertTrue(pixels.all { (it ushr 24) == 0xFF })
    }

    @Test fun blurHashInvalidFallsBack() {
        assertEquals(false, BlurHashLogic.isValid(null))
        assertEquals(false, BlurHashLogic.isValid(""))
        assertEquals(false, BlurHashLogic.isValid("00TI")) // 太短
        assertEquals(false, BlurHashLogic.isValid("00TI:jx")) // 长度对不上
        assertEquals(false, BlurHashLogic.isValid("00TI:é")) // 表外字符
        assertEquals(null, BlurHashLogic.decode("not-a-hash!"))
        assertEquals(null, BlurHashLogic.decode(null))
    }

    @Test fun placeholderColorsDeterministicAndMuted() {
        val a = BlurHashLogic.placeholderColors("server|item-1")
        assertEquals(a, BlurHashLogic.placeholderColors("server|item-1"))
        // 不同种子大概率不同色；两色都不刺眼（明度受控、不接近纯白）
        assertTrue(a != BlurHashLogic.placeholderColors("server|item-2"))
        for (color in listOf(a.first, a.second)) {
            assertEquals(0xFF, color ushr 24)
            val maxChannel = maxOf((color shr 16) and 0xFF,
                (color shr 8) and 0xFF, color and 0xFF)
            assertTrue(maxChannel in 40..170)
        }
    }

    @Test fun parseImageBlurHashes() {
        val json = """{"Items":[{
            "Id":"m1","Name":"片","Type":"Movie",
            "ImageTags":{"Primary":"ptag"},
            "BackdropImageTags":["btag"],
            "ImageBlurHashes":{
              "Primary":{"other":"00AAAA","ptag":"00TI:j"},
              "Backdrop":{"btag":"LEHV6nWB2yk8pyo0adR*.7kCMdnj"}}}]}"""
        val item = EmbyApi.Parser.parseItems(json)[0]
        // 优先取与当前图片 tag 对应的那串
        assertEquals("00TI:j", item.primaryBlurHash)
        assertEquals("LEHV6nWB2yk8pyo0adR*.7kCMdnj",
            item.backdropBlurHash)
        // 服务器没给字段（多数 Emby）：为 null，走渐变占位
        val plain = EmbyApi.Parser.parseItems(
            """{"Items":[{"Id":"m2","Name":"片2","Type":"Movie"}]}""")[0]
        assertEquals(null, plain.primaryBlurHash)
        assertEquals(null, plain.backdropBlurHash)
        // 媒体库封面同理
        val libs = EmbyApi.Parser.parseLibraries(
            """{"Items":[{"Id":"lib1","Name":"电影",
              "BackdropImageTags":["bt"],
              "ImageBlurHashes":{"Backdrop":{"bt":"00TI:j"}}}]}""")
        assertEquals("00TI:j", libs[0].coverBlurHash)
    }

    @Test fun prefetchBudgetDegradesOnLowPerf() {
        // TV 正常性能预算最大；动画增强关（低性能）减半；手机更小
        assertEquals(PrefetchLogic.Budget(10, 20),
            PrefetchLogic.budget(isTv = true, animationEnhanced = true))
        assertEquals(PrefetchLogic.Budget(5, 10),
            PrefetchLogic.budget(isTv = true, animationEnhanced = false))
        assertTrue(PrefetchLogic.budget(false, true).total <
            PrefetchLogic.budget(true, true).total)
        assertTrue(PrefetchLogic.budget(false, false).total <
            PrefetchLogic.budget(false, true).total)
    }

    @Test fun prefetchPlanAdjacentRowsOnly() {
        val budget = PrefetchLogic.budget(true, true)
        val plan = PrefetchLogic.plan(
            listOf(16, 16, 16, 16), focusedRow = 1, focusedCol = 3,
            budget)
        // 只预取上下相邻行（2 先于 0：向下滚动更常见），不含焦点行
        assertTrue(plan.all { it.first == 2 || it.first == 0 })
        assertEquals(2, plan.first().first)
        // 行内以焦点列为中心由近到远
        assertEquals(listOf(3, 4, 2, 5, 1),
            plan.filter { it.first == 2 }.take(5).map { it.second })
        // 每行与总量都不超预算、无重复
        assertTrue(plan.count { it.first == 2 } <= budget.perRow)
        assertTrue(plan.size <= budget.total)
        assertEquals(plan.size, plan.distinct().size)
    }

    @Test fun prefetchPlanEdgesAndCaps() {
        val budget = PrefetchLogic.Budget(perRow = 4, total = 6)
        // 第一行只有下一行；焦点列越界收敛到行尾
        val top = PrefetchLogic.plan(listOf(3, 20), 0, 99, budget)
        assertTrue(top.all { it.first == 1 })
        assertEquals(19, top.first().second)
        assertTrue(top.size <= 4)
        // 最后一行只有上一行；总预算先到先得（下一行优先占满）
        val capped = PrefetchLogic.plan(
            listOf(20, 20, 20), 1, 0, PrefetchLogic.Budget(10, 6))
        assertEquals(6, capped.size)
        assertTrue(capped.all { it.first == 2 })
        // 空行/单行/空列表不预取
        assertTrue(PrefetchLogic.plan(emptyList(), 0, 0, budget).isEmpty())
        assertTrue(PrefetchLogic.plan(listOf(16), 0, 0, budget).isEmpty())
        assertTrue(PrefetchLogic.plan(listOf(0, 0, 5), 1, 0, budget)
            .all { it.first == 2 })
    }

    // ---- 待机海报墙屏保（A11）----

    private fun ssPoster(key: String, year: Int? = null,
                         rating: Double? = null) = ScreensaverPoster(
        key = key, title = "片$key",
        posterUrl = "http://x/$key.jpg", year = year, rating = rating)

    @Test fun screensaverResolveMinutesDefaultsAndChoice() {
        // 没选过：TV 默认 5 分钟开，手机默认关
        assertEquals(5, ScreensaverLogic.resolveMinutes(null, isTv = true))
        assertEquals(0, ScreensaverLogic.resolveMinutes(null, isTv = false))
        // 手动选过以手动为准（手机也能开、TV 也能关）
        assertEquals(0, ScreensaverLogic.resolveMinutes(0, isTv = true))
        assertEquals(10, ScreensaverLogic.resolveMinutes(10, isTv = false))
        assertEquals(2, ScreensaverLogic.resolveMinutes(2, isTv = true))
        // 坏值（不在档位里）视为没选过，回退设备默认
        assertEquals(5, ScreensaverLogic.resolveMinutes(7, isTv = true))
        assertEquals(0, ScreensaverLogic.resolveMinutes(-3, isTv = false))
        assertEquals("关闭", ScreensaverLogic.label(0))
        assertEquals("5 分钟", ScreensaverLogic.label(5))
    }

    @Test fun screensaverShouldTriggerBoundaries() {
        val last = 1_000_000L
        val fiveMin = 5 * 60_000L
        // 未满不触发，恰好满触发，超过触发
        assertEquals(false, ScreensaverLogic.shouldTrigger(
            last + fiveMin - 1, last, 5, blocked = false))
        assertEquals(true, ScreensaverLogic.shouldTrigger(
            last + fiveMin, last, 5, blocked = false))
        assertEquals(true, ScreensaverLogic.shouldTrigger(
            last + fiveMin + 60_000, last, 5, blocked = false))
        // 关闭档位永不触发
        assertEquals(false, ScreensaverLogic.shouldTrigger(
            last + 999 * 60_000L, last, 0, blocked = false))
        // 播放中/已显示/后台（blocked）不触发，再久也不
        assertEquals(false, ScreensaverLogic.shouldTrigger(
            last + 999 * 60_000L, last, 5, blocked = true))
        // 时钟回拨不触发
        assertEquals(false, ScreensaverLogic.shouldTrigger(
            last - 1, last, 5, blocked = false))
    }

    @Test fun screensaverRemainingMs() {
        val last = 500_000L
        assertEquals(5 * 60_000L, ScreensaverLogic.remainingMs(
            last, last, 5, blocked = false))
        assertEquals(60_000L, ScreensaverLogic.remainingMs(
            last + 4 * 60_000L, last, 5, blocked = false))
        // 已到期为 0，不为负
        assertEquals(0L, ScreensaverLogic.remainingMs(
            last + 9 * 60_000L, last, 5, blocked = false))
        // 关闭/被阻断为 -1
        assertEquals(-1L, ScreensaverLogic.remainingMs(
            last, last, 0, blocked = false))
        assertEquals(-1L, ScreensaverLogic.remainingMs(
            last, last, 5, blocked = true))
    }

    @Test fun screensaverKeyActionMatrix() {
        // 未显示：一切放行
        assertEquals(ScreensaverKeyAction.Pass, ScreensaverLogic.keyAction(
            showing = false, keyDown = true, isVolumeKey = false,
            swallowKeyUpPending = false))
        assertEquals(ScreensaverKeyAction.Pass, ScreensaverLogic.keyAction(
            showing = false, keyDown = false, isVolumeKey = false,
            swallowKeyUpPending = false))
        // 显示中按任意键：退出并吞掉（确认/返回不误触原界面）
        assertEquals(ScreensaverKeyAction.ConsumeAndExit,
            ScreensaverLogic.keyAction(
                showing = true, keyDown = true, isVolumeKey = false,
                swallowKeyUpPending = false))
        // 音量键：退出但放行，照常调音量
        assertEquals(ScreensaverKeyAction.PassAndExit,
            ScreensaverLogic.keyAction(
                showing = true, keyDown = true, isVolumeKey = true,
                swallowKeyUpPending = false))
        // 退出按键的抬起吞掉，免得抬起触发原界面点击
        assertEquals(ScreensaverKeyAction.ConsumeOnly,
            ScreensaverLogic.keyAction(
                showing = false, keyDown = false, isVolumeKey = false,
                swallowKeyUpPending = true))
        // 退出后同键长按重复继续吞，焦点不被方向键连发挪走
        assertEquals(ScreensaverKeyAction.ConsumeOnly,
            ScreensaverLogic.keyAction(
                showing = false, keyDown = true, isVolumeKey = false,
                swallowKeyUpPending = true, heldExitKeyRepeat = true))
    }

    @Test fun screensaverPreparePool() {
        val pool = ScreensaverLogic.preparePool(listOf(
            ssPoster("a"), ssPoster("b"), ssPoster("a"),
            ScreensaverPoster("c", "无图", ""),
            ScreensaverPoster("d", "空白", "  "),
        ))
        assertEquals(listOf("a", "b"), pool.map { it.key })
        // 上限截断
        val many = (1..100).map { ssPoster("k$it") }
        assertEquals(ScreensaverLogic.MAX_POOL,
            ScreensaverLogic.preparePool(many).size)
        assertTrue(ScreensaverLogic.preparePool(emptyList()).isEmpty())
    }

    @Test fun screensaverPickWallFillsAndAvoidsAdjacentRepeat() {
        val pool = (1..30).map { ssPoster("k$it") }
        val wall = ScreensaverLogic.pickWall(
            pool, 24, kotlin.random.Random(42))
        assertEquals(24, wall.size)
        // 池子够大时墙上不重复
        assertEquals(24, wall.map { it.key }.distinct().size)
        // 池子比格子少：循环补位铺满，相邻格不重复同一张
        val small = (1..4).map { ssPoster("s$it") }
        val filled = ScreensaverLogic.pickWall(
            small, 18, kotlin.random.Random(7))
        assertEquals(18, filled.size)
        for (i in 1 until filled.size) {
            assertTrue(filled[i].key != filled[i - 1].key)
        }
        // 只有 1 张也铺满（无可避，只能重复）；空池/零格返回空
        assertEquals(6, ScreensaverLogic.pickWall(
            listOf(ssPoster("only")), 6, kotlin.random.Random(1)).size)
        assertTrue(ScreensaverLogic.pickWall(
            emptyList(), 6, kotlin.random.Random(1)).isEmpty())
        assertTrue(ScreensaverLogic.pickWall(
            pool, 0, kotlin.random.Random(1)).isEmpty())
    }

    @Test fun screensaverPickReplacementsPrefersFreshPosters() {
        val pool = (1..20).map { ssPoster("k$it") }
        val wall = pool.take(12)
        val replacements = ScreensaverLogic.pickReplacements(
            wall, pool, 3, kotlin.random.Random(3))
        assertEquals(3, replacements.size)
        // 格子互不相同、下标合法
        assertEquals(3, replacements.map { it.first }.distinct().size)
        assertTrue(replacements.all { it.first in wall.indices })
        // 新海报都是墙上原本没有的，且彼此不重复
        val wallKeys = wall.map { it.key }.toSet()
        assertTrue(replacements.all { it.second.key !in wallKeys })
        assertEquals(3, replacements.map { it.second.key }
            .distinct().size)
        // 池子只有墙上这些时：换上的与该格原图不同
        val samePool = ScreensaverLogic.pickReplacements(
            wall, wall, 4, kotlin.random.Random(5))
        assertTrue(samePool.all {
            it.second.key != wall[it.first].key })
        // 池子 1 张/墙空/换 0 格：不换
        assertTrue(ScreensaverLogic.pickReplacements(
            wall, listOf(ssPoster("x")), 3,
            kotlin.random.Random(1)).isEmpty())
        assertTrue(ScreensaverLogic.pickReplacements(
            emptyList(), pool, 3, kotlin.random.Random(1)).isEmpty())
        assertTrue(ScreensaverLogic.pickReplacements(
            wall, pool, 0, kotlin.random.Random(1)).isEmpty())
    }

    @Test fun screensaverFeaturedIndexWraps() {
        assertEquals(0, ScreensaverLogic.featuredIndex(12, 0))
        assertEquals(5, ScreensaverLogic.featuredIndex(12, 5))
        assertEquals(0, ScreensaverLogic.featuredIndex(12, 12))
        assertEquals(1, ScreensaverLogic.featuredIndex(12, 25))
        assertEquals(-1, ScreensaverLogic.featuredIndex(0, 3))
    }

    @Test fun screensaverWallGeometry() {
        // TV 约 960dp 宽得 6 列；手机竖屏 3 列、横屏 5 列；夹 3..8
        assertEquals(6, ScreensaverLogic.columnsFor(960))
        assertEquals(3, ScreensaverLogic.columnsFor(400))
        assertEquals(5, ScreensaverLogic.columnsFor(800))
        assertEquals(3, ScreensaverLogic.columnsFor(100))
        assertEquals(8, ScreensaverLogic.columnsFor(3000))
        // 行数铺满高度再多一行藏漂移边缘，至少 2 行
        assertTrue(ScreensaverLogic.rowsFor(960, 540) >= 3)
        assertEquals(2, ScreensaverLogic.rowsFor(0, 0))
        assertEquals(
            ScreensaverLogic.columnsFor(960) *
                ScreensaverLogic.rowsFor(960, 540),
            ScreensaverLogic.cellCount(960, 540))
    }

    @Test fun screensaverLowPerformanceDegradation() {
        // 跟随动画增强：开=漂移+快轮播+淡入，关=静态慢轮播直接换
        assertEquals(true, ScreensaverLogic.driftEnabled(true))
        assertEquals(false, ScreensaverLogic.driftEnabled(false))
        assertTrue(ScreensaverLogic.rotateIntervalMs(false) >
            ScreensaverLogic.rotateIntervalMs(true))
        assertEquals(0, ScreensaverLogic.crossfadeMs(false))
        assertTrue(ScreensaverLogic.crossfadeMs(true) > 0)
        assertTrue(ScreensaverLogic.replacementsPerTick(true) >=
            ScreensaverLogic.replacementsPerTick(false))
    }

    @Test fun screensaverClockAndDateFormat() {
        assertEquals("21:05", ScreensaverLogic.formatClock(21, 5))
        assertEquals("00:00", ScreensaverLogic.formatClock(0, 0))
        assertEquals("09:30", ScreensaverLogic.formatClock(9, 30))
        // 越界收敛不崩
        assertEquals("23:59", ScreensaverLogic.formatClock(99, 99))
        assertEquals("12月31日 星期四",
            ScreensaverLogic.formatDate(12, 31, 4))
        assertEquals("1月1日 星期一",
            ScreensaverLogic.formatDate(1, 1, 1))
        assertEquals("6月15日 星期日",
            ScreensaverLogic.formatDate(6, 15, 7))
        // 精选信息行缺项省略
        assertEquals("2024  ·  ★ 8.5", ScreensaverLogic.metaLine(
            ssPoster("a", year = 2024, rating = 8.5)))
        assertEquals("2024", ScreensaverLogic.metaLine(
            ssPoster("a", year = 2024)))
        assertEquals("", ScreensaverLogic.metaLine(ssPoster("a")))
    }

    @Test fun collectionLibraryTypesAndQueryParams() {
        // 合集库只查 BoxSet，其它库保持电影/剧集/视频
        assertTrue(CollectionLogic.isCollectionLibrary("boxsets"))
        assertTrue(CollectionLogic.isCollectionLibrary("BoxSets"))
        assertFalse(CollectionLogic.isCollectionLibrary("movies"))
        assertFalse(CollectionLogic.isCollectionLibrary(null))
        assertEquals(listOf("BoxSet"),
            CollectionLogic.includeTypesForLibrary("boxsets"))
        assertEquals(listOf("Movie", "Series", "Video"),
            CollectionLogic.includeTypesForLibrary("movies"))
        assertEquals(listOf("Movie", "Series", "Video"),
            CollectionLogic.includeTypesForLibrary(null))
        // 合集库分页查询参数：ParentId + BoxSet + ChildCount
        val libParams = LibraryQuery(
            includeItemTypes = CollectionLogic
                .includeTypesForLibrary("boxsets"))
            .queryParams("boxlib", 0, 60)
        assertEquals("BoxSet", libParams["IncludeItemTypes"])
        assertEquals("Overview,ChildCount", libParams["Fields"])
        // 全部合集查询：递归找 BoxSet、按名称排序
        val allParams = CollectionLogic.collectionsQueryParams(60)
        assertEquals("true", allParams["Recursive"])
        assertEquals("BoxSet", allParams["IncludeItemTypes"])
        assertEquals("SortName", allParams["SortBy"])
        // 子条目查询：ParentId 直接子条目、不递归（防剧集展开成集）、
        // 带 MediaSources 供主按钮直接播放
        val childParams = CollectionLogic.childrenQueryParams("c1")
        assertEquals("c1", childParams["ParentId"])
        assertEquals("false", childParams["Recursive"])
        assertTrue(childParams["IncludeItemTypes"]!!
            .contains("Movie"))
        assertTrue(childParams["IncludeItemTypes"]!!
            .contains("Series"))
        assertTrue(childParams["Fields"]!!.contains("MediaSources"))
        assertTrue(CollectionLogic.toQueryString(childParams)
            .contains("ParentId=c1&Recursive=false"))
    }

    @Test fun collectionChildrenSortByYearAndSummary() {
        fun item(id: String, type: String = "Movie", year: Int? = null,
                 name: String = id) = MediaItem(
            id = id, name = name, type = type, productionYear = year)
        val sorted = CollectionLogic.sortChildren(listOf(
            item("m3", year = 2011, name = "第三部"),
            item("m1", year = 2001, name = "第一部"),
            item("s1", type = "Series", year = 2005, name = "Z剧集版"),
            item("m2", year = 2005, name = "A第二部"),
            item("m1", year = 2001, name = "重复"),
            item("x1", type = "Audio", year = 1999),
            item("", year = 1990),
            item("m9", name = "无年份"),
        ))
        // 年份升序、无年份最后；同年按名称；去重、过滤音频/空 id
        assertEquals(listOf("m1", "m2", "s1", "m3", "m9"),
            sorted.map { it.id })
        assertEquals("共 5 部  ·  2001–2011",
            CollectionLogic.summary(sorted))
        assertEquals("共 1 部  ·  2001",
            CollectionLogic.summary(listOf(item("a", year = 2001))))
        assertEquals("共 1 部",
            CollectionLogic.summary(listOf(item("a"))))
        // 空合集不报错、概要为空串
        assertTrue(CollectionLogic.sortChildren(emptyList()).isEmpty())
        assertEquals("", CollectionLogic.summary(emptyList()))
    }

    @Test fun collectionPickPlayableAndButtonLabel() {
        fun movie(id: String, played: Boolean = false,
                  position: Long = 0) = MediaItem(
            id = id, name = "片$id", type = "Movie",
            played = played, playbackPositionTicks = position)
        // 优先看到一半的，其次第一部未看，全部看完回第一部
        assertEquals("m2", CollectionLogic.pickPlayable(listOf(
            movie("m1", played = true),
            movie("m2", position = 600_000_000L),
            movie("m3")))?.id)
        assertEquals("m2", CollectionLogic.pickPlayable(listOf(
            movie("m1", played = true), movie("m2")))?.id)
        assertEquals("m1", CollectionLogic.pickPlayable(listOf(
            movie("m1", played = true),
            movie("m2", played = true)))?.id)
        assertTrue(CollectionLogic.playButtonLabel(listOf(
            movie("m1", played = true),
            movie("m2", position = 600_000_000L)))!!
            .startsWith("▶ 继续播放《片m2》"))
        assertEquals("▶ 播放《片m1》",
            CollectionLogic.playButtonLabel(listOf(movie("m1"))))
        // 只有剧集的合集：主按钮打开第一部剧进详情
        val seriesOnly = listOf(MediaItem(
            id = "s1", name = "某剧", type = "Series"))
        assertEquals(null, CollectionLogic.pickPlayable(seriesOnly))
        assertEquals("s1", CollectionLogic.pickEntry(seriesOnly)?.id)
        assertEquals("▶ 打开《某剧》",
            CollectionLogic.playButtonLabel(seriesOnly))
        // 空合集无主按钮
        assertEquals(null, CollectionLogic.pickEntry(emptyList()))
        assertEquals(null, CollectionLogic.playButtonLabel(emptyList()))
    }

    @Test fun collectionCleanAggregateAndHiddenLibrary() {
        fun box(id: String, name: String, serverKey: String) = MediaItem(
            id = id, name = name, type = "BoxSet", serverKey = serverKey)
        val cleaned = CollectionLogic.cleanCollections(listOf(
            box("c2", "B合集", "srvA"),
            box("c1", "A合集", "srvA"),
            box("c1", "A合集重复", "srvA"),
            // 不同服务器同 id 是两个不同合集，都保留（来源角标区分）
            box("c1", "A合集", "srvB"),
            MediaItem(id = "m1", name = "电影", type = "Movie"),
            box("", "无id", "srvA"),
        ))
        assertEquals(listOf("srvA|c1", "srvB|c1", "srvA|c2"),
            cleaned.map { it.serverKey + "|" + it.id })
        // 隐藏了 srvA 合集库：srvA 合集不在首页，srvB 照常；
        // 没隐藏/无合集库入口时全部展示
        val libraries = listOf(
            LibraryView("boxlib", "合集", "boxsets", serverKey = "srvA"),
            LibraryView("movlib", "电影", "movies", serverKey = "srvB"))
        val hidden = listOf(
            LibraryVisibilityLogic.keyFor("srvA", "boxlib"))
        assertEquals(listOf("srvB|c1"),
            CollectionLogic.visibleCollections(cleaned, libraries, hidden)
                .map { it.serverKey + "|" + it.id })
        assertEquals(cleaned, CollectionLogic.visibleCollections(
            cleaned, libraries, emptyList()))
        assertEquals(cleaned, CollectionLogic.visibleCollections(
            cleaned, emptyList(), hidden))
        // 无合集服务器：空列表原样返回，不报错
        assertTrue(CollectionLogic.cleanCollections(emptyList()).isEmpty())
        assertTrue(CollectionLogic.visibleCollections(
            emptyList(), libraries, hidden).isEmpty())
    }

    @Test fun collectionHomeSectionConfigAndFeatured() {
        fun box(id: String) = MediaItem(
            id = id, name = id, type = "BoxSet",
            backdropImageTag = "tag-$id")
        fun movie(id: String) = MediaItem(
            id = id, name = id, type = "Movie")
        // 首页组装：合集板块在想看后、随机前；无合集不显示板块
        val sections = HomeLogic.assemble(
            resume = emptyList(), nextUp = emptyList(),
            favorites = listOf(movie("fav1")),
            random = listOf(movie("x1")),
            featured = emptyList(), libraryRows = emptyList(),
            globalLatest = listOf(movie("g1")),
            watchlist = listOf(movie("w1")),
            collections = listOf(box("c1"), box("c1")))
        assertEquals(
            listOf("favorites", "watchlist", "collections", "random",
                "latest"),
            sections.map { it.key })
        assertEquals("合集", sections[2].title)
        assertEquals(listOf("c1"), sections[2].items.map { it.id })
        assertTrue(HomeLogic.assemble(
            emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(),
            collections = emptyList()).isEmpty())
        // 合集不进精选轮播（有背景图也不进），收藏行可含合集
        val featured = HomeLogic.featuredItems(
            random = emptyList(),
            favorites = listOf(box("c1"), movie("m1")),
            latest = emptyList())
        assertEquals(listOf("m1"), featured.map { it.id })
        // 板块配置：默认含合集且可隐藏；旧配置自动补到想看后
        assertEquals("合集",
            HomeSectionConfigLogic.LABELS["collections"])
        val def = HomeSectionConfigLogic.parse(null)
        assertTrue(HomeSectionConfigLogic.isVisible(def, "collections"))
        val hidden = HomeSectionConfigLogic.toggle(def, "collections")
        assertFalse(HomeSectionConfigLogic.isVisible(
            hidden, "collections"))
        assertEquals(listOf("favorites"),
            HomeSectionConfigLogic.orderSections(
                listOf(HomeSection("favorites", "收藏", emptyList()),
                    HomeSection("collections", "合集", emptyList())),
                hidden).map { it.key })
    }

    @Test fun collectionCardSubtitleWatchlistAndQuickMenu() {
        val box = MediaItem(id = "c1", name = "系列合集", type = "BoxSet",
            childCount = 9, unplayedItemCount = 3)
        assertTrue(box.isCollection)
        assertFalse(box.isPlayable)
        assertEquals("合集  ·  共 9 部  ·  未看 3 部",
            CollectionLogic.cardSubtitle(box))
        // 服务器没给部数时只显示「合集」，不硬凑
        assertEquals("合集", CollectionLogic.cardSubtitle(
            box.copy(childCount = null, unplayedItemCount = null)))
        assertEquals(null, CollectionLogic.cardSubtitle(
            MediaItem(id = "m1", name = "电影", type = "Movie")))
        // 合集可加想看/收藏，长按菜单不给下载与标记已看
        assertTrue(WatchlistLogic.canAdd(box))
        assertEquals("BoxSet",
            WatchlistLogic.entryFor(box, "srvA")?.type)
        assertFalse(QuickMenuLogic.canDownload(box))
        assertFalse(QuickMenuLogic.canTogglePlayed(box))
        assertEquals("合集", SearchLogic.typeLabel("BoxSet"))
        assertEquals("合集", HomeLogic.libraryTypeLabel("boxsets"))
    }

    @Test fun homeCacheLogic() {
        // 无缓存才显示骨架屏；有缓存瞬间显示、后台刷新
        assertTrue(HomeCacheLogic.showSkeleton(false))
        assertFalse(HomeCacheLogic.showSkeleton(true))
        // 新鲜期内不重复拉，过期/手动重试/无缓存才拉
        assertFalse(HomeCacheLogic.shouldRefresh(true, 0, false))
        assertFalse(HomeCacheLogic.shouldRefresh(
            true, HomeCacheLogic.FRESH_MS - 1, false))
        assertTrue(HomeCacheLogic.shouldRefresh(
            true, HomeCacheLogic.FRESH_MS, false))
        assertTrue(HomeCacheLogic.shouldRefresh(true, 0, true))
        assertTrue(HomeCacheLogic.shouldRefresh(false, 0, false))
        // 键与顺序无关；切服务器/聚合/隐藏/想看变化键都变
        val base = HomeCacheLogic.cacheKey(
            listOf("b", "a"), true, listOf("l1"), listOf("r1"),
            listOf("w1"))
        assertEquals(base, HomeCacheLogic.cacheKey(
            listOf("a", "b"), true, listOf("l1"), listOf("r1"),
            listOf("w1")))
        assertTrue(base != HomeCacheLogic.cacheKey(
            listOf("a"), true, listOf("l1"), listOf("r1"), listOf("w1")))
        assertTrue(base != HomeCacheLogic.cacheKey(
            listOf("a", "b"), false, listOf("l1"), listOf("r1"),
            listOf("w1")))
        assertTrue(base != HomeCacheLogic.cacheKey(
            listOf("a", "b"), true, emptyList(), listOf("r1"),
            listOf("w1")))
        // 快照存取：键不符视为无缓存；本页增删同步进快照
        HomeCacheStore.clear()
        val snap = HomeSnapshot(emptyList(),
            listOf(HomeSection("resume", "继续观看", emptyList())),
            emptyList(), emptyMap(), 1000L)
        HomeCacheStore.put(base, snap)
        assertEquals(snap, HomeCacheStore.get(base))
        assertEquals(null, HomeCacheStore.get("other"))
        HomeCacheStore.updateSections(base, emptyList())
        assertEquals(emptyList<HomeSection>(),
            HomeCacheStore.get(base)?.sections)
        HomeCacheStore.clear()
        assertEquals(null, HomeCacheStore.get(base))
    }

    @Test fun pageCacheLogic() {
        // 易变数据新鲜期短、列表/搜索稍长，过期必刷新，手动强制
        assertTrue(PageCacheLogic.VOLATILE_FRESH_MS <
            PageCacheLogic.LIBRARY_ITEMS_FRESH_MS)
        assertFalse(PageCacheLogic.shouldRefresh(
            true, 1000, PageCacheLogic.VOLATILE_FRESH_MS, false))
        assertTrue(PageCacheLogic.shouldRefresh(
            true, PageCacheLogic.VOLATILE_FRESH_MS,
            PageCacheLogic.VOLATILE_FRESH_MS, false))
        assertTrue(PageCacheLogic.shouldRefresh(
            true, 0, PageCacheLogic.SEARCH_FRESH_MS, true))
        assertTrue(PageCacheLogic.shouldRefresh(
            false, 0, PageCacheLogic.SEARCH_FRESH_MS, false))
        PageCacheStore.clear()
        PageCacheStore.put("k1", "v1", 100L)
        assertEquals("v1" to 100L, PageCacheStore.get<String>("k1"))
        assertEquals(null, PageCacheStore.get<String>("k2"))
        PageCacheStore.clear()
    }

    @Test fun moviePilotLogic() {
        assertEquals("http://192.168.1.10:3000",
            MoviePilotLogic.normalizeBaseUrl("192.168.1.10:3000/"))
        assertEquals(null, MoviePilotLogic.validate(
            MoviePilotConfig("http://nas:3000", "key")))
        assertTrue(MoviePilotLogic.validate(
            MoviePilotConfig("", "key")) != null)
        // 信封与直接数组两种响应都解析
        val media = MoviePilotLogic.parseMedia(MoviePilotLogic.unwrapArray(
            """{"success":true,"data":[{"tmdb_id":1,"title":"片","year":"2024","type":"电影","poster_path":"/a.jpg","exist":true}]}"""))
        assertEquals(1, media.size)
        assertTrue(media[0].inLibrary)
        val torrents = MoviePilotLogic.parseTorrents(
            MoviePilotLogic.unwrapArray(
                """[{"torrent_info":{"title":"T","site_name":"站","size":1073741824,"seeders":9,"downloadvolumefactor":0},"media_info":{"tmdb_id":1}}]"""))
        assertEquals(1, torrents.size)
        assertTrue(torrents[0].free)
        assertEquals("1.0 GB", MoviePilotLogic.formatSize(1073741824))
        val tasks = MoviePilotLogic.parseDownloads(
            MoviePilotLogic.unwrapArray(
                """[{"hash":"abc","title":"T","progress":42.0,"size":100}]"""))
        assertEquals(0.42, tasks[0].progress, 0.001)
        assertEquals("等待资源", MoviePilotLogic.subscribeStateText("R"))
        // v3 搜资源：原生 ID + media_source 必填，类型 movie/tv（缺参 422）
        val tv = MoviePilotLogic.parseMedia(MoviePilotLogic.unwrapArray(
            """[{"tmdb_id":85995,"title":"爆笑虫子","year":"2018","type":"电视剧"}]"""))[0]
        assertEquals("电视剧", tv.type)
        assertEquals(
            "/api/v1/search/media/85995?media_source=themoviedb&mtype=tv",
            MoviePilotLogic.searchTorrentsPath(tv))
        assertEquals("电影", media[0].type)
        assertEquals(
            "/api/v1/search/media/1?media_source=themoviedb&mtype=movie",
            MoviePilotLogic.searchTorrentsPath(media[0]))
        // 盗梦空间是电影、年份完整日期只显四位年
        val inception = MoviePilotLogic.parseMedia(
            MoviePilotLogic.unwrapArray(
                """[{"tmdb_id":27205,"title":"盗梦空间","year":"2010-07-16","type":"电影"}]"""))[0]
        assertEquals("电影", inception.type)
        assertEquals("2010", inception.year)
        val payload = MoviePilotLogic.subscribePayload(inception)
        assertEquals("themoviedb", payload.getString("media_source"))
        assertEquals("27205", payload.getString("media_id"))
        assertEquals("电影", payload.getString("type"))
        // 库里已有：搜索结果不带 exist，逐条调 mediaserver/exists
        val existsPath = MoviePilotLogic.libraryExistsPath(inception)
        assertTrue(existsPath.startsWith("/api/v1/mediaserver/exists?"))
        assertTrue(existsPath.contains("media_source=themoviedb"))
        assertTrue(existsPath.contains("media_id=27205"))
        assertTrue(existsPath.contains("tmdbid=27205"))
        assertTrue(existsPath.contains("mtype=movie"))
        assertTrue(MoviePilotLogic.parseLibraryExists(
            """{"success":true,"data":{"item":{"id":"emby-1","title":"盗梦空间"}}}"""))
        assertFalse(MoviePilotLogic.parseLibraryExists(
            """{"success":true,"data":{"item":{}}}"""))
        assertFalse(MoviePilotLogic.parseLibraryExists(
            """{"success":true,"data":{"item":null}}"""))
        assertTrue(MoviePilotLogic.parseLibraryExists(
            """{"success":true,"data":{"exist":true}}"""))
        // exist 字段形态容错（对象/字符串）
        val existObj = MoviePilotLogic.parseMedia(
            MoviePilotLogic.unwrapArray(
                """[{"tmdb_id":2,"title":"乙","type":"电影","exist":{"server":"Emby"}}]"""))[0]
        assertTrue(existObj.inLibrary)
    }

    @Test fun subtitleAlignOffsetAndDrift() {
        // 参考轨：每 4 秒一句，共 200 句
        val reference = (0 until 200).map { i ->
            SubtitleCue(i * 4000L + 1000, i * 4000L + 3000, "ref $i")
        }
        // 目标轨整体晚 2.5 秒（需提前校正 offset=-2500）
        val shifted = reference.map {
            it.copy(startMs = it.startMs + 2500, endMs = it.endMs + 2500)
        }
        val offsetResult = SubtitleAlignLogic.align(reference, shifted)
        assertTrue(offsetResult.applied)
        assertTrue(offsetResult.matchPercent >= 95)
        assertTrue(kotlin.math.abs(offsetResult.offsetMs + 2500) < 200)
        // 漂移：25fps 字幕配 23.976 片源，目标时刻 = 参考 / 0.95904
        val drifted = reference.map {
            it.copy(
                startMs = (it.startMs / 0.95904).toLong(),
                endMs = (it.endMs / 0.95904).toLong())
        }
        val driftResult = SubtitleAlignLogic.align(reference, drifted)
        assertTrue(driftResult.applied)
        assertTrue(kotlin.math.abs(driftResult.slope - 0.95904) < 0.002)
        val corrected = SubtitleAlignLogic.applyTo(drifted, driftResult)
        assertTrue(kotlin.math.abs(
            corrected.last().startMs - reference.last().startMs) < 600)
    }

    @Test fun subtitleAlignRejectsMismatch() {
        val reference = (0 until 200).map { i ->
            SubtitleCue(i * 4000L + 1000, i * 4000L + 3000, "ref $i")
        }
        // 完全不同节奏的字幕（错集）：匹配度不够不套用
        val wrong = (0 until 200).map { i ->
            SubtitleCue(i * 6100L + 1700, i * 6100L + 3900, "wrong $i")
        }
        val result = SubtitleAlignLogic.align(reference, wrong)
        assertFalse(result.applied)
        // cue 太少不套用
        assertFalse(SubtitleAlignLogic.align(
            reference.take(5), reference.take(5)).applied)
        // SRT 写出可再解析往返
        val srt = SubtitleAlignLogic.toSrt(reference.take(3))
        val parsed = SubtitleParser.parse(srt, "srt")
        assertEquals(3, parsed.size)
        assertEquals(reference[1].startMs, parsed[1].startMs)
    }

    @Test fun pairingCryptoRoundTripAndPayload() {
        val tvKeys = PairingCrypto.generateKeyPair()
        val phoneKeys = PairingCrypto.generateKeyPair()
        val tvPk = PairingCrypto.exportPublicKey(tvKeys)
        val plain = """{"type":"server","serverUrl":"192.168.1.10:8096","userName":"wei","password":"secret","displayName":"家里"}"""
        val (phonePk, iv, ciphertext) = PairingCrypto.encrypt(
            phoneKeys, "pair123", "123456", tvPk, plain)
        val decrypted = PairingCrypto.decrypt(
            tvKeys, "pair123", "123456", phonePk, iv, ciphertext)
        assertEquals(plain, decrypted)
        // 6 位码不对解不开
        assertTrue(runCatching {
            PairingCrypto.decrypt(tvKeys, "pair123", "654321",
                phonePk, iv, ciphertext)
        }.isFailure)
        val payload = PairingLogic.parsePayload(decrypted)
        assertTrue(payload is PairPayload.Server)
        assertEquals("http://192.168.1.10:8096",
            (payload as PairPayload.Server).serverUrl)
        assertEquals("家里", payload.displayName)
        // 设置白名单：未知键/非法值剔除
        val settings = PairingLogic.parsePayload(
            """{"type":"settings","settings":{"interfaceStyle":"TrueGlass","autoPlayNext":true,"evil":"x","themeMode":"Bad","qualityWifiMbps":999}}""")
        assertTrue(settings is PairPayload.Settings)
        val values = (settings as PairPayload.Settings).values
        assertEquals("TrueGlass", values["interfaceStyle"])
        assertEquals(true, values["autoPlayNext"])
        assertFalse(values.containsKey("evil"))
        assertFalse(values.containsKey("themeMode"))
        assertFalse(values.containsKey("qualityWifiMbps"))
        assertTrue(PairingLogic.isValidCode("012345"))
        assertFalse(PairingLogic.isValidCode("12345"))
        assertTrue(PairingLogic.qrContent("https://sync.example.com", "abc", "pk")
            .contains("/pair?pair=abc&pk=pk"))
    }

    @Test fun qualityLogic() {
        assertEquals("原画", QualityLogic.label(0))
        assertEquals("10 Mbps", QualityLogic.label(10))
        assertEquals(0, QualityLogic.normalizeMbps(7))
        assertEquals(0, QualityLogic.defaultMbps(
            QualityLogic.NetworkKind.Wifi, 0, 10))
        assertEquals(10, QualityLogic.defaultMbps(
            QualityLogic.NetworkKind.Mobile, 0, 10))
        assertEquals(10, QualityLogic.defaultMbps(
            QualityLogic.NetworkKind.Unknown, 0, 10))
        assertFalse(QualityLogic.needsTranscode(0, 100_000_000))
        assertFalse(QualityLogic.needsTranscode(20, 15_000_000))
        assertTrue(QualityLogic.needsTranscode(20, 40_000_000))
        assertTrue(QualityLogic.needsTranscode(20, null))
        assertEquals(20_000_000, QualityLogic.maxStreamingBitrate(20))
        assertEquals(80, QualityLogic.nextMbps(0))
        assertEquals(0, QualityLogic.nextMbps(2))
        assertTrue(NetworkIdentityLogic.isCleartext("192.168.1.10:8096"))
        assertFalse(NetworkIdentityLogic.isCleartext("https://nas.example.com"))
        assertEquals("MyTV", NetworkIdentityLogic.sanitize(" My\"TV\n "))
    }

    @Test fun reportQueueLogic() {
        fun entry(kind: String, pos: Long, at: Long = 1000) =
            ReportQueueEntry("acc|1", "item1", "src1", pos,
                "sess1", "DirectPlay", kind, at)
        var queue = ReportQueueLogic.enqueue(
            emptyList(), entry("progress", 100), 1000)
        // 同条目同类只留最新
        queue = ReportQueueLogic.enqueue(queue, entry("progress", 200), 1000)
        assertEquals(1, queue.size)
        assertEquals(200L, queue[0].positionTicks)
        // stopped 覆盖未补的 progress
        queue = ReportQueueLogic.enqueue(queue, entry("stopped", 300), 1000)
        assertEquals(1, queue.size)
        assertEquals("stopped", queue[0].kind)
        // markPlayed 独立保留
        queue = ReportQueueLogic.enqueue(
            queue, entry("markPlayed", 300), 1000)
        assertEquals(2, queue.size)
        // 编解码往返 + 坏数据容错
        val decoded = ReportQueueLogic.decode(
            ReportQueueLogic.encode(queue))
        assertEquals(queue, decoded)
        assertTrue(ReportQueueLogic.decode("not json").isEmpty())
        // 超龄丢弃
        val old = entry("progress", 1, at = 0)
        assertTrue(ReportQueueLogic.prune(
            listOf(old), ReportQueueLogic.MAX_AGE_MS + 1).isEmpty())
        // 退避递增封顶
        assertEquals(60_000L, ReportQueueLogic.backoffMs(0))
        assertTrue(ReportQueueLogic.backoffMs(3) >
            ReportQueueLogic.backoffMs(1))
        assertEquals(3600_000L, ReportQueueLogic.backoffMs(20))
    }

    @Test fun imageExportLogic() {
        assertEquals("LumePlayer_流浪地球_20270102_120000.png",
            ImageExportLogic.fileName("流浪地球",
                java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
                    java.util.Locale.US).parse("20270102_120000")!!.time))
        assertEquals("a_b", ImageExportLogic.sanitizeTitle("a/b"))
        assertEquals("LumePlayer", ImageExportLogic.sanitizeTitle("///"))
        assertTrue(ImageExportLogic.truncateOverview(
            "x".repeat(1000)).length <= 601)
        assertEquals("短简介", ImageExportLogic.truncateOverview("短简介"))
    }

    @Test fun bufferTierScaling() {
        val base = PlaybackTuningLogic.mpvCache(8L * 1024 * 1024 * 1024)
        assertEquals(base, PlaybackTuningLogic.scaleMpvCache(base, 1))
        assertTrue(PlaybackTuningLogic.scaleMpvCache(base, 0)
            .demuxerMaxBytes < base.demuxerMaxBytes)
        assertTrue(PlaybackTuningLogic.scaleMpvCache(base, 2)
            .demuxerMaxBytes > base.demuxerMaxBytes)
        val dv = PlaybackTuningLogic.dvBuffer(true)
        assertEquals(dv, PlaybackTuningLogic.scaleDvBuffer(dv, 1))
        assertTrue(PlaybackTuningLogic.scaleDvBuffer(dv, 2)
            .maxBufferMs > dv.maxBufferMs)
    }

    @Test fun serverAddressLogic() {
        // 写全地址解析（含中文冒号）
        val p = ServerAddressLogic.parse("https://example.com：5443/emby")
        assertEquals("https", p.scheme)
        assertEquals("example.com", p.host)
        assertEquals(5443, p.port)
        assertEquals("/emby", p.path)
        // 自动：域名优先 https（443 不写端口），不通试 http:8096
        assertEquals(listOf("https://example.com",
            "http://example.com:8096"),
            ServerAddressLogic.candidates("example.com"))
        // 自动：本地/IP 优先 http:8096，不通试 https:8920
        assertEquals(listOf("http://192.168.1.10:8096",
            "https://192.168.1.10:8920"),
            ServerAddressLogic.candidates("192.168.1.10"))
        assertEquals(listOf("http://nas.local:8096",
            "https://nas.local:8920"),
            ServerAddressLogic.candidates("nas.local"))
        // 手选协议先试选的，端口框优先
        assertEquals(listOf("https://example.com:5443",
            "http://example.com:5443"),
            ServerAddressLogic.candidates("example.com", "https", "5443"))
        assertEquals(listOf("http://example.com:8096",
            "https://example.com"),
            ServerAddressLogic.candidates("example.com", "http", ""))
        // 写全协议尊重所写，不回退
        assertEquals(listOf("https://example.com:5443"),
            ServerAddressLogic.candidates("https://example.com：5443"))
        assertTrue(ServerAddressLogic.isLocalHost("10.0.0.5"))
        assertTrue(!ServerAddressLogic.isLocalHost("8.8.8.8"))
    }
}
