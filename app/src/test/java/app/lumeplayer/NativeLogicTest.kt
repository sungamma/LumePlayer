package app.lumeplayer

import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.MediaStream
import app.lumeplayer.data.Ticks
import app.lumeplayer.data.UpdateManager
import app.lumeplayer.player.EngineKind
import app.lumeplayer.player.EngineSelector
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
}
