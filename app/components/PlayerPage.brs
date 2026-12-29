' The video player: picture, buttons, subtitles, skipping intros, and what comes next.
sub init()
    m.item = invalid
    m.source = invalid
    m.audio = -1
    m.subtitle = -2
    m.start = -1.0      ' seconds. Below zero: where someone left off
    m.converting = false
    m.triedConverting = false
    m.reported = false
    m.at = 1
    m.row = "line"
    m.target = -1.0
    m.segments = []
    m.segment = invalid
    m.next = invalid
    m.leaving = false
    m.most = 0
    m.quality = 0
    m.queue = []        ' more to play after this: a shuffled show, the parts of a movie, channels
    m.queueAt = 0
    m.quiet = 0         ' this many of them follow each other without asking
    m.live = false
    m.speed = 1.0
    m.alone = 0         ' episodes that started by themselves since the last press of a button
    m.aloneSince = CreateObject("roDateTime").asSeconds()
end sub

sub begin()
    args = m.top.args
    if args.audio <> invalid then m.audio = args.audio
    if args.subtitle <> invalid then m.subtitle = args.subtitle
    if args.start = true then m.start = 0
    if number(args.at) > 0 then m.start = number(args.at)
    if type(args.queue) = "roArray" then m.queue = args.queue
    if args.from <> invalid then m.queueAt = args.from
    m.wanted = said(args.source)
    prefs = m.global.bettsPrefs
    m.ahead = number(prefs.skipForwardLength) / 1000
    if m.ahead < 1 then m.ahead = 30
    m.back = number(prefs.skipBackLength) / 1000
    if m.back < 1 then m.back = 10
    m.video = m.top.findNode("video")
    m.video.setCertificatesFile("common:/certs/ca-bundle.crt")
    m.video.notificationInterval = 0.5
    m.captions = said(m.video.globalCaptionMode) ' this Roku's own setting, put back afterwards
    m.video.observeField("state", "onState")
    m.video.observeField("position", "onPosition")
    m.osd = m.top.findNode("osd")
    m.busy = m.top.findNode("busy")
    m.busy.font = fontOf(34)
    m.top.findNode("shade").uri = asset("images/shade-bottom.png")
    m.top.findNode("shadeTop").uri = asset("images/shade-top.png")
    m.top.findNode("series").font = fontOf(28, true)
    m.top.findNode("series").color = tone("lamp")
    m.top.findNode("name").font = fontOf(44, true)
    m.top.findNode("time").font = fontOf(30, true)
    m.top.findNode("ends").font = fontOf(28)
    m.top.findNode("ends").color = "#d6d6de"
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("line").color = tone("lamp")
    m.top.findNode("knob").uri = asset("images/circle.png")
    m.top.findNode("hide").observeField("fire", "onHide")
    m.top.findNode("seek").observeField("fire", "onSeek")
    m.top.findNode("report").observeField("fire", "onReport")
    m.top.findNode("count").observeField("fire", "onCount")
    m.rates = [
        { text: "As good as possible", rate: 120000000 }
        { text: "20 Mbps", rate: 20000000 }
        { text: "10 Mbps", rate: 10000000 }
        { text: "6 Mbps", rate: 6000000 }
        { text: "3 Mbps", rate: 3000000 }
        { text: "1.5 Mbps", rate: 1500000 }
    ]
    m.quality = saved("quality", "0").toInt()
    if m.quality < 0 or m.quality >= m.rates.count() then m.quality = 0
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    m.global.bettsApp.callFunc("themeSong", invalid)
    if m.queue.count() > 0 then playItem(m.queue[m.queueAt]) else playItem(args.id)
end sub

sub shown()
end sub

sub hidden()
    m.leaving = true
    finishReport()
    for each name in ["hide", "seek", "report", "count"]
        m.top.findNode(name).control = "stop"
    end for
    m.video.unobserveField("state")
    m.video.unobserveField("position")
    m.video.control = "stop"
    m.video.content = invalid
    if m.captions <> "" then m.video.globalCaptionMode = m.captions
end sub

sub closeLive()
    if m.source <> invalid and said(m.source.LiveStreamId) <> "" then api("/LiveStreams/Close?liveStreamId=" + m.source.LiveStreamId.encodeUriComponent(), "", "POST", {})
end sub

' ---------- Starting ----------

sub playItem(id as string)
    m.id = id
    m.item = invalid
    m.segments = []
    m.segment = invalid
    m.next = invalid
    m.triedConverting = false
    m.nextShown = false
    m.nextRefused = false
    m.failed = false
    m.picksRead = false
    m.top.findNode("upnext").visible = false
    m.top.findNode("skip").visible = false
    m.busy.text = "Loading..."
    m.asked = api(userPath("/Items/" + id), "onItem", "GET", invalid, id)
    m.segmentAsk = api("/MediaSegments/" + id + "?includeSegmentTypes=Intro&includeSegmentTypes=Outro&includeSegmentTypes=Recap&includeSegmentTypes=Preview&includeSegmentTypes=Commercial", "onSegments", "GET", invalid, id)
end sub

sub onItem(event as object)
    answer = event.getData()
    if m.leaving or answer.tag <> m.id then return
    if not answer.ok then
        fail("This title can't be played right now.")
        return
    end if
    m.item = answer.data
    m.live = m.item.Type = "TvChannel" or m.item.Type = "Program"
    m.length = number(m.item.RunTimeTicks) / 10000000
    if m.live then m.length = 0
    if m.start < 0 then
        m.start = 0
        if m.item.UserData <> invalid then m.start = number(m.item.UserData.PlaybackPositionTicks) / 10000000
        if m.start > 0 then m.start -= saved3("rewind", "0").toInt()
        if m.start < 0 then m.start = 0
    end if
    m.top.findNode("series").text = said(m.item.SeriesName)
    if m.item.Type = "Episode" then
        m.top.findNode("name").text = joined([episodeNumber(m.item), m.item.Name], " - ")
    else
        m.top.findNode("name").text = said(m.item.Name)
    end if
    if m.live and m.item.CurrentProgram <> invalid then
        m.top.findNode("series").text = joined([m.item.ChannelNumber, m.item.Name], "  ")
        m.top.findNode("name").text = said(m.item.CurrentProgram.Name)
    end if
    if m.queue.count() = 0 and number(m.item.PartCount) > 1 then
        m.partsAsk = api(userPath("/Videos/" + m.id + "/AdditionalParts"), "onParts", "GET", invalid, m.id)
    else if m.queue.count() = 0 and m.item.Type = "Movie" and m.start = 0 and saved3("prerolls", "on") <> "off" then
        ' Trailers or a clip that the server wants to show before a movie
        m.introsAsk = api(userPath("/Items/" + m.id + "/Intros"), "onIntros", "GET", invalid, m.id, { limit: 3000 })
        return
    end if
    findNext()
    askSource()
end sub

sub onIntros(event as object)
    answer = event.getData()
    if m.leaving or answer.tag <> m.id then return
    clips = listOf(answer.data)
    if clips.count() = 0 then
        findNext()
        askSource()
        return
    end if
    movie = m.id
    for each clip in clips
        m.queue.push(clip.Id)
    end for
    m.queue.push(movie)
    m.quiet = clips.count()
    playItem(m.queue[0])
end sub

sub onParts(event as object)
    answer = event.getData()
    if answer.tag <> m.id or m.queue.count() > 0 then return
    m.queue = [m.id]
    for each piece in listOf(answer.data)
        m.queue.push(piece.Id)
    end for
    m.quiet = m.queue.count() - 1
    findNext()
end sub

sub findNext()
    m.next = invalid
    if m.queueAt < m.queue.count() - 1 then
        m.nextAsk = api(userPath("/Items/" + m.queue[m.queueAt + 1]), "onNext", "GET", invalid, m.id)
    else if m.item.Type = "Episode" and m.queue.count() = 0 and said(m.item.SeriesId) <> "" and saved3("nextepisode", "on") <> "off" then
        m.nextAsk = api(userPath("/Shows/" + m.item.SeriesId + "/Episodes?limit=2&startItemId=" + m.item.Id + "&isMissing=false" + cardFields()), "onNext", "GET", invalid, m.id)
    end if
end sub

sub onSegments(event as object)
    answer = event.getData()
    if answer.ok and answer.tag = m.id then m.segments = listOf(answer.data)
end sub

sub onNext(event as object)
    answer = event.getData()
    if answer.tag <> m.id or not answer.ok or answer.data = invalid then return
    if answer.data.Items = invalid then
        m.next = answer.data
    else if answer.data.Items.count() > 1 then
        m.next = answer.data.Items[1]
    end if
    drawButtons()
end sub

' The server looks at the file and at what this Roku can do, and says how to play it
sub askSource()
    most = m.rates[m.quality].rate
    body = {
        "UserId": session().userId
        "MaxStreamingBitrate": most
        "StartTimeTicks": toTicks(m.start)
        "EnableDirectPlay": not m.converting
        "EnableDirectStream": true
        "EnableTranscoding": true
        "AllowVideoStreamCopy": true
        "AllowAudioStreamCopy": true
        "AutoOpenLiveStream": true
        "AlwaysBurnInSubtitleWhenTranscoding": saved3("burn", "off") = "on"
        "DeviceProfile": deviceProfile(most)
    }
    if m.audio >= 0 then body["AudioStreamIndex"] = m.audio
    if m.subtitle > -2 then body["SubtitleStreamIndex"] = m.subtitle
    if m.source <> invalid and m.source.Id <> invalid then body["MediaSourceId"] = m.source.Id
    if m.source = invalid and m.wanted <> "" then body["MediaSourceId"] = m.wanted
    m.sourceAsk = api(userPath("/Items/" + m.id + "/PlaybackInfo"), "onSource", "POST", body, m.id, { limit: 40000 })
end sub

function toTicks(seconds as double) as longinteger
    whole& = int(seconds * 1000)
    return whole& * 10000&
end function

sub onSource(event as object)
    answer = event.getData()
    if m.leaving or answer.tag <> m.id then return
    sources = invalid
    if answer.ok and answer.data <> invalid then sources = answer.data.MediaSources
    if sources = invalid or sources.count() = 0 then
        why = "This title can't be played right now."
        if answer.data <> invalid and answer.data.ErrorCode = "NoCompatibleStream" then why = "The server can't convert this title for Roku."
        fail(why)
        return
    end if
    m.source = sources[0]
    m.session = said(answer.data.PlaySessionId)
    who = session()
    content = CreateObject("roSGNode", "ContentNode")
    content.title = said(m.item.Name)
    direct = m.source.SupportsDirectPlay = true and not m.converting and m.source.TranscodingUrl = invalid
    if direct then
        m.method = "DirectPlay"
        kind = lcase(said(m.source.Container)).split(",")[0]
        content.url = who.server + "/Videos/" + m.id + "/stream?static=true&mediaSourceId=" + m.source.Id + "&deviceId=" + who.deviceId + "&playSessionId=" + m.session + "&tag=" + said(m.source.ETag) + "&ApiKey=" + who.token
        if kind = "mkv" or kind = "webm" or kind = "matroska" then content.streamFormat = "mkv" else content.streamFormat = "mp4"
    else if said(m.source.TranscodingUrl) <> "" then
        m.method = "Transcode"
        content.url = who.server + m.source.TranscodingUrl
        content.streamFormat = "hls"
    else
        fail("The server can't convert this title for Roku.")
        return
    end if

    ' Subtitles that are text come along as files. The others are already in the picture.
    tracks = []
    m.trackNow = ""
    chosen = m.subtitle
    if chosen = -2 and m.source.DefaultSubtitleStreamIndex <> invalid then chosen = m.source.DefaultSubtitleStreamIndex
    m.subtitleNow = chosen
    m.audioNow = m.audio
    if m.audio < 0 and m.source.DefaultAudioStreamIndex <> invalid then m.audioNow = m.source.DefaultAudioStreamIndex
    for each stream in m.source.MediaStreams
        if stream.Type = "Subtitle" and stream.DeliveryMethod = "External" and said(stream.DeliveryUrl) <> "" then
            address = stream.DeliveryUrl
            if left(address, 4) <> "http" then address = who.server + address
            tracks.push({ TrackName: address, Language: said(stream.Language), Description: said(stream.DisplayTitle) })
            if stream.Index = chosen then m.trackNow = address
        end if
    end for
    if m.live then content.live = true
    if tracks.count() > 0 then content.SubtitleTracks = tracks
    if m.trackNow <> "" then content.SubtitleConfig = { TrackName: m.trackNow }
    if m.start > 0 then content.PlayStart = int(m.start)
    m.from = m.start
    m.moved = false
    m.audioSet = false
    m.reported = false
    m.busy.text = "Loading..."
    m.video.content = content
    m.video.control = "play"
    if m.trackNow <> "" then
        m.video.subtitleTrack = m.trackNow
        m.video.globalCaptionMode = "On"
    else
        m.video.globalCaptionMode = "Off"
    end if
    drawButtons()
end sub

sub fail(words as string)
    m.busy.text = words + chr(10) + "Press Back."
    m.failed = true
end sub

' ---------- While it plays ----------

sub onState()
    state = m.video.state
    if m.leaving then return
    if state = "playing" then
        m.busy.text = ""
        if m.start > 0 then m.start = 0
        ' Files can have several languages. Roku picks the first one by itself.
        if m.method = "DirectPlay" and not m.audioSet then
            m.audioSet = true
            nth = 0
            for each stream in m.source.MediaStreams
                if stream.Type = "Audio" then
                    if stream.Index = m.audioNow and nth > 0 then
                        languages = m.video.availableAudioTracks
                        if languages <> invalid and nth < languages.count() then m.video.audioTrack = languages[nth].Track
                    end if
                    nth += 1
                end if
            end for
        end if
        if not m.reported then
            m.reported = true
            send("/Sessions/Playing")
            m.top.findNode("report").control = "start"
        else
            send("/Sessions/Playing/Progress")
        end if
        if m.speed <> 1 then m.video.setField("playbackSpeed", m.speed)
        restartHide()
    else if state = "paused" then
        send("/Sessions/Playing/Progress")
    else if state = "buffering" then
        if not m.osd.visible then m.busy.text = "Loading..."
    else if state = "error" then
        if not m.triedConverting then
            ' This Roku couldn't play the file after all, so the server converts it
            m.triedConverting = true
            m.converting = true
            if m.video.position > 0 then m.start = m.video.position
            askSource()
        else
            fail("This title can't be played." + chr(10) + said(m.video.errorMsg))
        end if
    else if state = "finished" then
        if not m.reported or m.failed = true then return ' it never played: this isn't the end
        finishReport()
        if m.next <> invalid then
            if m.queueAt < m.quiet then
                goOn()
            else if m.nextRefused = true then
                leave()
            else if m.nextShown = true or saved3("nextcard", "large") = "off" then
                goOn()
            else
                offerNext()
            end if
        else
            leave()
        end if
    end if
    drawPause()
end sub

sub onPosition()
    place = m.video.position
    if place > 0 and m.video.state = "playing" then m.moved = true
    if m.osd.visible then drawTime()
    ' The picture moves, so nothing is loading, whatever the player says
    if place > 0 and place <> m.lastPlace and m.busy.text <> "" and m.failed <> true then m.busy.text = ""
    m.lastPlace = place
    ' Intros can be skipped
    found = invalid
    for each segment in m.segments
        starts = number(segment.StartTicks) / 10000000
        ends = number(segment.EndTicks) / 10000000
        if place >= starts and place < ends - 1 then found = { kind: segment.Type, ends: ends, id: said(segment.Id) }
    end for
    mode = "off"
    if found <> invalid then mode = segmentMode(found.kind)
    if found = invalid or mode = "off" then
        if m.segment <> invalid then
            m.segment = invalid
            m.top.findNode("skip").visible = false
        end if
    else if m.segment = invalid or m.segment.id <> found.id then
        m.segment = found
        if found.kind = "Outro" and m.next <> invalid and saved3("nextcard", "large") <> "off" and m.queueAt >= m.quiet then
            offerNext()
        else if mode = "auto" then
            m.video.seek = found.ends
        else
            drawSkip(found.kind)
        end if
    end if
    ' Without a mark for the credits: half a minute before the end
    if m.next <> invalid and m.queueAt >= m.quiet and saved3("nextcard", "large") <> "off" and m.length > 300 and place > m.length - 30 and m.nextShown <> true and m.nextRefused <> true then offerNext()
end sub

' What to do with an intro, recap and so on: ask, auto or off
function segmentMode(kind as string) as string
    kind = lcase(kind)
    return saved3("skip-" + kind, iff(kind = "preview" or kind = "commercial", "off", "ask"))
end function

sub send(path as string)
    if m.source = invalid then return
    ' Before the first picture the player says 0, or where the last video was. The server would lose the place.
    at = m.video.position
    if m.moved <> true then at = number(m.from)
    body = {
        "ItemId": m.id
        "MediaSourceId": m.source.Id
        "PlaySessionId": m.session
        "PositionTicks": toTicks(at)
        "PlayMethod": m.method
        "CanSeek": not m.live
        "IsPaused": m.video.state = "paused"
        "IsMuted": false
    }
    if said(m.source.LiveStreamId) <> "" then body["LiveStreamId"] = m.source.LiveStreamId
    if m.audioNow >= 0 then body["AudioStreamIndex"] = m.audioNow
    if m.subtitleNow >= -1 then body["SubtitleStreamIndex"] = m.subtitleNow
    api(path, "", "POST", body)
end sub

sub onReport()
    if m.reported and (m.video.state = "playing" or m.video.state = "paused") then send("/Sessions/Playing/Progress")
end sub

sub finishReport()
    m.top.findNode("report").control = "stop"
    if m.reported then
        m.reported = false
        send("/Sessions/Playing/Stopped")
    end if
    closeLive()
    if m.method = "Transcode" then api("/Videos/ActiveEncodings?deviceId=" + session().deviceId + "&playSessionId=" + m.session, "", "DELETE", {})
end sub

sub leave()
    if m.leaving then return
    m.global.bettsApp.callFunc("goBack")
end sub

' ---------- Skipping, and what comes next ----------

sub drawSkip(kind as string)
    names = { intro: "Skip intro", outro: "Skip credits", recap: "Skip recap", preview: "Skip preview", commercial: "Skip ads" }
    words = names[lcase(kind)]
    if words = invalid then words = "Skip"
    group = m.top.findNode("skip")
    group.removeChildrenIndex(group.getChildCount(), 0)
    addShape(group, "r39", 0, 0, 384, 88, "#ffffff")
    label = addLabel(group, words, 32, true, 0, 0, "#101014", 384)
    label.height = 88
    label.horizAlign = "center"
    label.vertAlign = "center"
    group.visible = true
end sub

sub offerNext()
    if m.nextShown = true or m.nextRefused = true or m.next = invalid then return
    m.nextShown = true
    hideOsd()
    m.top.findNode("skip").visible = false
    group = m.top.findNode("upnext")
    group.removeChildrenIndex(group.getChildCount(), 0)
    small = saved3("nextcard", "large") = "small"
    y = iff(small, 170, 0)
    addShape(group, "r32", 1140, 560 + y, 700, 420 - y, tone("surface"))
    addLabel(group, "Next up", 26, true, 1180, 592 + y, tone("lamp"))
    name = said(m.next.Name)
    if m.next.Type = "Episode" then name = joined([episodeNumber(m.next), m.next.Name], " - ")
    addLabel(group, name, 34, true, 1180, 632 + y, "#ffffff", 620)
    if not small then
        mask = group.createChild("MaskGroup")
        mask.maskUri = asset("images/mask-wide.png")
        mask.maskSize = [288, 162]
        mask.translation = [1180, 700]
        picture = addPicture(mask, wideUrl(m.next, 448, 252), 0, 0, 288, 162)
        picture.loadDisplayMode = "scaleToZoom"
        overview = addLabel(group, said(m.next.Overview), 24, false, 1494, 700, "#c9c9d2", 310)
        overview.wrap = true
        overview.maxLines = 4
    end if
    m.nextLabels = []
    for i = 0 to 1
        plate = addShape(group, "r39", 1180 + i * 330, 884, 306, 74, "#ffffff")
        label = addLabel(group, "", 28, true, 1180 + i * 330, 884, "#101014", 306)
        label.height = 74
        label.horizAlign = "center"
        label.vertAlign = "center"
        m.nextLabels.push({ plate: plate, label: label })
    end for
    m.nextLabels[1].label.text = "Stay here"
    m.nextAt = 0
    m.auto = session().settings = invalid or session().settings.EnableNextEpisodeAutoPlay <> false
    m.rest = saved3("nexttime", "7").toInt()
    if m.rest = 0 then m.auto = false
    lightNext()
    group.visible = true
    if m.auto then m.top.findNode("count").control = "start"
end sub

sub lightNext()
    words = "Play now"
    if m.auto then words = "Play in " + m.rest.toStr()
    m.nextLabels[0].label.text = words
    for i = 0 to 1
        on = i = m.nextAt
        if on then m.nextLabels[i].plate.blendColor = "#ffffff" else m.nextLabels[i].plate.blendColor = "#ffffff33"
        if on then m.nextLabels[i].label.color = "#101014" else m.nextLabels[i].label.color = "#ffffff"
    end for
end sub

sub onCount()
    if m.video.state = "paused" then return
    m.rest -= 1
    if m.rest <= 0 then goOn() else lightNext()
end sub

sub refuseNext()
    m.nextRefused = true
    m.top.findNode("count").control = "stop"
    m.top.findNode("upnext").visible = false
    if m.video.state = "finished" then leave()
end sub

' The next one starts by itself, unless nobody has touched the remote for long
sub goOn()
    m.top.findNode("count").control = "stop"
    limits = { short: [2, 3600], normal: [3, 5400], long: [5, 9000], verylong: [8, 14400] }
    limit = limits[saved3("still", "off")]
    m.alone += 1
    if limit <> invalid and m.queueAt >= m.quiet and (m.alone >= limit[0] or CreateObject("roDateTime").asSeconds() - m.aloneSince >= limit[1]) then
        m.top.findNode("upnext").visible = false
        if m.video.state = "playing" then m.video.control = "pause"
        askDialog("Are you still watching?", ["Next: " + said(m.next.Name)], ["Continue watching", "Stop"], "onStill")
        return
    end if
    playNext()
end sub

sub onStill()
    on = m.dialog.buttonSelected = 0
    touched()
    closeAsk()
    if on then playNext() else leave()
end sub

sub touched()
    m.alone = 0
    m.aloneSince = CreateObject("roDateTime").asSeconds()
end sub

sub playNext()
    m.top.findNode("count").control = "stop"
    finishReport()
    m.video.control = "stop"
    m.start = 0
    m.audio = -1
    m.subtitle = -2
    m.source = invalid
    m.wanted = ""
    m.converting = false
    if m.queueAt < m.queue.count() - 1 then m.queueAt += 1
    playItem(m.next.Id)
end sub

sub playBefore()
    ' Early in an episode this goes to the one before, later to its start
    if m.queueAt > 0 and (m.live or m.video.position <= 20) then
        m.queueAt -= 1
        finishReport()
        m.video.control = "stop"
        m.start = 0
        m.source = invalid
        m.converting = false
        playItem(m.queue[m.queueAt])
        return
    end if
    if m.live then return
    if m.video.position > 20 or m.item.Type <> "Episode" or m.queue.count() > 0 then
        m.video.seek = 0
        return
    end if
    m.beforeAsk = api(userPath("/Shows/" + m.item.SeriesId + "/Episodes?adjacentTo=" + m.item.Id + "&isMissing=false"), "onBefore")
end sub

sub onBefore(event as object)
    items = listOf(event.getData().data)
    if items.count() > 0 and items[0].Id <> m.id then
        finishReport()
        m.video.control = "stop"
        m.start = 0
        m.source = invalid
        m.converting = false
        playItem(items[0].Id)
    else
        m.video.seek = 0
    end if
end sub

' ---------- The buttons ----------

sub drawButtons()
    if m.item = invalid then return
    group = m.top.findNode("buttons")
    group.removeChildrenIndex(group.getChildCount(), 0)
    m.buttons = []
    left = []
    if m.item.Type = "Episode" or m.queue.count() > 1 then left.push(["before", "previous"])
    if not m.live then left.push(["rewind", "rewind"])
    left.push(["pause", "pause"])
    if not m.live then left.push(["forward", "fast-forward"])
    if m.next <> invalid then left.push(["next", "next"])
    x = 84
    for each entry in left
        roundButton(group, entry[0], entry[1], x)
        x += 90
    end for
    m.top.findNode("time").translation = [x + 26, 942]
    m.top.findNode("ends").translation = [x + 330, 943]
    right = []
    if m.source <> invalid then
        audios = 0
        subtitles = 0
        for each stream in m.source.MediaStreams
            if stream.Type = "Audio" then audios += 1
            if stream.Type = "Subtitle" then subtitles += 1
        end for
        if subtitles > 0 then right.push(["subtitle", "select-subtitle"])
        if audios > 1 then right.push(["audio", "select-audio"])
    end if
    if type(m.item.Chapters) = "roArray" and m.item.Chapters.count() > 1 then right.push(["chapter", "select-chapter"])
    ' Not every Roku can play faster or slower
    if m.video.hasField("playbackSpeed") and not m.live then right.push(["speed", "playback-speed"])
    right.push(["quality", "select-quality"])
    x = 1836 - right.count() * 90
    for each entry in right
        roundButton(group, entry[0], entry[1], x)
        x += 90
    end for
    if m.at >= m.buttons.count() then m.at = 0
    drawPause()
    light()
end sub

sub roundButton(group as object, id as string, icon as string, x as float)
    plate = addPicture(group, asset("images/circle.png"), x, 922, 78, 78, "#ffffff")
    picture = addIcon(group, icon, x + 17, 939, 44)
    m.buttons.push({ id: id, plate: plate, icon: picture })
end sub

sub drawPause()
    if m.buttons = invalid then return
    for each button in m.buttons
        if button.id = "pause" then
            if m.video.state = "paused" then button.icon.uri = asset("images/i-play.png") else button.icon.uri = asset("images/i-pause.png")
        end if
    end for
end sub

sub light()
    for i = 0 to m.buttons.count() - 1
        on = m.row = "buttons" and i = m.at
        if on then m.buttons[i].plate.opacity = 1 else m.buttons[i].plate.opacity = 0
        if on then m.buttons[i].icon.blendColor = "#101014" else m.buttons[i].icon.blendColor = "#ffffff"
    end for
    knob = m.top.findNode("knob")
    if m.row = "line" then knob.blendColor = "#ffffff" else knob.blendColor = "#ffffffaa"
end sub

sub showOsd()
    m.osd.visible = true
    m.top.findNode("clock").text = clockText()
    if m.buttons = invalid then drawButtons()
    drawTime()
    light()
    restartHide()
end sub

sub hideOsd()
    m.osd.visible = false
    m.top.findNode("preview").visible = false
    m.top.findNode("hide").control = "stop"
end sub

sub restartHide()
    timer = m.top.findNode("hide")
    timer.control = "stop"
    if m.video.state <> "paused" then timer.control = "start"
end sub

sub onHide()
    if m.video.state = "playing" and m.picker = invalid then hideOsd()
end sub

sub drawTime()
    if m.live then
        m.top.findNode("time").text = "Live"
        words = ""
        if m.item.CurrentProgram <> invalid then words = programTime(m.item.CurrentProgram)
        m.top.findNode("ends").text = words
        m.top.findNode("knob").visible = false
        return
    end if
    m.top.findNode("knob").visible = true
    place = m.video.position
    if m.target >= 0 then place = m.target
    total = m.length
    if m.video.duration > 0 then total = m.video.duration
    if total = invalid or total <= 0 then return
    share = place / total
    if share > 1 then share = 1
    m.top.findNode("line").width = 1728 * share
    m.top.findNode("knob").translation = [96 + 1728 * share - 15, 862]
    m.top.findNode("time").text = timeText(place) + " / " + timeText(total)
    if saved3("clock", "on") <> "off" then m.top.findNode("ends").text = "Ends at " + clockText(int((total - place) / m.speed) + 1)
    if m.target >= 0 then drawPreview(place, share)
end sub

' A small picture of the place, when the server has made them (Trickplay)
sub drawPreview(place as float, share as float)
    if not m.picksRead then
        m.picksRead = true
        m.picks = invalid
        all = m.item.Trickplay
        if type(all) = "roAssociativeArray" and m.source <> invalid and type(all[m.source.Id]) = "roAssociativeArray" then
            for each wide in all[m.source.Id]
                sheet = all[m.source.Id][wide]
                if m.picks = invalid or abs(number(sheet.Width) - 320) < abs(m.picks.Width - 320) then m.picks = sheet
            end for
        end if
    end if
    if m.picks = invalid or number(m.picks.Interval) = 0 then return
    nth = int(place * 1000 / m.picks.Interval)
    if nth >= m.picks.ThumbnailCount then nth = m.picks.ThumbnailCount - 1
    tiles = m.picks.TileWidth * m.picks.TileHeight
    size = 400 / m.picks.Width
    high = m.picks.Height * size
    group = m.top.findNode("preview")
    x = 96 + 1728 * share - 200
    if x < 96 then x = 96
    if x > 1424 then x = 1424
    group.translation = [x, 700 - high]
    group.clippingRect = [0, 0, 400, high]
    sheet = m.top.findNode("sheet")
    sheet.width = 400 * m.picks.TileWidth
    sheet.height = high * m.picks.TileHeight
    sheet.uri = session().server + "/Videos/" + m.id + "/Trickplay/" + m.picks.Width.toStr() + "/" + (nth \ tiles).toStr() + ".jpg?mediaSourceId=" + m.source.Id + "&ApiKey=" + session().token
    inside = nth mod tiles
    sheet.translation = [-400 * (inside mod m.picks.TileWidth), -high * (inside \ m.picks.TileWidth)]
    group.visible = true
end sub

' Holding an arrow adds up, and the picture follows when it stops
sub nudge(by as float)
    if m.live then
        showOsd()
        return
    end if
    total = m.length
    if m.video.duration > 0 then total = m.video.duration
    if m.target < 0 then m.target = m.video.position
    m.target += by
    if m.target < 0 then m.target = 0
    if total > 0 and m.target > total - 5 then m.target = total - 5
    showOsd()
    timer = m.top.findNode("seek")
    timer.control = "stop"
    timer.control = "start"
end sub

sub onSeek()
    m.top.findNode("preview").visible = false
    if m.target < 0 then return
    m.video.seek = m.target
    m.target = -1
end sub

sub togglePause()
    if m.video.state = "paused" then m.video.control = "resume" else m.video.control = "pause"
    showOsd()
end sub

sub useButton()
    id = m.buttons[m.at].id
    if id = "pause" then togglePause()
    if id = "rewind" then nudge(-m.back)
    if id = "forward" then nudge(m.ahead)
    if id = "next" and m.next <> invalid then playNext()
    if id = "before" then playBefore()
    if id = "chapter" then
        options = []
        chapters = m.item.Chapters
        now = -1
        for i = 0 to chapters.count() - 1
            if number(chapters[i].StartPositionTicks) / 10000000 <= m.video.position + 0.5 then now = i
        end for
        for i = 0 to chapters.count() - 1
            options.push({ text: timeText(number(chapters[i].StartPositionTicks) / 10000000) + "  " + said(chapters[i].Name), on: i = now })
        end for
        pickFrom("Chapters", options, "onChapter")
    else if id = "speed" then
        m.speeds = [0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0]
        options = []
        for each speed in m.speeds
            options.push({ text: iff(speed = 1, "Normal", speed.toStr() + "x"), on: speed = m.speed })
        end for
        pickFrom("Speed", options, "onSpeed")
    else if id = "quality" then
        options = []
        for i = 0 to m.rates.count() - 1
            options.push({ text: m.rates[i].text, on: i = m.quality })
        end for
        pickFrom("Quality", options, "onQuality")
    else if id = "audio" or id = "subtitle" then
        kind = "Audio"
        now = m.audioNow
        m.choices = []
        options = []
        if id = "subtitle" then
            kind = "Subtitle"
            now = m.subtitleNow
            m.choices.push(-1)
            options.push({ text: "Off", on: now < 0 })
        end if
        for each stream in m.source.MediaStreams
            if stream.Type = kind then
                m.choices.push(stream.Index)
                options.push({ text: said(stream.DisplayTitle), on: stream.Index = now })
            end if
        end for
        if id = "audio" then pickFrom("Audio", options, "onAudio") else pickFrom("Subtitles", options, "onSubtitle")
    end if
end sub

sub onChapter()
    at = number(m.item.Chapters[m.picker.chosen].StartPositionTicks) / 10000000
    closePicker()
    m.video.seek = at
end sub

sub onSpeed()
    m.speed = m.speeds[m.picker.chosen]
    closePicker()
    ' Some Rokus only take a new speed after a pause
    m.video.control = "pause"
    m.video.setField("playbackSpeed", m.speed)
    m.video.control = "resume"
end sub

sub again()
    m.start = m.video.position
    finishReport()
    m.video.control = "stop"
    askSource()
end sub

sub onQuality()
    m.quality = m.picker.chosen
    save("quality", m.quality.toStr())
    closePicker()
    m.converting = false
    again()
end sub

sub onAudio()
    m.audio = m.choices[m.picker.chosen]
    m.subtitle = m.subtitleNow
    closePicker()
    again()
end sub

sub onSubtitle()
    chosen = m.choices[m.picker.chosen]
    closePicker()
    before = m.subtitleNow
    burnt = m.method = "Transcode" and before >= 0 and trackOf(before) = ""
    m.subtitle = chosen
    if chosen < 0 and not burnt then
        m.subtitleNow = -1
        m.video.globalCaptionMode = "Off"
    else
        ' Rokus often ignore another language halfway a movie, and picture subtitles have to
        ' come from the server: start again at the same second
        again()
    end if
end sub

function trackOf(index as integer) as string
    for each stream in m.source.MediaStreams
        if stream.Index = index and stream.DeliveryMethod = "External" and said(stream.DeliveryUrl) <> "" then
            if left(stream.DeliveryUrl, 4) = "http" then return stream.DeliveryUrl
            return session().server + stream.DeliveryUrl
        end if
    end for
    return ""
end function

sub onTransport()
    info = m.top.transport
    command = said(info.command)
    if command = "pause" then m.video.control = "pause"
    if command = "play" then m.video.control = "resume"
    if command = "stop" then leave()
    if command = "next" and m.next <> invalid then playNext()
    if command = "replay" then nudge(-20)
    if command = "startover" then m.video.seek = 0
    if command = "forward" or command = "seek" then
        by = number(info.duration)
        if by = 0 then by = 30
        if info.direction = "backward" then by = -by
        nudge(by)
    end if
    if command = "rewind" then
        by = number(info.duration)
        if by = 0 then by = 10
        nudge(-by)
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    touched()
    if m.item = invalid or m.failed = true then
        if key = "back" then leave()
        return true
    end if
    if m.top.findNode("upnext").visible then
        if key = "left" then m.nextAt = 0
        if key = "right" then m.nextAt = 1
        if key = "back" then
            refuseNext()
        else if key = "OK" then
            if m.nextAt = 0 then playNext() else refuseNext()
        else if key = "play" then
            playNext()
        else
            lightNext()
        end if
        return true
    end if
    if key = "play" then
        togglePause()
        return true
    else if key = "fastforward" then
        nudge(m.ahead)
        return true
    else if key = "rewind" then
        nudge(-m.back)
        return true
    else if key = "replay" then
        nudge(-m.back)
        return true
    end if
    if not m.osd.visible then
        if key = "OK" then
            if m.top.findNode("skip").visible and m.segment <> invalid then
                m.video.seek = m.segment.ends
                m.top.findNode("skip").visible = false
            else
                m.row = "buttons"
                ' OK can come before the controls were ever shown
                if m.buttons = invalid then drawButtons()
                for i = 0 to m.buttons.count() - 1
                    if m.buttons[i].id = "pause" then m.at = i
                end for
                togglePause()
            end if
        else if key = "left" then
            m.row = "line"
            nudge(-m.back)
        else if key = "right" then
            m.row = "line"
            nudge(m.ahead)
        else if key = "up" or key = "down" then
            m.row = "line"
            showOsd()
        else if key = "back" then
            leave()
        end if
        return true
    end if
    ' The buttons are on screen
    if key = "back" then
        if m.video.state = "paused" then leave() else hideOsd()
        return true
    else if key = "up" then
        if m.row = "buttons" then
            m.row = "line"
        else if m.top.findNode("skip").visible then
            hideOsd() ' OK skips now
            return true
        end if
    else if key = "down" then
        m.row = "buttons"
    else if m.row = "line" then
        if key = "left" then nudge(-m.back)
        if key = "right" then nudge(m.ahead)
        if key = "OK" then togglePause()
    else
        if key = "left" and m.at > 0 then m.at -= 1
        if key = "right" and m.at < m.buttons.count() - 1 then m.at += 1
        if key = "OK" then
            useButton()
            return true
        end if
    end if
    light()
    restartHide()
    return true
end function

sub giveFocus()
    if m.dialog <> invalid then return
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    m.top.setFocus(true)
end sub
