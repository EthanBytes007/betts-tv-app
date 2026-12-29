' The page of a movie, show, season or episode.
sub init()
    m.place = "buttons"
    m.at = 0
    m.buttons = []
    m.item = invalid
    m.audio = -1      ' nothing chosen: the server decides
    m.subtitle = -2
    m.lists = {}
    m.next = invalid
end sub

sub begin()
    m.rows = m.top.findNode("rows")
    dressRows(m.rows)
    m.rows.observeField("rowItemSelected", "onSelected")
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.findNode("later").observeField("fire", "load")
    m.top.findNode("busy").font = fontOf(34)
    m.top.findNode("busy").text = "Loading..."
    m.top.observeField("focusedChild", "light")
    onTick()
    load()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
end sub

sub load()
    m.asked = api(userPath("/Items/" + m.top.args.id), "onItem")
end sub

sub shown()
    ' Whatever was watched just now shows at once, and again when the server has saved it
    showArt()
    song()
    load()
    m.top.findNode("later").control = "start"
end sub

sub hidden()
    m.global.bettsApp.callFunc("themeSong", invalid)
end sub

sub onLook()
    if m.item <> invalid then light()
end sub

sub showArt()
    if m.item <> invalid then m.global.bettsApp.callFunc("backdrop", backdropUrl(m.item), 0.66, false)
end sub

sub song()
    if m.item = invalid or not m.top.visible then return
    id = said(m.item.SeriesId)
    if m.item.Type = "Series" then id = m.item.Id
    if id <> "" then m.global.bettsApp.callFunc("themeSong", { id: id })
end sub

sub onItem(event as object)
    answer = event.getData()
    if not answer.ok or answer.data = invalid then
        if m.item = invalid then m.top.findNode("busy").text = "This title can't be opened right now."
        return
    end if
    first = m.item = invalid
    m.item = answer.data
    m.top.findNode("busy").text = ""
    if first then
        showArt()
        song()
        loadRows()
    else if m.item.Type = "Series" or m.item.Type = "Season" then
        loadNext()
    end if
    draw()
end sub

' ---------- The top of the page ----------

sub draw()
    item = m.item
    poster = m.top.findNode("poster")
    if poster.getChildCount() = 0 then
        addShape(poster, "r20", 0, 0, 480, 720, tone("surface"))
        addIcon(poster, "movie", 176, 296, 128, "#ffffff55")
        mask = poster.createChild("MaskGroup")
        mask.maskUri = asset("images/mask-big.png")
        mask.maskSize = [480, 720]
        picture = addPicture(mask, posterUrl(item, 480, 720), 0, 0, 480, 720)
        picture.loadDisplayMode = "scaleToZoom"
    end if
    words = m.top.findNode("words")
    words.removeChildrenIndex(words.getChildCount(), 0)
    y = 176
    if item.Type = "Episode" or item.Type = "Season" then
        addLabel(words, said(item.SeriesName), 34, true, 632, 132, tone("lamp"), 1190)
    end if
    addLabel(words, said(item.Name), 62, true, 632, y, "#ffffff", 1190)

    ' Year, length, rating, stars and when it ends
    x = 632
    y = 268
    line = []
    if item.Type = "Episode" then line.push(episodeNumber(item))
    line.push(yearsOf(item))
    if item.Type = "Movie" or item.Type = "Episode" or item.Type = "Video" then line.push(lengthOf(item.RunTimeTicks))
    for each word in line
        if said(word) <> "" then x += addLabel(words, said(word), 30, true, x, y, "#e8e8ee").boundingRect().width + 30
    end for
    if said(item.OfficialRating) <> "" then
        label = addLabel(words, item.OfficialRating, 23, true, x + 14, y + 4, "#e8e8ee")
        width = label.boundingRect().width + 28
        addShape(words, "line14", x, y - 1, width, 38, "#e8e8ee")
        x += width + 30
    end if
    if number(item.CommunityRating) > 0 then
        addIcon(words, "star", x, y + 2, 32, tone("lamp"))
        stars = int(number(item.CommunityRating) * 10 + 0.5) / 10
        x += 42 + addLabel(words, stars.toStr(), 30, true, x + 42, y, "#e8e8ee").boundingRect().width + 30
    end if
    if item.Type = "Movie" or item.Type = "Episode" or item.Type = "Video" then
        rest = (number(item.RunTimeTicks) - position()) / 10000000
        if rest > 60 then addLabel(words, "Ends " + clockText(int(rest)), 30, true, x, y, "#e8e8ee")
    end if

    y = 466
    source = firstSource()
    if source <> invalid then
        for each entry in [["Video", videoText(source)], ["Audio", streamText(source, "Audio", m.audio)], ["Subtitles", streamText(source, "Subtitle", m.subtitle)]]
            if entry[1] <> "" then
                addLabel(words, entry[0], 27, false, 632, y, "#a9a9b4")
                addLabel(words, entry[1], 27, false, 806, y, "#e8e8ee", 1000)
                y += 46
            end if
        end for
        y += 14
    else if item.Genres <> invalid and item.Genres.count() > 0 then
        addLabel(words, item.Genres.join(", "), 28, false, 632, y, "#a9a9b4", 1190)
        y += 56
    end if
    if item.Type = "Series" and m.next <> invalid then
        addLabel(words, "Next: " + joined([episodeNumber(m.next), m.next.Name], " - "), 28, true, 632, y, "#e8e8ee", 1190)
        y += 52
    end if
    overview = addLabel(words, said(item.Overview), 28, false, 632, y, "#e8e8ee", 1190)
    overview.wrap = true
    overview.lineSpacing = 8
    overview.maxLines = int((880 - y) / 42)
    drawButtons()
end sub

function yearsOf(item as object) as string
    year = said(item.ProductionYear)
    if item.Type <> "Series" or year = "" then return year
    if said(item.Status) = "Continuing" then return year + " - now"
    ending = left(said(item.EndDate), 4)
    if ending <> "" and ending <> year then return year + " - " + ending
    return year
end function

function position() as double
    if m.item.UserData = invalid then return 0
    return number(m.item.UserData.PlaybackPositionTicks)
end function

function firstSource() as dynamic
    if m.item.MediaSources = invalid or m.item.MediaSources.count() = 0 then return invalid
    return m.item.MediaSources[0]
end function

function streamsOf(source as object, kind as string) as object
    list = []
    if source.MediaStreams <> invalid then
        for each stream in source.MediaStreams
            if stream.Type = kind then list.push(stream)
        end for
    end if
    return list
end function

function videoText(source as object) as string
    streams = streamsOf(source, "Video")
    if streams.count() = 0 then return ""
    video = streams[0]
    height = number(video.Height)
    size = ""
    if number(video.Width) >= 3800 then
        size = "4K"
    else if number(video.Width) >= 1900 then
        size = "1080p"
    else if number(video.Width) >= 1260 then
        size = "720p"
    else if height > 0 then
        size = int(height).toStr() + "p"
    end if
    return joined([size, ucase(said(video.Codec)), said(video.VideoRangeType)], "  ")
end function

function streamText(source as object, kind as string, chosen as integer) as string
    streams = streamsOf(source, kind)
    if streams.count() = 0 then return ""
    if chosen = -1 and kind = "Subtitle" then return "Off"
    standard = source.DefaultAudioStreamIndex
    if kind = "Subtitle" then standard = source.DefaultSubtitleStreamIndex
    if chosen >= 0 then standard = chosen
    for each stream in streams
        if standard <> invalid and stream.Index = standard then return said(stream.DisplayTitle)
    end for
    if kind = "Subtitle" then return "Off"
    return said(streams[0].DisplayTitle)
end function

sub drawButtons()
    item = m.item
    group = m.top.findNode("buttons")
    group.removeChildrenIndex(group.getChildCount(), 0)
    m.buttons = []
    m.x = 0
    playable = item.Type = "Movie" or item.Type = "Episode" or item.Type = "Video" or item.Type = "MusicVideo"
    if playable then
        if position() > 0 then
            wideButton("play", "Resume from " + timeText(position() / 10000000))
            roundButton("again", "previous", "From the start", false)
        else
            wideButton("play", "Play")
        end if
    else if item.Type = "Series" or item.Type = "Season" then
        words = "Play"
        if m.next <> invalid then
            words = "Play " + episodeNumber(m.next)
            if m.next.UserData <> invalid and number(m.next.UserData.PlaybackPositionTicks) > 0 then words = "Resume " + episodeNumber(m.next)
        end if
        wideButton("play", words)
    end if
    source = firstSource()
    if playable and source <> invalid then
        if streamsOf(source, "Audio").count() > 1 then roundButton("audio", "select-audio", "Audio", false)
        if streamsOf(source, "Subtitle").count() > 0 then roundButton("subtitle", "select-subtitle", "Subtitles", false)
    end if
    user = item.UserData
    if user = invalid then user = {}
    roundButton("watched", "check", "Watched", user.Played = true)
    roundButton("heart", "heart", "Favorite", user.IsFavorite = true)
    if said(item.SeriesId) <> "" then roundButton("series", "tv", "Go to show", false)
    roundButton("home", "house", "Home", false)
    if m.at >= m.buttons.count() then m.at = 0
    light()
end sub

sub wideButton(id as string, words as string)
    node = m.top.findNode("buttons").createChild("Group")
    node.translation = [m.x, 0]
    label = CreateObject("roSGNode", "Label")
    label.font = fontOf(32, true)
    label.text = words
    width = label.boundingRect().width + 130
    if width < 256 then width = 256
    ring = addShape(node, "ring22", -8, -8, width + 16, 104, tone("lamp"))
    plate = addShape(node, "r20", 0, 0, width, 88, "#ffffff")
    start = (width - label.boundingRect().width - 54) / 2
    icon = addIcon(node, "play", start, 25, 38, "#101014")
    label.translation = [start + 54, 0]
    label.height = 88
    label.vertAlign = "center"
    label.color = "#101014"
    node.appendChild(label)
    m.buttons.push({ id: id, ring: ring, plate: plate, wide: true })
    m.x += width + 28
end sub

sub roundButton(id as string, icon as string, words as string, active as boolean)
    node = m.top.findNode("buttons").createChild("Group")
    node.translation = [m.x, 0]
    plate = addPicture(node, asset("images/circle.png"), 0, 0, 88, 88, "#ffffff")
    picture = addIcon(node, icon, 23, 23, 42)
    label = addLabel(node, words, 22, false, -56, 94, "#ffffff", 200)
    label.horizAlign = "center"
    m.buttons.push({ id: id, plate: plate, icon: picture, label: label, active: active, wide: false })
    m.x += 108
end sub

sub light()
    inside = m.top.isInFocusChain() and m.place = "buttons"
    for i = 0 to m.buttons.count() - 1
        button = m.buttons[i]
        on = inside and i = m.at
        if button.wide then
            button.ring.visible = on
        else
            button.label.visible = on
            if on then button.plate.opacity = 1 else button.plate.opacity = 0.2
            if button.id = "heart" and button.active then
                if on then button.icon.blendColor = "#d3202a" else button.icon.blendColor = tone("lamp")
            else if button.active then
                if on then button.icon.blendColor = "#b56a00" else button.icon.blendColor = tone("lamp")
            else if on then
                button.icon.blendColor = "#101014"
            else
                button.icon.blendColor = "#ffffff"
            end if
        end if
    end for
end sub

' ---------- The rows under it ----------

sub loadRows()
    item = m.item
    m.asks = []
    if item.Type = "Series" then
        loadNext()
        m.asks.push(api(userPath("/Shows/" + item.Id + "/Seasons?x=1" + cardFields()), "onList", "GET", invalid, "seasons"))
    else if item.Type = "Season" then
        loadNext()
    else if item.Type = "Episode" and said(item.SeasonId) <> "" then
        m.asks.push(api(userPath("/Shows/" + item.SeriesId + "/Episodes?seasonId=" + item.SeasonId + cardFields()), "onList", "GET", invalid, "episodes"))
    end if
    if item.Type = "Movie" or item.Type = "Series" then m.asks.push(api(userPath("/Items/" + item.Id + "/Similar?limit=16" + cardFields()), "onList", "GET", invalid, "similar"))
    fill()
end sub

sub loadNext()
    item = m.item
    if item.Type = "Series" then
        m.nextAsk = api(userPath("/Shows/NextUp?limit=1&enableResumable=true&seriesId=" + item.Id + cardFields()), "onList", "GET", invalid, "next")
    else
        m.nextAsk = api(userPath("/Shows/" + item.SeriesId + "/Episodes?seasonId=" + item.Id + cardFields()), "onList", "GET", invalid, "episodes")
    end if
end sub

sub onList(event as object)
    answer = event.getData()
    items = listOf(answer.data)
    if answer.tag = "next" then
        if items.count() > 0 then
            setNext(items[0])
        else
            ' Everything is watched, or nothing yet: the first one
            m.nextAsk = api(userPath("/Shows/" + m.item.Id + "/Episodes?limit=1" + cardFields()), "onFirst")
        end if
        return
    end if
    m.lists[answer.tag] = items
    if answer.tag = "episodes" and m.item.Type = "Season" then
        found = invalid
        for each episode in items
            if found = invalid and (episode.UserData = invalid or episode.UserData.Played <> true) then found = episode
        end for
        if found = invalid and items.count() > 0 then found = items[0]
        if found <> invalid then setNext(found)
    end if
    fill()
end sub

sub onFirst(event as object)
    items = listOf(event.getData().data)
    if items.count() > 0 then setNext(items[0])
end sub

sub setNext(episode as object)
    m.next = episode
    draw()
end sub

sub fill()
    rows = []
    shapes = []
    if m.lists.seasons <> invalid and m.lists.seasons.count() > 0 then
        row = rowOf("Seasons", m.lists.seasons, "poster")
        for i = 0 to row.getChildCount() - 1
            row.getChild(i).line2 = ""
        end for
        rows.push(row)
        shapes.push("poster")
    end if
    if m.lists.episodes <> invalid and m.lists.episodes.count() > 0 then
        name = "Episodes"
        if m.item.Type = "Episode" then name = "More from this season"
        row = rowOf(name, m.lists.episodes, "wide")
        for i = 0 to row.getChildCount() - 1
            episode = m.lists.episodes[i]
            row.getChild(i).update({ title: joined([episodeNumber(episode), episode.Name], " - "), line2: lengthOf(episode.RunTimeTicks) }, true)
        end for
        rows.push(row)
        shapes.push("wide")
    end if
    if m.item.People <> invalid and m.item.People.count() > 0 then
        people = []
        for each person in m.item.People
            if people.count() < 24 then
                if said(person.Role) = "" then person.Role = said(person.Type)
                person.Type = "Person"
                people.push(person)
            end if
        end for
        rows.push(rowOf("Cast & crew", people, "person"))
        shapes.push("person")
    end if
    if m.lists.similar <> invalid and m.lists.similar.count() > 0 then
        rows.push(rowOf("More like this", m.lists.similar, "poster"))
        shapes.push("poster")
    end if
    spot = m.rows.rowItemFocused
    fillRows(m.rows, rows, shapes)
    m.rows.visible = rows.count() > 0
    if m.place = "rows" and spot <> invalid and spot.count() = 2 and spot[0] < rows.count() and spot[0] >= 0 and spot[1] < rows[spot[0]].getChildCount() then m.rows.jumpToRowItem = spot
end sub

sub onSelected()
    spot = m.rows.rowItemSelected
    openCard(m.rows.content.getChild(spot[0]).getChild(spot[1]))
end sub

' ---------- What the buttons do ----------

sub play(id as string, start as boolean)
    args = { id: id, start: start }
    if id = m.item.Id then
        if m.audio >= 0 then args.audio = m.audio
        if m.subtitle > -2 then args.subtitle = m.subtitle
    end if
    openPage("PlayerPage", args)
end sub

sub useButton()
    id = m.buttons[m.at].id
    if id = "play" then
        if m.item.Type = "Series" or m.item.Type = "Season" then
            if m.next <> invalid then play(m.next.Id, false)
        else
            play(m.item.Id, false)
        end if
    else if id = "again" then
        play(m.item.Id, true)
    else if id = "home" then
        m.global.bettsApp.callFunc("goHome")
    else if id = "series" then
        openPage("TitlePage", { id: m.item.SeriesId })
    else if id = "watched" then
        change("Played", "/UserPlayedItems/")
    else if id = "heart" then
        change("IsFavorite", "/UserFavoriteItems/")
    else if id = "audio" then
        m.streams = streamsOf(firstSource(), "Audio")
        now = streamText(firstSource(), "Audio", m.audio)
        options = []
        for each stream in m.streams
            options.push({ text: said(stream.DisplayTitle), on: said(stream.DisplayTitle) = now })
        end for
        pickFrom("Audio", options, "onAudio")
    else if id = "subtitle" then
        m.streams = streamsOf(firstSource(), "Subtitle")
        now = streamText(firstSource(), "Subtitle", m.subtitle)
        options = [{ text: "Off", on: now = "Off" }]
        for each stream in m.streams
            options.push({ text: said(stream.DisplayTitle), on: said(stream.DisplayTitle) = now })
        end for
        pickFrom("Subtitles", options, "onSubtitle")
    end if
end sub

sub onAudio()
    m.audio = m.streams[m.picker.chosen].Index
    closePicker()
    draw()
end sub

sub onSubtitle()
    if m.picker.chosen = 0 then m.subtitle = -1 else m.subtitle = m.streams[m.picker.chosen - 1].Index
    closePicker()
    draw()
end sub

sub change(name as string, path as string)
    user = m.item.UserData
    if user = invalid then user = {}
    on = user[name] <> true
    user[name] = on
    if name = "Played" then user.PlaybackPositionTicks = 0
    m.item.UserData = user
    method = "DELETE"
    if on then method = "POST"
    m.changing = api(userPath(path + m.item.Id), "onChanged", method)
    draw()
end sub

sub onChanged(event as object)
    if not event.getData().ok then
        toast("That couldn't be saved. The server doesn't answer.")
        load()
    else if m.item.Type = "Series" or m.item.Type = "Season" then
        load()
    end if
end sub

' ---------- Moving ----------

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    if m.place = "rows" then m.rows.setFocus(true) else m.top.findNode("buttons").setFocus(true)
    light()
end sub

sub scroll(y as integer)
    slide = m.top.findNode("slide")
    slide.control = "stop"
    m.top.findNode("slideTo").keyValue = [m.top.findNode("body").translation, [0, y]]
    slide.control = "start"
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.item = invalid then return false
    if m.place = "rows" then
        if key = "up" then
            m.place = "buttons"
            if m.rows.content.getChildCount() > 0 then m.rows.jumpToRowItem = [0, 0]
            scroll(0)
            giveFocus()
            return true
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", "home")
            return true
        else if key = "back" then
            m.place = "buttons"
            if m.rows.content.getChildCount() > 0 then m.rows.jumpToRowItem = [0, 0]
            scroll(0)
            giveFocus()
            return true
        end if
        return false
    end if
    if key = "OK" then
        useButton()
        return true
    else if key = "play" then
        m.at = 0
        useButton()
        return true
    else if key = "left" then
        if m.at > 0 then m.at -= 1 else m.global.bettsApp.callFunc("showMenu", "home")
    else if key = "right" then
        if m.at < m.buttons.count() - 1 then m.at += 1
    else if key = "down" then
        if m.rows.visible then
            m.place = "rows"
            scroll(-760)
            giveFocus()
        end if
        return true
    else
        return key = "up"
    end if
    light()
    return true
end function
