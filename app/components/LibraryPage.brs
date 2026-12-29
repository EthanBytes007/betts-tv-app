' Everything in a library, a collection, or with one person in it.
sub init()
    m.place = "grid"
    m.tool = 0
    m.sort = 0
    m.unwatched = false
    m.hearts = false
    m.letter = ""
    m.total = 0
    m.loading = false
end sub

sub begin()
    m.grid = m.top.findNode("grid")
    m.grid.itemComponentName = partName("Card")
    m.grid.observeField("itemSelected", "onSelected")
    m.grid.observeField("itemFocused", "onFocused")
    name = m.top.findNode("name")
    name.font = fontOf(54, true)
    name.width = 0
    name.text = shorter(m.top.args.name, 28)
    count = m.top.findNode("count")
    count.font = fontOf(34)
    count.color = "#a9a9b4"
    count.translation = [96 + name.boundingRect().width + 28, 76]
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.findNode("empty").font = fontOf(34)
    onTick()
    m.sorts = [
        { text: "Name", by: "SortName", down: false }
        { text: "Date added", by: "DateCreated,SortName", down: true }
        { text: "Release date", by: "PremiereDate,ProductionYear,SortName", down: true }
        { text: "Community rating", by: "CommunityRating,SortName", down: true }
        { text: "Critic rating", by: "CriticRating,SortName", down: true }
        { text: "Parental rating", by: "OfficialRating,SortName", down: false }
        { text: "Last played", by: "DatePlayed,SortName", down: true }
        { text: "Length", by: "Runtime,SortName", down: true }
        { text: "Random", by: "Random", down: false }
    ]
    m.key = "sort-" + m.top.args.id
    kept = saved(m.key)
    if kept <> "" then m.sort = kept.toInt()
    if m.sort >= m.sorts.count() then m.sort = 0
    m.turned = saved(m.key + "-turned") = "yes"
    m.looks = [
        { id: "medium", text: "Posters", cols: 7, shape: "poster" }
        { id: "small", text: "Small posters", cols: 9, shape: "poster" }
        { id: "big", text: "Large posters", cols: 5, shape: "poster" }
        { id: "wide", text: "Wide pictures", cols: 4, shape: "wide" }
    ]
    m.how = 0
    for i = 0 to m.looks.count() - 1
        if m.looks[i].id = saved("grid-" + m.top.args.id) then m.how = i
    end for
    ' What a library can be looked at by
    kind = said(m.top.args.kind)
    m.views = []
    if kind = "music" then
        m.views = [["MusicAlbum", "Albums"], ["AlbumArtist", "Album artists"], ["Artist", "Artists"], ["Audio", "Songs"], ["Playlist", "Playlists"], ["MusicGenre", "Genres"]]
    else if kind = "movies" then
        m.views = [["Movie", "Movies"], ["BoxSet", "Collections"], ["Genre", "Genres"]]
    else if kind = "tvshows" then
        m.views = [["Series", "Shows"], ["Episode", "Episodes"], ["Genre", "Genres"]]
    end if
    m.view = 0
    arrange()
    m.tools = []
    list = [["sort", "sort", "Sort"]]
    music = kind = "music" or kind = "artist" or m.top.args.music = true
    if not music and kind <> "photos" then list.push(["unwatch", "unwatch", "Unwatched"])
    list.push(["heart", "heart", "Favorites"])
    if kind <> "artist" and kind <> "inside" then list.push(["letter", "jump-letter", "Letter"])
    if m.views.count() > 0 then list.push(["view", "filter", "Show"])
    if kind = "artist" or kind = "inside" then
        list.unshift(["shuffle", "shuffle", "Shuffle"])
        list.unshift(["all", "play", "Play all"])
        if kind = "artist" then list.push(["mix", "mix", "Instant mix"])
    end if
    if not music then list.push(["grid", "grid", "Pictures"])
    list.push(["settings", "settings", "Settings"])
    list.push(["house", "house", "Home"])
    x = 1652 - list.count() * 82
    for each tool in list
        node = m.top.findNode("tools").createChild("Group")
        node.translation = [x, 54]
        plate = addPicture(node, asset("images/circle.png"), 0, 0, 76, 76, "#ffffff")
        icon = addIcon(node, tool[1], 18, 18, 40)
        words = addLabel(node, tool[2], 22, false, -42, 80, "#ffffff", 160)
        words.horizAlign = "center"
        m.tools.push({ id: tool[0], plate: plate, icon: icon, words: words })
        x += 82
    end for
    m.top.observeField("focusedChild", "light")
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    light()
    reload()
end sub

function shorter(words as string, most as integer) as string
    if len(words) <= most then return words
    return left(words, most - 1).trim() + "..."
end function

' Which kind of title the grid shows now
function kindNow() as string
    if m.views.count() > 0 then return m.views[m.view][0]
    return ""
end function

' The size and number of the cards
sub arrange()
    now = kindNow()
    kind = said(m.top.args.kind)
    style = m.looks[m.how]
    cols = style.cols
    m.shape = style.shape
    if now = "MusicAlbum" or now = "Audio" or now = "Playlist" or kind = "artist" or kind = "playlists" or (kind = "genre" and m.top.args.music = true) then m.shape = "square"
    if now = "AlbumArtist" or now = "Artist" then m.shape = "person"
    if now = "Genre" or now = "MusicGenre" or now = "Episode" or m.photos = true or kind = "photos" or kind = "homevideos" or kind = "musicvideos" then m.shape = "wide"
    if m.shape = "square" or m.shape = "person" then cols = 6
    if m.shape = "wide" then cols = 4
    wide = int(1728 / cols) + iff(cols = 4, 0, 1)
    inner = wide - 32
    high = inner * 1.5
    if m.shape = "square" or m.shape = "person" then high = inner
    if m.shape = "wide" then high = inner * 0.5625
    m.cols = cols
    m.grid.numColumns = cols
    m.grid.numRows = int(1000 / (high + 100)) + 1
    m.grid.itemSpacing = [8, 10]
    m.grid.itemSize = [wide - 1, high + 106]
end sub

sub shown()
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    ' Hearts and check marks may have changed
    if m.grid.content <> invalid and m.grid.itemFocused >= 0 then
        card = m.grid.content.getChild(m.grid.itemFocused)
        if card <> invalid then m.one = api(userPath("/Items/" + card.itemId), "onOne", "GET", invalid, m.grid.itemFocused.toStr())
    end if
end sub

sub onOne(event as object)
    answer = event.getData()
    if not answer.ok or m.grid.content = invalid then return
    card = m.grid.content.getChild(answer.tag.toInt())
    if card = invalid or card.itemId <> answer.data.Id then return
    fresh = gridCard(answer.data)
    m.grid.content.replaceChild(fresh, answer.tag.toInt())
end sub

' With room around it for the frame
function gridCard(item as object) as object
    card = cardOf(item, m.shape)
    if item.Type = "Genre" or item.Type = "MusicGenre" then
        card.info = m.top.args.id
        card.icon = "masks"
    else if m.shape = "poster" and shapeOf(card.kind) = "wide" then
        card.picture = posterUrl(item, 220, 330)
    end if
    card.margin = 12
    return card
end function

sub hidden()
end sub

sub onLook()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
end sub

function question(first as integer) as string
    args = m.top.args
    sort = m.sorts[m.sort]
    now = kindNow()
    rest = "startIndex=" + first.toStr() + "&limit=70&sortBy=" + sort.by + "&enableTotalRecordCount=true"
    down = sort.down
    if m.turned then down = not down
    rest += iff(down, "&sortOrder=Descending", "&sortOrder=Ascending")
    filters = []
    if m.unwatched then filters.push("IsUnplayed")
    if m.hearts then filters.push("IsFavorite")
    if m.letter <> "" then rest += "&nameStartsWithOrGreater=" + m.letter
    rest += cardFields()
    if now = "AlbumArtist" or now = "Artist" then
        if m.hearts then rest += "&isFavorite=true"
        return userPath(iff(now = "Artist", "/Artists?", "/Artists/AlbumArtists?") + rest + "&parentId=" + args.id)
    else if now = "MusicGenre" or now = "Genre" then
        if now = "Genre" then rest += "&includeItemTypes=" + m.views[0][0]
        return userPath(iff(now = "Genre", "/Genres?", "/MusicGenres?") + rest + "&parentId=" + args.id)
    end if
    if filters.count() > 0 then rest += "&filters=" + filters.join(",")
    path = "/Items?" + rest
    if now = "Playlist" or args.kind = "playlists" then
        path += "&recursive=true&includeItemTypes=Playlist"
    else if now = "BoxSet" then
        path += "&recursive=true&includeItemTypes=BoxSet"
    else if now <> "" then
        path += "&recursive=true&includeItemTypes=" + now + "&parentId=" + args.id
    else if args.kind = "artist" then
        path += "&recursive=true&includeItemTypes=MusicAlbum&albumArtistIds=" + args.id
    else if args.kind = "genre" then
        path += "&recursive=true&includeItemTypes=" + iff(args.music = true, "MusicAlbum", "Movie,Series") + "&genreIds=" + args.id
        if said(args.inside) <> "" then path += "&parentId=" + args.inside
    else if args.kind = "boxsets" then
        path += "&recursive=true&includeItemTypes=BoxSet&parentId=" + args.id
    else if args.kind = "musicvideos" then
        path += "&recursive=true&includeItemTypes=MusicVideo,Video&parentId=" + args.id
    else if args.kind = "inside" or args.kind = "homevideos" or args.kind = "photos" or args.kind = "folders" then
        path += "&parentId=" + args.id
    else
        path += "&recursive=true&includeItemTypes=Movie,Series,Video&parentId=" + args.id
    end if
    return userPath(path)
end function

sub reload()
    m.run = said(m.run) + "x"
    m.grid.content = CreateObject("roSGNode", "ContentNode")
    m.top.findNode("empty").text = "Loading..."
    m.loading = true
    m.asked = api(question(0), "onItems", "GET", invalid, m.run)
end sub

sub onItems(event as object)
    answer = event.getData()
    if answer.tag <> m.run then return
    m.loading = false
    if not answer.ok then
        if m.grid.content.getChildCount() = 0 then m.top.findNode("empty").text = "The server doesn't answer right now."
        return
    end if
    items = listOf(answer.data)
    m.total = int(number(answer.data.TotalRecordCount))
    if m.total < items.count() then m.total = items.count()
    m.top.findNode("count").text = m.total.toStr()
    ' Folders with photos in them get wide pictures
    if m.grid.content.getChildCount() = 0 and items.count() > 0 and items[0].Type = "Photo" and m.photos <> true then
        m.photos = true
        arrange()
    end if
    cards = []
    for each item in items
        cards.push(gridCard(item))
    end for
    first = m.grid.content.getChildCount() = 0
    m.grid.content.appendChildren(cards)
    if m.total = 0 then
        words = "There is nothing here yet."
        if m.unwatched or m.hearts or m.letter <> "" then words = "Nothing matches. Change the choices at the top."
        m.top.findNode("empty").text = words
        m.place = "tools"
    else
        m.top.findNode("empty").text = ""
    end if
    if first and m.top.isInFocusChain() then giveFocus()
end sub

sub onFocused()
    have = m.grid.content.getChildCount()
    if not m.loading and have < m.total and m.grid.itemFocused > have - 4 * m.cols then
        m.loading = true
        m.asked = api(question(have), "onItems", "GET", invalid, m.run)
    end if
end sub

sub onSelected()
    openCard(m.grid.content.getChild(m.grid.itemSelected))
end sub

sub light()
    inside = m.top.isInFocusChain() and m.place = "tools"
    for i = 0 to m.tools.count() - 1
        tool = m.tools[i]
        on = inside and i = m.tool
        active = (tool.id = "unwatch" and m.unwatched) or (tool.id = "heart" and m.hearts) or (tool.id = "letter" and m.letter <> "") or (tool.id = "sort" and (m.sort > 0 or m.turned)) or (tool.id = "view" and m.view > 0)
        tool.words.visible = on
        if on then tool.plate.opacity = 1 else tool.plate.opacity = 0
        if on then
            tool.icon.blendColor = "#101014"
        else if active then
            tool.icon.blendColor = tone("lamp")
        else
            tool.icon.blendColor = "#ffffff"
        end if
    end for
end sub

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    if m.place = "grid" and m.grid.content <> invalid and m.grid.content.getChildCount() > 0 then
        m.grid.setFocus(true)
    else
        m.top.findNode("tools").setFocus(true)
    end if
    light()
end sub

sub useTool()
    id = m.tools[m.tool].id
    if id = "house" then
        m.global.bettsApp.callFunc("goHome")
    else if id = "settings" then
        m.global.bettsApp.callFunc("showSettings")
    else if id = "unwatch" then
        m.unwatched = not m.unwatched
        reload()
    else if id = "heart" then
        m.hearts = not m.hearts
        reload()
    else if id = "sort" then
        options = []
        for i = 0 to m.sorts.count() - 1
            options.push({ text: m.sorts[i].text, on: i = m.sort })
        end for
        options.push({ text: iff(m.turned, "Usual order", "Other way around"), on: false })
        pickFrom("Sort by", options, "onSort")
    else if id = "view" then
        options = []
        for i = 0 to m.views.count() - 1
            options.push({ text: m.views[i][1], on: i = m.view })
        end for
        pickFrom("Show", options, "onView")
    else if id = "grid" then
        options = []
        for i = 0 to m.looks.count() - 1
            options.push({ text: m.looks[i].text, on: i = m.how })
        end for
        pickFrom("Pictures", options, "onGrid")
    else if id = "all" or id = "shuffle" or id = "mix" then
        playAll(m.top.args.id, iff(m.top.args.kind = "artist", "MusicArtist", "Folder"), id)
    else if id = "letter" then
        m.letters = ["", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"]
        options = []
        for each letter in m.letters
            words = letter
            if letter = "" then words = "From the start"
            options.push({ text: words, on: letter = m.letter })
        end for
        pickFrom("Jump to", options, "onLetter")
    end if
    light()
end sub

sub onView()
    m.view = m.picker.chosen
    m.letter = ""
    m.place = "grid"
    closePicker()
    arrange()
    reload()
end sub

sub onGrid()
    m.how = m.picker.chosen
    save("grid-" + m.top.args.id, m.looks[m.how].id)
    m.place = "grid"
    closePicker()
    arrange()
    reload()
end sub

sub onSort()
    if m.picker.chosen = m.sorts.count() then
        m.turned = not m.turned
    else
        m.sort = m.picker.chosen
        m.turned = false
    end if
    save(m.key, m.sort.toStr())
    save(m.key + "-turned", iff(m.turned, "yes", "no"))
    m.place = "grid"
    closePicker()
    reload()
end sub

sub onLetter()
    m.letter = m.letters[m.picker.chosen]
    if m.letter <> "" then
        m.sort = 0
        m.turned = false
    end if
    m.place = "grid"
    closePicker()
    reload()
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "grid" then
        ' The press that opened a title also comes by here: it is not for the buttons at the top
        if not m.grid.isInFocusChain() then return false
        if key = "up" then
            m.place = "tools"
            giveFocus()
            return true
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", m.top.args.id)
            return true
        else if key = "play" then
            playCard(m.grid.content.getChild(m.grid.itemFocused))
            return true
        else if key = "options" then
            cardMenu(m.grid.content.getChild(m.grid.itemFocused))
            return true
        end if
        return false
    end if
    if key = "left" then
        if m.tool > 0 then m.tool -= 1 else m.global.bettsApp.callFunc("showMenu", m.top.args.id)
    else if key = "right" then
        if m.tool < m.tools.count() - 1 then m.tool += 1
    else if key = "OK" then
        useTool()
        return true
    else if key = "down" then
        m.place = "grid"
        giveFocus()
        return true
    else
        return key = "up"
    end if
    light()
    return true
end function
