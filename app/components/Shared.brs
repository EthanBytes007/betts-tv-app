' Helpers that every part of the app uses. m.global holds what they share:
'   bettsApp      the BettsApp node, for moving between pages
'   bettsApi      the task that talks to Jellyfin
'   bettsSession  { server, token, userId, userName, deviceId, device }
'   bettsLook     the look of the season, bettsSettings the wording and banner of settings.json
'   bettsAsset    where the app's own pictures and fonts are

function appVersion() as string
    return "1.5.0"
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
    if item.Type = "Episode" and tagOf(item, "Primary") <> "" then return imageUrl(item.Id, "Primary", tagOf(item, "Primary"), width, height)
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
    data = { title: said(item.Name), line2: "", itemId: said(item.Id), kind: said(item.Type), shape: shape, picture: "", icon: "movie", progress: 0.0, count: 0, done: false, heart: false, collection: said(item.CollectionType), seriesId: said(item.SeriesId), art: "", margin: 0 }
    person = shape = "person"
    if shape = "wide" then
        data.picture = wideUrl(item, 448, 252)
    else if shape = "folder" then
        if tagOf(item, "Primary") <> "" then data.picture = imageUrl(item.Id, "Primary", tagOf(item, "Primary"), 448, 252)
        data.icon = "folder"
    else if person then
        if said(item.PrimaryImageTag) <> "" then data.picture = imageUrl(item.Id, "Primary", item.PrimaryImageTag, 240, 240)
        data.icon = "user"
        data.line2 = said(item.Role)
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
    else if not person and shape <> "folder" then
        data.line2 = said(item.ProductionYear)
    end if
    user = item.UserData
    if user <> invalid and not person then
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

function cardSize(shape as string) as object
    if shape = "wide" or shape = "folder" then return [448, 336]
    if shape = "person" then return [240, 330]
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

sub fillRows(list as object, rows as object, shapes as object)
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
end sub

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
end sub

' Opens whatever a card stands for
sub openCard(card as object)
    kind = card.kind
    if kind = "Movie" or kind = "Series" or kind = "Season" or kind = "Episode" or kind = "Video" or kind = "MusicVideo" then
        openPage("TitlePage", { id: card.itemId })
    else if kind = "Person" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: "person" })
    else if kind = "CollectionFolder" or kind = "UserView" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: card.collection })
    else if kind = "BoxSet" or kind = "Folder" or kind = "PhotoAlbum" then
        openPage("LibraryPage", { id: card.itemId, name: card.title, kind: "inside" })
    else
        toast("This can't be opened on Roku yet.")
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
