' An album, a playlist, or what is playing now: the cover on the left and the songs on the right.
sub init()
    m.place = "list"
    m.at = 0
    m.buttons = []
    m.items = []
    m.item = invalid
    m.drawn = ""
end sub

sub begin()
    m.queue = m.top.args.kind = "queue"
    m.list = m.top.findNode("list")
    m.list.itemComponentName = partName("TrackRow")
    m.list.observeField("itemSelected", "onSelected")
    m.top.findNode("name").font = fontOf(42, true)
    m.top.findNode("meta").font = fontOf(28)
    m.top.findNode("meta").color = "#c9c9d2"
    m.top.findNode("time").font = fontOf(24)
    m.top.findNode("empty").font = fontOf(34)
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.observeField("focusedChild", "light")
    m.top.findNode("leave").observeField("fire", "onLeave")
    if m.queue then
        m.global.observeField("bettsMusic", "drawQueue")
        drawQueue()
    else
        m.top.findNode("empty").text = "Loading..."
        m.itemAsk = api(userPath("/Items/" + m.top.args.id), "onItem")
    end if
    onTick()
    backgroundPicture()
end sub

' The music is over. Only when this page is the one on the screen: a movie may be in front of it.
sub onLeave()
    if m.top.visible and not m.global.bettsMusic.on then m.global.bettsApp.callFunc("goBack")
end sub

sub shown()
    backgroundPicture()
    m.top.findNode("tick").control = "start"
    if m.queue and not m.global.bettsMusic.on then m.top.findNode("leave").control = "start"
end sub

sub hidden()
    m.top.findNode("tick").control = "stop"
end sub

sub onLook()
    light()
end sub

sub backgroundPicture()
    if not m.top.visible then return
    uri = ""
    if m.item <> invalid then uri = backdropUrl(m.item)
    m.global.bettsApp.callFunc("backdrop", uri, 0.78, false)
end sub

sub drawCover(uri as string)
    cover = m.top.findNode("cover")
    cover.removeChildrenIndex(cover.getChildCount(), 0)
    addShape(cover, "r20", 0, 0, 480, 480, tone("surface"))
    addIcon(cover, "album", 176, 176, 128, "#ffffff55")
    if uri = "" then return
    mask = cover.createChild("MaskGroup")
    mask.maskUri = asset("images/mask-cover.png")
    mask.maskSize = [480, 480]
    picture = addPicture(mask, uri, 0, 0, 480, 480)
    picture.loadDisplayMode = "scaleToZoom"
end sub

' ---------- An album or a playlist ----------

sub onItem(event as object)
    answer = event.getData()
    if not answer.ok or answer.data = invalid then
        m.top.findNode("empty").text = "This can't be opened right now."
        return
    end if
    m.item = answer.data
    backgroundPicture()
    uri = ""
    if tagOf(m.item, "Primary") <> "" then uri = imageUrl(m.item.Id, "Primary", tagOf(m.item, "Primary"), 480, 480)
    drawCover(uri)
    m.top.findNode("name").text = said(m.item.Name)
    m.top.findNode("meta").text = joined([m.item.AlbumArtist, m.item.ProductionYear, lengthOf(m.item.RunTimeTicks)], "   ")
    drawButtons([["all", "play", "Play all"], ["shuffle", "shuffle", "Shuffle"], ["queue", "add", "Add to queue"], ["heart", "heart", "Favorite"]])
    if m.item.Type = "Playlist" then
        path = "/Playlists/" + m.item.Id + "/Items?limit=500"
    else
        path = "/Items?parentId=" + m.item.Id + "&recursive=true&includeItemTypes=Audio&limit=500&sortBy=ParentIndexNumber,IndexNumber,SortName"
    end if
    m.listAsk = api(userPath(path + cardFields()), "onItems")
end sub

sub onItems(event as object)
    m.items = listOf(event.getData().data)
    rows = []
    n = 0
    for each item in m.items
        n += 1
        number1 = n.toStr()
        if m.item.Type = "MusicAlbum" and item.IndexNumber <> invalid then number1 = item.IndexNumber.toStr()
        card = cardOf(item, "square")
        name = card.title
        if item.Type = "Episode" then name = joined([item.SeriesName, item.Name], ": ")
        line2 = card.line2
        if m.item.Type = "MusicAlbum" and line2 = said(m.item.AlbumArtist) then line2 = ""
        rows.push(rowFor(card, number1, name, line2, card.seconds, false))
    end for
    fill(rows)
    m.top.findNode("empty").text = iff(rows.count() = 0, "There is nothing in here.", "")
    if rows.count() = 0 then m.place = "buttons"
    if m.top.isInFocusChain() then giveFocus()
end sub

function rowFor(card as object, number1 as string, name as string, line2 as string, seconds as double, now as boolean) as object
    card.update({ number: number1, title: name, under: line2, span: iff(seconds > 0, timeText(seconds), ""), now: now }, true)
    return card
end function

sub fill(rows as object)
    root = CreateObject("roSGNode", "ContentNode")
    root.appendChildren(rows)
    m.list.content = root
end sub

' ---------- What is playing now ----------

sub drawQueue()
    music = m.global.bettsMusic
    if not music.on then
        ' Not right away: this runs in the middle of what the app was doing
        if m.top.visible then m.top.findNode("leave").control = "start"
        return
    end if
    tune = music.tunes[music.at]
    if m.cover <> tune.picture then
        m.cover = tune.picture
        ' The same picture, only larger
        drawCover(tune.picture.replace("fillWidth=240&fillHeight=240", "fillWidth=480&fillHeight=480"))
    end if
    m.top.findNode("name").text = tune.title
    m.top.findNode("meta").text = tune.artist
    m.top.findNode("line").visible = true
    m.top.findNode("done").color = tone("lamp")
    names = { off: "Repeat: off", all: "Repeat: all", one: "Repeat: this song" }
    drawButtons([["before", "previous", "Previous"], ["toggle", iff(music.playing, "pause", "play"), iff(music.playing, "Pause", "Play")], ["next", "next", "Next"], ["mixup", "shuffle", "Shuffle"], ["repeat", "loop", names[music.repeat]], ["stop", "trash", "Clear"]])
    signature = music.at.toStr()
    for each one in music.tunes
        signature += one.id
    end for
    if signature <> m.drawn then
        spot = m.list.itemFocused
        first = m.drawn = ""
        m.drawn = signature
        rows = []
        for i = 0 to music.tunes.count() - 1
            one = music.tunes[i]
            card = cardOf({ Id: one.id, Name: one.title, Type: "Audio" }, "square")
            card.picture = one.picture
            rows.push(rowFor(card, (i + 1).toStr(), one.title, one.artist, one.seconds, i = music.at))
        end for
        fill(rows)
        if first or spot < 0 then spot = music.at
        if spot >= rows.count() then spot = rows.count() - 1
        m.list.jumpToItem = spot
    end if
    onTick()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
    music = m.global.bettsMusic
    if not m.queue or not music.on then return
    player = m.global.bettsPlayer
    total = music.seconds
    if total <= 0 then total = player.duration
    if total <= 0 then return
    share = player.position / total
    if share > 1 then share = 1
    m.top.findNode("done").width = 480 * share
    m.top.findNode("time").text = timeText(player.position) + " / " + timeText(total)
end sub

' ---------- The buttons ----------

sub drawButtons(list as object)
    group = m.top.findNode("buttons")
    group.removeChildrenIndex(group.getChildCount(), 0)
    m.buttons = []
    x = 0
    for each one in list
        plate = addPicture(group, asset("images/circle.png"), x, 0, 76, 76, "#ffffff")
        icon = addIcon(group, one[1], x + 18, 18, 40)
        label = addLabel(group, one[2], 22, false, x - 62, 82, "#ffffff", 200)
        label.horizAlign = "center"
        if x = 0 then
            label.translation = [0, 82]
            label.horizAlign = "left"
        end if
        m.buttons.push({ id: one[0], plate: plate, icon: icon, label: label })
        x += 88
    end for
    if m.at >= m.buttons.count() then m.at = 0
    light()
end sub

sub light()
    inside = m.top.isInFocusChain() and m.place = "buttons"
    for i = 0 to m.buttons.count() - 1
        one = m.buttons[i]
        on = inside and i = m.at
        one.label.visible = on
        one.plate.opacity = iff(on, 1, 0.2)
        ink = iff(on, "#101014", "#ffffff")
        if one.id = "heart" and m.item <> invalid and m.item.UserData <> invalid and m.item.UserData.IsFavorite = true then ink = iff(on, "#d3202a", tone("lamp"))
        if one.id = "repeat" and m.global.bettsMusic.repeat <> "off" then ink = iff(on, "#b56a00", tone("lamp"))
        one.icon.blendColor = ink
    end for
end sub

sub useButton()
    id = m.buttons[m.at].id
    app = m.global.bettsApp
    if m.queue then
        app.callFunc("musicDo", iff(id = "mixup", "shuffle", id))
    else if id = "heart" then
        on = m.item.UserData.IsFavorite <> true
        user = m.item.UserData
        user.IsFavorite = on
        m.item.UserData = user
        m.heartAsk = api(userPath("/UserFavoriteItems/" + m.item.Id), "onCardSaved", iff(on, "POST", "DELETE"))
        light()
    else
        playAll(m.item.Id, m.item.Type, id, said(m.item.MediaType))
    end if
end sub

sub onSelected()
    at = m.list.itemSelected
    card = m.list.content.getChild(at)
    if m.queue then
        m.global.bettsApp.callFunc("musicDo", "to", at)
    else if card.kind = "Audio" then
        openCard(card)
    else
        ids = []
        for each item in m.items
            ids.push(item.Id)
        end for
        openPage("PlayerPage", { queue: ids, from: at })
    end if
end sub

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
    else if m.place = "list" and m.list.content <> invalid and m.list.content.getChildCount() > 0 then
        m.list.setFocus(true)
    else
        m.top.findNode("buttons").setFocus(true)
    end if
    light()
end sub

sub onQueueMenu()
    chosen = m.picker.chosen
    closePicker()
    if chosen = 0 then m.global.bettsApp.callFunc("musicDo", "to", m.menuAt)
    if chosen = 1 then m.global.bettsApp.callFunc("musicDo", "remove", m.menuAt)
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "list" then
        if key = "left" then
            m.place = "buttons"
            giveFocus()
            return true
        else if key = "options" then
            m.menuAt = m.list.itemFocused
            if m.queue then
                pickFrom("Song", [{ text: "Play", on: false }, { text: "Remove from queue", on: false }], "onQueueMenu")
            else
                cardMenu(m.list.content.getChild(m.menuAt))
            end if
            return true
        end if
        return key = "up" or key = "right"
    end if
    if key = "left" then
        if m.at > 0 then m.at -= 1 else m.global.bettsApp.callFunc("showMenu", "")
    else if key = "right" then
        if m.at < m.buttons.count() - 1 then
            m.at += 1
        else
            m.place = "list"
            giveFocus()
        end if
    else if key = "up" then
        m.place = "list"
        giveFocus()
    else if key = "OK" and m.buttons.count() > 0 then
        useButton()
        return true
    else
        return key = "down"
    end if
    light()
    return true
end function
