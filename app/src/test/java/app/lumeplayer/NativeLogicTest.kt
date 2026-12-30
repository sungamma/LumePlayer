package app.lumeplayer

import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaStream
import app.lumeplayer.data.SeriesLogic
import app.lumeplayer.data.Ticks
import app.lumeplayer.data.UpdateManager
import app.lumeplayer.player.EngineKind
import app.lumeplayer.player.EngineSelector
import app.lumeplayer.player.SubtitleLogic
import app.lumeplayer.player.TrackOption
import app.lumeplayer.player.TrackSelectionLogic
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
}
