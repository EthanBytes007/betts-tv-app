' Helpers that every part of the app uses. m.global holds what they share:
'   bettsApp      the BettsApp node, for moving between pages
'   bettsApi      the task that talks to Jellyfin
'   bettsSession  { server, token, userId, userName, deviceId, device }
'   bettsLook     the look of the season, bettsSettings the wording and banner of settings.json
'   bettsAsset    where the app's own pictures and fonts are

function appVersion() as string
    return "1.5.1"
end function

' ---------- Parts and pictures ----------

function part(name as string) as object
    return CreateObject("roSGNode", "BettsTV:" + name)
end function

function partName(name as string) as string
    return "BettsTV:" + name
end function

function asset(path as string) as string
    return m.global.bettsAsset + path
end function

function look() as object
    return m.global.bettsLook
end function

function tone(name as string) as string
    colors = look().colors
    if colors[name] <> invalid then return colors[name]
    return "#ffffff"
end function

function fontOf(size as integer, bold = false as boolean) as object
    font = CreateObject("roSGNode", "Font")
    if left(m.global.bettsAsset, 4) = "http" then ' fonts can't come from the internet
        if bold then font = "font:MediumBoldSystemFont" else font = "font:MediumSystemFont"
        return font
    end if
    if bold then font.uri = asset("fonts/Roboto-Bold.ttf") else font.uri = asset("fonts/Roboto-Regular.ttf")
    font.size = size
    return font
end function

function addLabel(parent as object, words as string, size as integer, bold as boolean, x as float, y as float, color = "#ffffff" as string, width = 0 as float) as object
    label = parent.createChild("Label")
    label.font = fontOf(size, bold)
    label.color = color
    label.translation = [x, y]
    if width > 0 then label.width = width
    label.text = words
    return label
end function

function addPicture(parent as object, uri as string, x as float, y as float, width as float, height as float, color = "" as string) as object
    picture = parent.createChild("Poster")
    picture.translation = [x, y]
    picture.width = width
    picture.height = height
    if color <> "" then picture.blendColor = color
    picture.uri = uri
    return picture
end function

' A shape that stretches: r8, r14, r20, r32, r39 are rounded, ring18 and ring22 are outlines
function addShape(parent as object, name as string, x as float, y as float, width as float, height as float, color as string) as object
    return addPicture(parent, asset("images/" + name + ".9.png"), x, y, width, height, color)
end function

function addIcon(parent as object, name as string, x as float, y as float, size as float, color = "#ffffff" as string) as object
    return addPicture(parent, asset("images/i-" + name + ".png"), x, y, size, size, color)
end function

' ---------- Moving around ----------

sub openPage(name as string, args = {} as object)
    m.global.bettsApp.callFunc("go", name, args)
end sub

sub toast(words as string)
    m.global.bettsApp.callFunc("notice", words)
end sub

' ---------- Jellyfin ----------

' Asks the server and calls handler with an event. event.getData() is { ok, code, data, tag }.
' The path is on the server, unless it is a whole address.
function api(path as string, handler as string, method = "GET" as string, body = invalid as dynamic, tag = "" as string, extra = {} as object) as object
    ask = CreateObject("roSGNode", "Node")
    words = ""
    if body <> invalid then words = formatJson(body)
    ask.addFields({ path: path, method: method, body: words, tag: tag, extra: extra, answer: {} })
    if handler <> "" then ask.observeField("answer", handler)
    m.global.bettsApi.ask = ask
    return ask
end function

function session() as object
    return m.global.bettsSession
end function

function userPath(path as string) as string
    if instr(1, path, "?") > 0 then return path + "&userId=" + session().userId
    return path + "?userId=" + session().userId
end function

' What a list needs to know about each title
function cardFields() as string
    return "&enableImageTypes=Primary,Backdrop,Thumb,Logo&imageTypeLimit=1&fields=PrimaryImageAspectRatio,Overview,ChildCount"
end function

function listOf(data as dynamic) as object
    if type(data) = "roArray" then return data
    if type(data) = "roAssociativeArray" and type(data.Items) = "roArray" then return data.Items
    return []
end function

function said(value as dynamic) as string ' always text, also when there is nothing
    if value = invalid then return ""
    kind = type(value)
    if kind = "roString" or kind = "String" then return value
    if kind = "roBoolean" or kind = "Boolean" then
        if value then return "true"
        return "false"
    end if
    return value.toStr()
end function

function number(value as dynamic) as double
    if value = invalid then return 0
    kind = type(value)
    if kind = "roString" or kind = "String" then return val(value)
    return value
end function

function imageUrl(id as string, kind as string, tag as string, width as integer, height = 0 as integer) as string
    url = session().server + "/Items/" + id + "/Images/" + kind + "?quality=90&tag=" + tag
    if height > 0 then return url + "&fillWidth=" + width.toStr() + "&fillHeight=" + height.toStr()
    return url + "&maxWidth=" + width.toStr()
end function

function tagOf(item as object, kind as string) as string
    if item.ImageTags = invalid then return ""
    return said(item.ImageTags[kind])
end function

function posterUrl(item as object, width as integer, height as integer) as string
    if item.Type = "Episode" and said(item.SeriesPrimaryImageTag) <> "" then return imageUrl(item.SeriesId, "Primary", item.SeriesPrimaryImageTag, width, height)
    if tagOf(item, "Primary") <> "" then return imageUrl(item.Id, "Primary", tagOf(item, "Primary"), width, height)
    if said(item.SeriesPrimaryImageTag) <> "" then return imageUrl(item.SeriesId, "Primary", item.SeriesPrimaryImageTag, width, height)
    return ""
end function

function wideUrl(item as object, width as integer, height as integer) as string
    if item.Type = "Episode" and saved3("thumbs", "off") = "on" and said(item.ParentThumbImageTag) <> "" then return imageUrl(item.ParentThumbItemId, "Thumb", item.ParentThumbImageTag, width, height)
    if (item.Type = "Episode" or item.Type = "Program" or item.Type = "Photo") and tagOf(item, "Primary") <> "" then return imageUrl(item.Id, "Primary", tagOf(item, "Primary"), width, height)
    if tagOf(item, "Thumb") <> "" then return imageUrl(item.Id, "Thumb", tagOf(item, "Thumb"), width, height)
    if said(item.ParentThumbImageTag) <> "" then return imageUrl(item.ParentThumbItemId, "Thumb", item.ParentThumbImageTag, width, height)
    back = backdropUrl(item, width)
    if back <> "" then return back
    if tagOf(item, "Primary") <> "" then return imageUrl(item.Id, "Primary", tagOf(item, "Primary"), width, height)
    return ""
end function

function backdropUrl(item as object, width = 1920 as integer) as string
    if item.BackdropImageTags <> invalid and item.BackdropImageTags.count() > 0 then return imageUrl(item.Id, "Backdrop/0", item.BackdropImageTags[0], width)
    if item.ParentBackdropImageTags <> invalid and item.ParentBackdropImageTags.count() > 0 then return imageUrl(item.ParentBackdropItemId, "Backdrop/0", item.ParentBackdropImageTags[0], width)
    return ""
end function

function logoUrl(item as object, width = 700 as integer) as string
    if tagOf(item, "Logo") <> "" then return imageUrl(item.Id, "Logo", tagOf(item, "Logo"), width)
    if said(item.ParentLogoImageTag) <> "" then return imageUrl(item.ParentLogoItemId, "Logo", item.ParentLogoImageTag, width)
    return ""
end function

' ---------- Words ----------

function minutesOf(ticks as dynamic) as integer
    return int(number(ticks) / 600000000)
end function

function lengthOf(ticks as dynamic) as string
    minutes = minutesOf(ticks)
    if minutes <= 0 then return ""
    if minutes >= 60 then return (minutes \ 60).toStr() + "h " + (minutes mod 60).toStr() + "m"
    return minutes.toStr() + "m"
end function

function episodeNumber(item as object) as string
    words = []
    if item.ParentIndexNumber <> invalid then words.push("S" + item.ParentIndexNumber.toStr())
    if item.IndexNumber <> invalid then words.push("E" + item.IndexNumber.toStr())
    return words.join(" ")
end function

function joined(words as object, between as string) as string
    kept = []
    for each word in words
        if said(word) <> "" then kept.push(said(word))
    end for
    return kept.join(between)
end function

' The line under a title: year or episode, rating and length
function metaOf(item as object) as string
    words = []
    if item.Type = "Episode" then
        words.push(joined([episodeNumber(item), item.Name], ": "))
    else
        words.push(item.ProductionYear)
    end if
    words.push(item.OfficialRating)
    if item.Type <> "Series" then words.push(lengthOf(item.RunTimeTicks))
    return joined(words, "   ")
end function

function clockText(secondsFromNow = 0 as integer) as string
    if secondsFromNow = 0 and saved3("clock", "on") = "off" then return ""
    now = CreateObject("roDateTime")
    now.fromSeconds(now.asSeconds() + secondsFromNow)
    now.toLocalTime()
    hour = now.getHours()
    minute = right("0" + now.getMinutes().toStr(), 2)
    if CreateObject("roDeviceInfo").getClockFormat() = "24h" then return hour.toStr() + ":" + minute
    ending = ""
    if secondsFromNow > 0 then
        ending = " AM"
        if hour >= 12 then ending = " PM"
    end if
    hour = hour mod 12
    if hour = 0 then hour = 12
    return hour.toStr() + ":" + minute + ending
end function

' The server gives times in UTC, such as 2026-12-29T18:00:00.0000000Z
function secondsOf(words as dynamic) as integer
    if said(words) = "" then return 0
    time = CreateObject("roDateTime")
    time.fromISO8601String(left(said(words), 19) + "Z")
    return time.asSeconds()
end function

function clockAt(seconds as integer) as string
    time = CreateObject("roDateTime")
    time.fromSeconds(seconds)
    time.toLocalTime()
    hour = time.getHours()
    minute = right("0" + time.getMinutes().toStr(), 2)
    if CreateObject("roDeviceInfo").getClockFormat() = "24h" then return hour.toStr() + ":" + minute
    ending = iff(hour >= 12, " PM", " AM")
    hour = hour mod 12
    if hour = 0 then hour = 12
    return hour.toStr() + ":" + minute + ending
end function

function programTime(item as object) as string
    if said(item.StartDate) = "" then return ""
    begins = secondsOf(item.StartDate)
    words = clockAt(begins)
    if begins - CreateObject("roDateTime").asSeconds() > 72000 then
        time = CreateObject("roDateTime")
        time.fromSeconds(begins)
        time.toLocalTime()
        words = time.asDateStringLoc("MMM d") + "  " + words
    end if
    return words + " - " + clockAt(secondsOf(item.EndDate))
end function

function dateText(words as dynamic) as string
    if said(words) = "" then return ""
    time = CreateObject("roDateTime")
    time.fromISO8601String(left(said(words), 10) + "T12:00:00Z")
    return time.asDateStringLoc("MMM d, y")
end function

function timeText(seconds as double) as string
    whole = int(seconds)
    if whole < 0 then whole = 0
    words = right("0" + (whole mod 60).toStr(), 2)
    minutes = whole \ 60
    if minutes < 60 then return minutes.toStr() + ":" + words
    return (minutes \ 60).toStr() + ":" + right("0" + (minutes mod 60).toStr(), 2) + ":" + words
end function

' ---------- Lists ----------

' A title as a card in a list. shape is poster, wide, folder or person.
function cardOf(item as object, shape as string) as object
    card = CreateObject("roSGNode", "ContentNode")
    data = { title: said(item.Name), line2: "", itemId: said(item.Id), kind: said(item.Type), shape: shape, picture: "", icon: "movie", progress: 0.0, count: 0, done: false, heart: false, collection: said(item.CollectionType), seriesId: said(item.SeriesId), art: "", margin: 0, folder: item.IsFolder = true, media: said(item.MediaType), seconds: number(item.RunTimeTicks) / 10000000, start: 0.0, info: "" }
    if data.folder and (data.kind = "Folder" or data.kind = "PhotoAlbum") then data.icon = "folder"
    if data.kind = "LiveTvProgram" then data.kind = "Program"
    if data.kind = "LiveTvChannel" then data.kind = "TvChannel"
    person = shape = "person"
    if shape = "wide" then
        data.picture = wideUrl(item, 448, 252)
    else if shape = "folder" then
        if tagOf(item, "Primary") <> "" then data.picture = imageUrl(item.Id, "Primary", tagOf(item, "Primary"), 448, 252)
        data.icon = "folder"
    else if person then
        face = said(item.PrimaryImageTag)
        if face = "" then face = tagOf(item, "Primary")
        if face <> "" then data.picture = imageUrl(item.Id, "Primary", face, 240, 240)
        data.icon = "user"
        data.line2 = said(item.Role)
    else if shape = "square" then
        if tagOf(item, "Primary") <> "" then
            data.picture = imageUrl(item.Id, "Primary", tagOf(item, "Primary"), 240, 240)
        else if said(item.AlbumPrimaryImageTag) <> "" then
            data.picture = imageUrl(item.AlbumId, "Primary", item.AlbumPrimaryImageTag, 240, 240)
        end if
        data.icon = "album"
        if item.Type = "TvChannel" then data.icon = "tv"
        if item.Type = "PhotoAlbum" then data.icon = "photo"
    else
        data.picture = posterUrl(item, 220, 330)
    end if
    if item.Type = "Episode" then
        data.title = said(item.SeriesName)
        data.line2 = joined([episodeNumber(item), item.Name], " - ")
        data.icon = "tv"
    else if item.Type = "Series" then
        data.icon = "tv"
        data.line2 = said(item.ProductionYear)
    else if item.Type = "Audio" then
        data.line2 = artistsOf(item)
    else if item.Type = "MusicAlbum" then
        data.line2 = said(item.AlbumArtist)
    else if data.kind = "TvChannel" then
        data.title = joined([item.ChannelNumber, item.Name], "  ")
        if item.CurrentProgram <> invalid then data.line2 = said(item.CurrentProgram.Name)
    else if data.kind = "Program" or data.kind = "Recording" then
        data.icon = "tv-guide"
        data.info = said(item.ChannelId)
        data.line2 = joined([programTime(item), item.ChannelName], "   ")
    else if item.Type = "Photo" then
        data.icon = "photo"
    else if not person and shape <> "folder" then
        data.line2 = said(item.ProductionYear)
    end if
    user = item.UserData
    if user <> invalid and not person and saved3("marks") <> "off" then
        data.done = user.Played = true
        data.heart = user.IsFavorite = true
        if number(user.PlayedPercentage) > 0 and not data.done then data.progress = number(user.PlayedPercentage) / 100
        if number(user.UnplayedItemCount) > 0 then data.count = int(number(user.UnplayedItemCount))
    end if
    if not person then data.art = backdropUrl(item, 1920)
    card.update(data, true)
    return card
end function

function rowOf(title as string, items as object, shape as string) as object
    row = CreateObject("roSGNode", "ContentNode")
    row.title = title
    cards = []
    for each item in items
        cards.push(cardOf(item, shape))
    end for
    row.appendChildren(cards)
    return row
end function

function artistsOf(item as object) as string
    if type(item.Artists) = "roArray" and item.Artists.count() > 0 then return item.Artists.join(", ")
    return said(item.AlbumArtist)
end function

' Which kind of card fits a title in a row of its own
function shapeOf(kind as string) as string
    if kind = "LiveTvProgram" then return "wide"
    if kind = "LiveTvChannel" then return "square"
    if kind = "Person" or kind = "MusicArtist" then return "person"
    if kind = "MusicAlbum" or kind = "Audio" or kind = "Playlist" or kind = "PhotoAlbum" or kind = "TvChannel" then return "square"
    if kind = "Episode" or kind = "Video" or kind = "Photo" or kind = "Program" or kind = "Recording" or kind = "MusicVideo" or kind = "Trailer" then return "wide"
    if kind = "CollectionFolder" or kind = "UserView" then return "folder"
    return "poster"
end function

function cardSize(shape as string) as object
    if shape = "wide" or shape = "folder" then return [448, 336]
    if shape = "person" or shape = "square" then return [240, 330]
    if shape = "word" then return [300, 90]
    return [220, 420]
end function

' Rows of cards, all the same way
sub dressRows(list as object)
    list.itemComponentName = partName("Card")
    list.itemSize = [1920, 420]
    list.rowItemSpacing = [[24, 0]]
    list.itemSpacing = [0, 92]
    list.focusXOffset = [96]
    list.rowLabelOffset = [[96, 18]]
    list.rowLabelColor = "#ffffff"
    list.rowLabelFont = fontOf(40, true)
    list.showRowLabel = [true]
    list.showRowCounter = [false]
    list.drawFocusFeedback = false
    list.vertFocusAnimationStyle = "fixedFocus"
    list.rowFocusAnimationStyle = "floatingFocus"
end sub

' keep: the same card stays selected, also when rows were added above it
sub fillRows(list as object, rows as object, shapes as object, keep = true as boolean)
    spot = list.rowItemFocused
    title = ""
    id = ""
    if keep and spot <> invalid and spot.count() = 2 and spot[0] >= 0 and list.content <> invalid then
        row = list.content.getChild(spot[0])
        if row <> invalid then
            title = row.title
            if row.getChild(spot[1]) <> invalid then id = said(row.getChild(spot[1]).itemId)
        end if
    end if
    sizes = []
    heights = []
    for each shape in shapes
        size = cardSize(shape)
        sizes.push(size)
        heights.push(size[1])
    end for
    root = CreateObject("roSGNode", "ContentNode")
    root.appendChildren(rows)
    if sizes.count() > 0 then
        list.rowItemSize = sizes
        list.rowHeights = heights
    end if
    list.content = root
    if title = "" or rows.count() = 0 then return
    at = [-1, 0]
    for r = 0 to rows.count() - 1
        if rows[r].title = title then
            at = [r, spot[1]]
            for c = 0 to rows[r].getChildCount() - 1
                if rows[r].getChild(c).itemId = id then
                    at[1] = c
                    exit for
                end if
            end for
        end if
    end for
    if at[0] < 0 then at = [spot[0], 0]
    if at[0] >= rows.count() then at[0] = rows.count() - 1
    if at[1] >= rows[at[0]].getChildCount() then at[1] = rows[at[0]].getChildCount() - 1
    if at[0] > 0 or at[1] > 0 then list.jumpToRowItem = at
end sub

' The card that is selected in rows, or invalid
function cardAt(list as object) as dynamic
    spot = list.rowItemFocused
    if spot = invalid or spot.count() < 2 or list.content = invalid then return invalid
    row = list.content.getChild(spot[0])
    if row = invalid then return invalid
    return row.getChild(spot[1])
end function

' ---------- Settings that this Roku keeps ----------

function saved(name as string, standard = "" as string) as string
    store = CreateObject("roRegistrySection", "betts")
    if store.exists(name) then return store.read(name)
    return standard
end function

sub save(name as string, value as string)
    store = CreateObject("roRegistrySection", "betts")
    store.write(name, value)
    store.flush()
    kept = m.global.bettsSaved
    if kept <> invalid and name <> "people" then
        kept[name] = value
        m.global.bettsSaved = kept
    end if
end sub

' The same, for things that are asked very often
function saved3(name as string, standard = "" as string) as string
    kept = m.global.bettsSaved
    if kept <> invalid and kept[name] <> invalid then return kept[name]
    return standard
end function

' Opens whatever a card stands for
sub openCard(card as object)
    kind = card.kind
    if kind = "Movie" or kind = "Series" or kind = "Season" or kind = "Episode" or kind = "Video" or kind = "MusicVideo" or kind = "Person" or kind = "Recording" then
        openPage("TitlePage", { id: card.itemId })
    else if kind = "Chapter" or kind = "Trailer" or kind = "TvChannel" then
        openPage("PlayerPage", { id: card.itemId, at: card.start })
    else if kind = "NowPlaying" then
        openPage("ListPage", { kind: "queue" })
    else if kind = "Program" then
        openPage("PlayerPage", { id: card.info })
    else if kind = "Audio" then
        m.global.bettsApp.callFunc("playMusic", tunesAround(card), indexOf(card, "Audio"))
        openPage("ListPage", { kind: "queue" })
    else if kind = "Photo" then
        ids = []
        for each other in around(card, "Photo")
            ids.push(other.itemId)
        end for
        openPage("PhotoPage", { ids: ids, at: indexOf(card, "Photo") })
    else if kind = "MusicAlbum" or kind = "Playlist" then
        openPage("ListPage", { kind: kind, id: card.itemId })
    else if kind = "MusicArtist" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: "artist" })
    else if kind = "Genre" or kind = "MusicGenre" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: "genre", music: kind = "MusicGenre", inside: card.info })
    else if (kind = "CollectionFolder" or kind = "UserView") and card.collection = "livetv" then
        openPage("LivePage", { id: card.itemId, name: card.title })
    else if kind = "CollectionFolder" or kind = "UserView" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: card.collection })
    else if card.folder then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: "inside", box: kind = "BoxSet" })
    else
        toast("Roku can't open this kind of title.")
    end if
end sub

' The cards of one kind that are in the same row or grid
function around(card as object, kind as string) as object
    list = []
    for each other in card.getParent().getChildren(-1, 0)
        if other.kind = kind then list.push(other)
    end for
    return list
end function

function indexOf(card as object, kind as string) as integer
    list = around(card, kind)
    for i = 0 to list.count() - 1
        if list[i].isSameNode(card) then return i
    end for
    return 0
end function

function tunesAround(card as object) as object
    tunes = []
    for each other in around(card, "Audio")
        tunes.push({ id: other.itemId, title: other.title, artist: other.line2, picture: other.picture, seconds: other.seconds })
    end for
    return tunes
end function

function tuneOf(item as object) as object
    card = cardOf(item, "square")
    return { id: card.itemId, title: card.title, artist: card.line2, picture: card.picture, seconds: card.seconds }
end function

' ---------- The menu of a card: the star button, or the play button on something with more in it ----------

function isVideo(kind as string) as boolean
    return kind = "Movie" or kind = "Episode" or kind = "Video" or kind = "MusicVideo" or kind = "Trailer" or kind = "Recording"
end function

function isMusic(kind as string, media = "" as string) as boolean
    return kind = "Audio" or kind = "MusicAlbum" or kind = "MusicArtist" or kind = "MusicGenre" or (kind = "Playlist" and media = "Audio")
end function

sub cardMenu(card as dynamic)
    if card = invalid then return
    kind = card.kind
    list = []
    music = isMusic(kind, card.media)
    if isVideo(kind) then
        if card.progress > 0 then
            list.push(["play", "Resume"])
            list.push(["start", "Play from the start"])
        else
            list.push(["play", "Play"])
        end if
    else if kind = "Audio" or kind = "TvChannel" then
        list.push(["play", "Play"])
    else if kind = "Series" or kind = "Season" or kind = "BoxSet" or kind = "Playlist" or kind = "MusicAlbum" or kind = "MusicArtist" then
        if (kind = "Series" or kind = "Season") and card.count > 0 then list.push(["first", "Play first unwatched"])
        list.push(["all", "Play all"])
        list.push(["shuffle", "Shuffle all"])
    end if
    if music then
        list.push(["queue", "Add to queue"])
        if kind <> "Playlist" then list.push(["mix", "Instant mix"])
    else if isVideo(kind) or kind = "Series" or kind = "Season" or kind = "BoxSet" then
        if card.done then list.push(["unwatched", "Mark as not watched"]) else list.push(["watched", "Mark as watched"])
    end if
    if isVideo(kind) or music or kind = "Series" or kind = "Season" or kind = "BoxSet" or kind = "Playlist" or kind = "Person" or kind = "TvChannel" or kind = "Photo" or kind = "PhotoAlbum" then
        if card.heart then list.push(["unheart", "Remove from favorites"]) else list.push(["heart", "Add to favorites"])
    end if
    if kind = "Episode" and card.seriesId <> "" then list.push(["series", "Go to show"])
    if list.count() = 0 then return
    m.menuCard = card
    m.menuActs = []
    options = []
    for each act in list
        m.menuActs.push(act[0])
        options.push({ text: act[1], on: false })
    end for
    pickFrom(card.title, options, "onCardMenu")
end sub

sub onCardMenu()
    act = m.menuActs[m.picker.chosen]
    card = m.menuCard
    closePicker()
    if act = "play" then
        if card.kind = "Audio" then openCard(card) else openPage("PlayerPage", { id: card.itemId })
    else if act = "start" then
        openPage("PlayerPage", { id: card.itemId, start: true })
    else if act = "series" then
        openPage("TitlePage", { id: card.seriesId })
    else if act = "watched" or act = "unwatched" then
        on = act = "watched"
        m.menuAsk = api(userPath("/UserPlayedItems/" + card.itemId), "onCardSaved", iff(on, "POST", "DELETE"))
        changeCard(card, { done: on, progress: 0.0, count: 0 })
    else if act = "heart" or act = "unheart" then
        on = act = "heart"
        m.menuAsk = api(userPath("/UserFavoriteItems/" + card.itemId), "onCardSaved", iff(on, "POST", "DELETE"))
        changeCard(card, { heart: on })
    else
        playAll(card.itemId, card.kind, act, card.media)
    end if
end sub

sub onCardSaved(event as object)
    if not event.getData().ok then toast("That couldn't be saved. The server doesn't answer.")
end sub

' A changed copy takes the card's place, so it is drawn again
sub changeCard(card as object, fields as object)
    parent = card.getParent()
    if parent = invalid then return
    fresh = card.clone(true)
    fresh.update(fields, true)
    for i = 0 to parent.getChildCount() - 1
        if parent.getChild(i).isSameNode(card) then
            parent.replaceChild(fresh, i)
            return
        end if
    end for
end sub

function iff(yes as boolean, a as dynamic, b as dynamic) as dynamic
    if yes then return a
    return b
end function

' Play on the remote, on a card
sub playCard(card as dynamic)
    if card = invalid then return
    if isVideo(card.kind) or card.kind = "TvChannel" or card.kind = "Chapter" then
        openPage("PlayerPage", { id: card.itemId, at: card.start })
    else if card.kind = "Audio" or card.kind = "Photo" then
        openCard(card)
    else if card.kind = "Series" then
        playAll(card.itemId, card.kind, "first")
    else
        cardMenu(card)
    end if
end sub

' how: all, shuffle, first (the first one not watched yet), queue or mix
sub playAll(id as string, kind as string, how as string, media = "" as string)
    m.queueHow = how
    order = "ParentIndexNumber,IndexNumber,SortName"
    if how = "shuffle" then order = "Random"
    if how = "mix" then
        path = "/Items/" + id + "/InstantMix?limit=100"
    else if how = "first" and kind = "Series" then
        path = "/Shows/NextUp?limit=1&enableResumable=true&seriesId=" + id
    else if kind = "Audio" then
        path = "/Items?ids=" + id
    else if kind = "Series" or kind = "Season" then
        path = "/Items?recursive=true&includeItemTypes=Episode&isMissing=false&limit=300&sortBy=" + order + "&parentId=" + id
        if how = "first" then path += "&filters=IsUnplayed"
    else if kind = "Playlist" then
        path = "/Playlists/" + id + "/Items?limit=300"
    else if kind = "MusicArtist" then
        path = "/Items?recursive=true&includeItemTypes=Audio&limit=300&sortBy=" + iff(how = "shuffle", "Random", "Album,ParentIndexNumber,IndexNumber") + "&artistIds=" + id
    else if kind = "MusicAlbum" then
        path = "/Items?recursive=true&includeItemTypes=Audio&limit=300&sortBy=" + order + "&parentId=" + id
    else
        path = "/Items?recursive=true&mediaTypes=Video&limit=300&sortBy=" + iff(how = "shuffle", "Random", "SortName") + "&parentId=" + id
    end if
    m.queueAsk = api(userPath(path), "onQueueFound", "GET", invalid, kind)
end sub

sub onQueueFound(event as object)
    answer = event.getData()
    items = listOf(answer.data)
    if items.count() = 0 then
        toast(iff(answer.ok, "There is nothing to play here.", "The server doesn't answer right now."))
        return
    end if
    if m.queueHow = "shuffle" and answer.tag = "Playlist" then
        for i = items.count() - 1 to 1 step -1
            n = rnd(i + 1) - 1
            other = items[i]
            items[i] = items[n]
            items[n] = other
        end for
    end if
    if said(items[0].MediaType) = "Audio" then
        tunes = []
        for each item in items
            if said(item.MediaType) = "Audio" then tunes.push(tuneOf(item))
        end for
        if m.queueHow = "queue" then
            m.global.bettsApp.callFunc("addMusic", tunes)
        else
            m.global.bettsApp.callFunc("playMusic", tunes, 0)
            openPage("ListPage", { kind: "queue" })
        end if
        return
    end if
    ids = []
    for each item in items
        ids.push(item.Id)
    end for
    if ids.count() = 1 or m.queueHow = "first" then
        openPage("PlayerPage", { id: ids[0] })
    else
        openPage("PlayerPage", { queue: ids, start: true })
    end if
end sub

' Shows a list to pick from on top of a page. handler gets the number of the option.
sub pickFrom(title as string, options as object, handler as string)
    m.picker = part("ChoiceList")
    m.picker.title = title
    m.picker.options = options
    m.picker.observeField("chosen", handler)
    m.picker.observeField("closed", "onPickerClosed")
    m.top.appendChild(m.picker)
    m.picker.callFunc("begin")
    m.picker.setFocus(true)
end sub

' A question or a long text in Roku's own style. handler looks at m.dialog.buttonSelected and calls closeAsk().
sub askDialog(title as string, lines as object, buttons as object, handler as string)
    dialog = CreateObject("roSGNode", "StandardMessageDialog")
    dialog.title = title
    dialog.message = lines
    dialog.buttons = buttons
    m.dialog = dialog
    dialog.observeField("buttonSelected", handler)
    dialog.observeField("wasClosed", "onAskClosed")
    m.top.getScene().dialog = dialog
end sub

sub closeAsk()
    if m.dialog <> invalid then m.dialog.close = true
end sub

sub onAskClosed()
    m.dialog = invalid
    m.top.callFunc("giveFocus")
end sub

sub onPickerClosed()
    closePicker()
end sub

sub closePicker()
    if m.picker = invalid then return
    m.top.removeChild(m.picker)
    m.picker = invalid
    m.top.callFunc("giveFocus")
end sub

' What the top bar does on every page but home
sub barChosen(chosen as string, page as string)
    app = m.global.bettsApp
    if chosen = "menu" then
        app.callFunc("showMenu", page)
    else if chosen = "user" then
        app.callFunc("signOut")
    else if chosen = "settings" then
        app.callFunc("showSettings")
    else
        app.callFunc("goHome")
        if chosen = "favorites" then openPage("FavoritesPage")
        if chosen = "search" then openPage("SearchPage")
    end if
end sub
