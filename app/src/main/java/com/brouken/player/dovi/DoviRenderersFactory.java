/*
 * Ported from DV Player (JustPlayerDV) by imperatore31, an unofficial fork of
 * Just (Video) Player by Marcel Dopita: https://github.com/imperatore31/JustPlayerDV
 * Original code is dedicated to the public domain under the Unlicense.
 * Audio-specific parts (speaker stereo mix / virtual surround) were removed in this port;
 * the Dolby Vision decoder-selection logic is unchanged.
 */
package com.brouken.player.dovi;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.MediaCrypto;
import android.media.AudioFormat;
import android.media.MediaFormat;
import android.os.Handler;

import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import androidx.media3.exoplayer.audio.AudioCapabilities;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;


import java.util.ArrayList;
import java.util.List;

/**
 * {@link DefaultRenderersFactory} whose video renderer prefers the Dolby Vision decoder for Dolby
 * Vision content even when the decoder declares lower capabilities than the video.
 *
 * <p>Since Media3 1.12, Dolby Vision decoders that don't declare support for the level, size or
 * frame rate of a video are skipped in favour of the plain HEVC decoder. Many phones and tablets
 * declare Dolby Vision profile 8 only up to FHD (e.g. Lenovo Tab P12 Pro: "P8 FHD 30") while they
 * play UHD Dolby Vision fine, so with Media3 1.12 every 4K Dolby Vision video lost Dolby Vision and
 * was played as HDR10. This restores the Media3 1.11 behaviour: decoders are ordered by functional
 * support (MIME type and profile), with the Dolby Vision decoders first.
 */
// LumePlayer 修改：父类由 DefaultRenderersFactory 改为 NextLib 的 NextRenderersFactory，
// 启用 FFmpeg 扩展渲染器，硬件不支持 TrueHD/DTS 等音轨时由 FFmpeg 软件解码兜底；
// 杜比视界视频解码器选择逻辑不变。
public class DoviRenderersFactory extends NextRenderersFactory {

    /** MIME type the last video decoder was configured with, for diagnostics. */
    @Nullable
    private static volatile String lastVideoCodecMimeType;
    /** Whether the last video decoder was configured with the HEVC HDR10+ profile. */
    private static volatile boolean lastHdr10PlusProfileSet;

    private final boolean tunnelingEnabled;
    private final boolean audioPassthrough;

    /**
     * Returns the MIME type the last video decoder was configured with, e.g. video/dolby-vision or
     * video/hevc: the same decoder name can serve both on some devices.
     */
    @Nullable
    public static String getLastVideoCodecMimeType() {
        return lastVideoCodecMimeType;
    }

    public static boolean wasHdr10PlusProfileSet() {
        return lastHdr10PlusProfileSet;
    }

    public DoviRenderersFactory(Context context, boolean tunnelingEnabled) {
        this(context, tunnelingEnabled, false);
    }

    public DoviRenderersFactory(Context context, boolean tunnelingEnabled,
                                boolean audioPassthrough) {
        this(context, tunnelingEnabled, audioPassthrough, true);
    }

    public DoviRenderersFactory(Context context, boolean tunnelingEnabled,
                                boolean audioPassthrough,
                                boolean preferHardwareDecode) {
        super(context);
        this.audioPassthrough = audioPassthrough;
        // 优先硬解：EXTENSION_RENDERER_MODE_ON 硬件解码优先、
        // FFmpeg 扩展仅作兜底，不影响杜比视界走硬件解码器；
        // 关时 PREFER 扩展（软件）解码优先，个别片子硬解花屏时用。
        setExtensionRendererMode(preferHardwareDecode
                ? EXTENSION_RENDERER_MODE_ON
                : EXTENSION_RENDERER_MODE_PREFER);
        this.tunnelingEnabled = tunnelingEnabled;
    }

    /**
     * A9 音频直通开关：开时走默认 AudioSink，Media3 按设备/HDMI
     * 报告的 AudioCapabilities 决定直通，设备不支持的编码自动
     * 回退解码器（含 NextLib FFmpeg 兜底）出声，不会无声；
     * 关时把能力收窄到仅 PCM，强制本机解码，避免电视误报
     * 支持直通却不出声。
     */
    @Override
    protected AudioSink buildAudioSink(Context context,
                                       boolean enableFloatOutput,
                                       boolean enableAudioTrackPlaybackParams) {
        if (audioPassthrough) {
            return super.buildAudioSink(context, enableFloatOutput,
                    enableAudioTrackPlaybackParams);
        }
        return new DefaultAudioSink.Builder(context)
                .setAudioCapabilities(new AudioCapabilities(
                        new int[]{AudioFormat.ENCODING_PCM_16BIT}, 8))
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(
                        enableAudioTrackPlaybackParams)
                .build();
    }

    @Override
    protected void buildVideoRenderers(Context context, int extensionRendererMode,
                                       MediaCodecSelector mediaCodecSelector, boolean enableDecoderFallback,
                                       Handler eventHandler, VideoRendererEventListener eventListener,
                                       long allowedVideoJoiningTimeMs, ArrayList<Renderer> out) {
        // New player: forget the decoder of the previous one (diagnostics, HDR badge)
        lastVideoCodecMimeType = null;
        lastHdr10PlusProfileSet = false;
        final int start = out.size();
        super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
                eventHandler, eventListener, allowedVideoJoiningTimeMs, out);
        if (tunnelingEnabled) {
            // Keep the default behaviour with tunneling, which needs tunneling capable decoders.
            return;
        }
        for (int i = start; i < out.size(); i++) {
            if (out.get(i).getClass() == MediaCodecVideoRenderer.class) {
                // Same configuration as DefaultRenderersFactory (with its default thresholds).
                final MediaCodecVideoRenderer.Builder builder = new MediaCodecVideoRenderer.Builder(context)
                        .setCodecAdapterFactory(getCodecAdapterFactory())
                        .setMediaCodecSelector(mediaCodecSelector)
                        .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                        .setEnableDecoderFallback(enableDecoderFallback)
                        .setEventHandler(eventHandler)
                        .setEventListener(eventListener)
                        .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY);
                out.set(i, new DoviVideoRenderer(builder, context));
                break;
            }
        }
    }

    static final class DoviVideoRenderer extends MediaCodecVideoRenderer {

        private final Context context;

        DoviVideoRenderer(MediaCodecVideoRenderer.Builder builder, Context context) {
            super(builder);
            this.context = context.getApplicationContext();
        }

        @Override
        protected void onCodecInitialized(String name, MediaCodecAdapter.Configuration configuration,
                                          long initializedTimestampMs, long initializationDurationMs) {
            lastVideoCodecMimeType = configuration.codecInfo.codecMimeType;
            super.onCodecInitialized(name, configuration, initializedTimestampMs, initializationDurationMs);
        }

        @Override
        protected MediaCodecAdapter.Configuration getMediaCodecConfiguration(
                MediaCodecInfo codecInfo, Format format, @Nullable MediaCrypto crypto, float codecOperatingRate) {
            final MediaCodecAdapter.Configuration configuration =
                    super.getMediaCodecConfiguration(codecInfo, format, crypto, codecOperatingRate);
            lastHdr10PlusProfileSet = false;
            if (DoviConvertingExtractorsFactory.isHdr10PlusFormat(format) && declaresHdr10PlusProfile(codecInfo)) {
                // Dolby Vision converted to HDR10+: tell the decoder to expect in-band HDR10+ metadata
                configuration.mediaFormat.setInteger(MediaFormat.KEY_PROFILE,
                        DoviDeviceSupport.HEVC_PROFILE_MAIN10_HDR10_PLUS);
                lastHdr10PlusProfileSet = true;
            }
            return configuration;
        }

        private static boolean declaresHdr10PlusProfile(MediaCodecInfo codecInfo) {
            for (android.media.MediaCodecInfo.CodecProfileLevel profileLevel : codecInfo.getProfileLevels()) {
                if (profileLevel.profile == DoviDeviceSupport.HEVC_PROFILE_MAIN10_HDR10_PLUS) {
                    return true;
                }
            }
            return false;
        }

        @Override
        protected List<MediaCodecInfo> getDecoderInfos(MediaCodecSelector mediaCodecSelector, Format format,
                                                       boolean requiresSecureDecoder)
                throws MediaCodecUtil.DecoderQueryException {
            if (MimeTypes.VIDEO_DOLBY_VISION.equals(format.sampleMimeType)
                    && DoviDeviceSupport.isDisplayDolbyVision(context)) {
                final List<MediaCodecInfo> decoderInfos = MediaCodecUtil.getDecoderInfosSoftMatch(
                        mediaCodecSelector, format, requiresSecureDecoder, /* requiresTunnelingDecoder= */ false);
                if (!decoderInfos.isEmpty()) {
                    return MediaCodecUtil.getDecoderInfosSortedByFormatSupport(context, decoderInfos, format);
                }
            }
            return super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder);
        }
    }
}
