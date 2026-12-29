' Tells Jellyfin what this Roku can play by itself. Everything else is converted by the server.
function deviceProfile(most as integer) as object
    info = CreateObject("roDeviceInfo")
    video = ["h264"]
    if info.canDecodeVideo({ Codec: "hevc" }).Result then video.push("hevc")
    if info.canDecodeVideo({ Codec: "vp9" }).Result then video.push("vp9")
    if info.canDecodeVideo({ Codec: "av1" }).Result then video.push("av1")
    if info.canDecodeVideo({ Codec: "mpeg2" }).Result then video.push("mpeg2video")
    audio = ["aac", "mp3", "flac", "alac", "opus", "vorbis", "pcm_s16le", "pcm_s24le"]
    surround = []
    for each codec in ["ac3", "eac3", "dts"]
        if info.canDecodeAudio({ Codec: codec, ChCnt: 6 }).Result or info.canDecodeAudio({ Codec: codec, ChCnt: 6, PassThru: 1 }).Result then
            audio.push(codec)
            if codec <> "dts" then surround.push(codec)
        end if
    end for
    many = info.canDecodeAudio({ Codec: "aac", ChCnt: 6 }).Result ' most Rokus only take AAC in stereo

    screen = info.getDisplayProperties()
    ranges = ["SDR"]
    if screen.Hdr10 = true then
        ranges.push("HDR10")
        ranges.push("DOVIWithHDR10")
    end if
    if screen.Hdr10Plus = true then
        ranges.push("HDR10Plus")
        ranges.push("DOVIWithHDR10Plus")
    end if
    if screen.HLG = true then
        ranges.push("HLG")
        ranges.push("DOVIWithHLG")
    end if
    if screen.DolbyVision = true then ranges.push("DOVI")
    if screen.Hdr10 = true then ranges.push("DOVIWithEL")
    wide = "1920"
    if info.getVideoMode().instr("2160") >= 0 or info.getVideoMode().instr("4k") >= 0 then wide = "3840"

    codecs = []
    codecs.push({ "Type": "Video", "Codec": "h264", "Conditions": [
        condition("EqualsAny", "VideoProfile", "high|main|baseline|constrained baseline")
        condition("LessThanEqual", "VideoLevel", "51")
        condition("NotEquals", "IsAnamorphic", "true")
        condition("LessThanEqual", "Width", wide)
        condition("LessThanEqual", "VideoBitDepth", "8")
    ] })
    codecs.push({ "Type": "Video", "Codec": "hevc,av1,vp9", "Conditions": [
        condition("EqualsAny", "VideoRangeType", ranges.join("|"))
        condition("LessThanEqual", "Width", wide)
        condition("LessThanEqual", "VideoBitDepth", "10")
    ] })
    if not many then codecs.push({ "Type": "VideoAudio", "Codec": "aac,opus,vorbis,flac,alac", "Conditions": [condition("LessThanEqual", "AudioChannels", "2")] })

    converted = ["aac"]
    channels = "2"
    if surround.count() > 0 then
        converted = []
        converted.append(surround)
        converted.push("aac")
        channels = "6"
    end if
    transcode = [{ "Type": "Video", "Container": "ts", "Protocol": "hls", "Context": "Streaming", "VideoCodec": "h264", "AudioCodec": converted.join(","), "MaxAudioChannels": channels, "MinSegments": "1", "BreakOnNonKeyFrames": false, "EnableSubtitlesInManifest": false }]
    if info.canDecodeVideo({ Codec: "hevc" }).Result then
        transcode.unshift({ "Type": "Video", "Container": "mp4", "Protocol": "hls", "Context": "Streaming", "VideoCodec": "hevc,h264", "AudioCodec": converted.join(","), "MaxAudioChannels": channels, "MinSegments": "1", "BreakOnNonKeyFrames": false, "EnableSubtitlesInManifest": false })
    end if
    return {
        "Name": "Betts.TV on Roku",
        "MaxStreamingBitrate": most,
        "MaxStaticBitrate": most,
        "MusicStreamingTranscodingBitrate": 320000,
        "DirectPlayProfiles": [
            { "Type": "Video", "Container": "mp4,m4v,mov", "VideoCodec": video.join(","), "AudioCodec": audio.join(",") }
            { "Type": "Video", "Container": "mkv,webm", "VideoCodec": video.join(","), "AudioCodec": audio.join(",") }
        ],
        "TranscodingProfiles": transcode,
        "CodecProfiles": codecs,
        "ContainerProfiles": [],
        "SubtitleProfiles": [
            { "Format": "vtt", "Method": "External" }
            { "Format": "srt", "Method": "External" }
            { "Format": "ttml", "Method": "External" }
        ]
    }
end function

function condition(rule as string, name as string, value as string) as object
    return { "Condition": rule, "Property": name, "Value": value, "IsRequired": false }
end function
