' Home: the showcase with new titles, and under it the rows.
sub init()
    m.slides = []
    m.index = 0
    m.place = "banner" ' bar, banner or rows
    m.button = 0
    m.views = []
    m.found = {}
    m.waiting = 0
    m.shape = []
    m.signature = ""
    m.loadedAt = 0
end sub

sub begin()
    m.rows = m.top.findNode("rows")
    dressRows(m.rows)
    m.rows.observeField("rowItemSelected", "onSelected")
    m.rows.observeField("rowItemFocused", "onFocused")
    m.bar = part("TopBar")
    m.top.findNode("bar").appendChild(m.bar)
    m.bar.current = "home"
    m.bar.callFunc("begin")
    m.bar.observeField("chosen", "onBar")
    m.bar.focusedItem = "home"

    m.title = m.top.findNode("bannerTitle")
    m.title.font = fontOf(84, true)
    m.logo = m.top.findNode("bannerLogo")
    m.logo.observeField("loadStatus", "onLogo")
    m.meta = m.top.findNode("bannerMeta")
    m.meta.font = fontOf(28, true)
    m.meta.color = "#e8e8ee"
    m.text = m.top.findNode("bannerText")
    m.text.font = fontOf(27)
    m.text.color = "#e8e8ee"
    m.top.findNode("empty").font = fontOf(34)
    m.top.findNode("empty").text = "Loading..."
    m.top.findNode("empty").visible = true
    m.top.findNode("banner").visible = false
    m.top.findNode("turn").observeField("fire", "onTurn")
    m.top.findNode("second").observeField("fire", "onSecond")
    m.top.findNode("fresh").observeField("fire", "load")
    m.top.findNode("later").observeField("fire", "load")
    m.top.findNode("fresh").control = "start"
    m.top.observeField("focusedChild", "light")
    seconds = number(bannerSetting("seconds", 9))
    if seconds >= 3 then m.top.findNode("turn").duration = seconds
    load()
end sub

function bannerSetting(name as string, standard as dynamic) as dynamic
    banner = m.global.bettsSettings.banner
    if type(banner) = "roAssociativeArray" and banner[name] <> invalid then return banner[name]
    return standard
end function

sub shown()
    m.bar.focusedItem = "home"
    if m.signature <> "" and m.waiting = 0 then build() ' music and settings show at once
    showPlace()
    load()
    ' The server may still be saving what was watched just now
    m.top.findNode("later").control = "start"
end sub

sub hidden()
    m.top.findNode("turn").control = "stop"
end sub

sub onLook()
    m.bar.look = m.top.look
    buildSlides() ' a holiday can have a slide of its own
end sub

' ---------- Loading ----------

sub load()
    if m.waiting > 0 or not m.top.visible then return ' coming back here loads it too
    m.waiting = 1
    m.asked = [api(userPath("/UserViews"), "onViews")]
end sub

sub onViews(event as object)
    answer = event.getData()
    if not answer.ok then
        m.waiting = 0
        if answer.code = 401 then
            toast("Please sign in again.")
            m.global.bettsApp.callFunc("signOut")
        else if m.signature = "" then
            m.top.findNode("empty").text = "The server doesn't answer. Trying again..."
            m.top.findNode("later").control = "start"
        end if
        return
    end if
    m.views = []
    libraries = []
    for each view in listOf(answer.data)
        kind = said(view.CollectionType)
        if kind <> "books" then
            m.views.push(view)
            libraries.push({ id: view.Id, name: view.Name, kind: kind })
        end if
    end for
    m.global.bettsLibraries = libraries
    m.found = {}
    hiddenOnes = {}
    excluded = session().settings
    if excluded <> invalid and excluded.LatestItemsExcludes <> invalid then
        for each id in excluded.LatestItemsExcludes
            hiddenOnes[id] = true
        end for
    end if
    ' All at once
    m.asked = []
    m.sections = sectionsOf()
    m.waiting = 0
    for each section in m.sections
        path = ""
        if section = "resume" then path = "/UserItems/Resume?limit=24&mediaTypes=Video"
        if section = "resumeaudio" then path = "/UserItems/Resume?limit=24&mediaTypes=Audio"
        if section = "nextup" then
            path = "/Shows/NextUp?limit=24&enableResumable=false"
            days = saved3("nextdays", "0").toInt()
            if days > 0 then
                since = CreateObject("roDateTime")
                since.fromSeconds(since.asSeconds() - days * 86400)
                path += "&nextUpDateCutoff=" + left(since.toISOString(), 10)
            end if
        end if
        if section = "livetv" and hasLive() then path = "/LiveTv/Programs/Recommended?isAiring=true&limit=20"
        if section = "activerecordings" and hasLive() then path = "/LiveTv/Recordings?limit=20"
        if path <> "" then want(path + cardFields(), section)
    end for
    ' The showcase needs the newest titles, also when the rows don't
    for each view in m.views
        kind = said(view.CollectionType)
        if hiddenOnes[view.Id] <> true then
            if kind = "" or kind = "movies" or kind = "tvshows" then
                want("/Items/Latest?limit=16&includeItemTypes=Movie,Episode&parentId=" + view.Id + cardFields() + ",DateCreated,DateLastMediaAdded", view.Id)
            else if kind = "music" or kind = "homevideos" or kind = "musicvideos" then
                want("/Items/Latest?limit=16&parentId=" + view.Id + cardFields(), view.Id)
            end if
        end if
    end for
    if m.waiting = 0 then build()
end sub

sub want(path as string, name as string)
    m.waiting += 1
    m.asked.push(api(userPath(path), "onFound", "GET", invalid, name))
end sub

function hasLive() as boolean
    for each view in m.views
        if said(view.CollectionType) = "livetv" then return true
    end for
    return false
end function

' The rows in the order that someone chose, on the website or here
function sectionsOf() as object
    usual = ["smalllibrarytiles", "resume", "resumeaudio", "resumebook", "livetv", "nextup", "latestmedia", "none", "none", "none"]
    list = []
    seen = {}
    for i = 0 to usual.count() - 1
        section = lcase(said(m.global.bettsPrefs["homesection" + i.toStr()]))
        if section = "" then section = usual[i]
        if section = "librarybuttons" then section = "smalllibrarytiles"
        if section <> "none" and seen[section] <> true then
            seen[section] = true
            list.push(section)
        end if
    end for
    return list
end function

sub onFound(event as object)
    answer = event.getData()
    if answer.ok then m.found[answer.tag] = listOf(answer.data)
    m.waiting -= 1
    if m.waiting <= 0 then
        m.waiting = 0
        build()
    end if
end sub

sub build()
    signature = ""
    for each view in m.views
        signature += view.Id + said(view.Name)
    end for
    signature += m.sections.join(",") + saved3("marks") + saved3("thumbs") + iff(m.global.bettsMusic.on, "music", "")
    for each name in m.found
        signature += name
        for each item in m.found[name]
            signature += said(item.Id)
            if item.UserData <> invalid then signature += said(item.UserData.PlayedPercentage) + said(item.UserData.Played) + said(item.UserData.UnplayedItemCount) + said(item.UserData.IsFavorite)
        end for
    end for
    m.top.findNode("empty").visible = false
    if signature = m.signature then return
    first = m.signature = ""
    m.signature = signature

    rows = []
    m.shape = []
    if m.global.bettsMusic.on then
        tune = m.global.bettsMusic.tunes[m.global.bettsMusic.at]
        row = CreateObject("roSGNode", "ContentNode")
        row.title = "Now playing"
        card = cardOf({ Id: tune.id, Name: tune.title, Type: "NowPlaying" }, "square")
        card.line2 = tune.artist
        card.picture = tune.picture
        row.appendChild(card)
        rows.push(row)
        m.shape.push("square")
    end if
    for each section in m.sections
        if section = "smalllibrarytiles" then addRow(rows, "My media", m.views, "folder")
        if section = "resume" then addRow(rows, "Continue watching", m.found.resume, "wide")
        if section = "resumeaudio" then addRow(rows, "Continue listening", m.found.resumeaudio, "square")
        if section = "nextup" then addRow(rows, "Next up", m.found.nextup, "wide")
        if section = "livetv" then addRow(rows, "On now", m.found.livetv, "wide")
        if section = "activerecordings" then addRow(rows, "Recordings", m.found.activerecordings, "wide")
        if section = "latestmedia" then
            for each view in m.views
                kind = said(view.CollectionType)
                shape = "poster"
                if kind = "music" then shape = "square"
                if kind = "homevideos" or kind = "musicvideos" then shape = "wide"
                addRow(rows, "Recently added in " + view.Name, m.found[view.Id], shape)
            end for
        end if
    end for
    if rows.count() = 0 then
        m.top.findNode("empty").text = "There is nothing here yet."
        m.top.findNode("empty").visible = true
    end if
    fillRows(m.rows, rows, m.shape, not first and m.place = "rows")
    buildSlides()
    if first then
        if m.slides.count() = 0 then m.place = "rows"
        showPlace()
    end if
end sub

sub addRow(rows as object, title as string, items as dynamic, shape as string)
    if items = invalid or items.count() = 0 then return
    rows.push(rowOf(title, items, shape))
    m.shape.push(shape)
end sub

' ---------- The showcase ----------

function whenOf(item as object) as string
    words = said(item.DateLastMediaAdded)
    if words = "" then words = said(item.DateCreated)
    now = CreateObject("roDateTime")
    now.fromSeconds(now.asSeconds() + 86400)
    if words > now.toISOString() then return "" ' a file dated in the future would stay in front for good
    return words
end function

sub buildSlides()
    all = []
    for each view in m.views
        items = m.found[view.Id]
        kind = said(view.CollectionType)
        if items <> invalid and (kind = "" or kind = "movies" or kind = "tvshows") then
            for each item in items
                all.push({ when: whenOf(item), item: item, library: view.Name })
            end for
        end if
    end for
    all.sortBy("when", "r")
    showing = ""
    if m.slides.count() > 0 and m.slides[m.index].item <> invalid then showing = m.slides[m.index].item.Id
    m.slides = []
    special = look().slide
    if type(special) = "roAssociativeArray" then m.slides.push({ special: special })
    seen = {}
    most = int(number(bannerSetting("titles", 8)))
    count = 0
    for each entry in all
        item = entry.item
        id = said(item.SeriesId)
        if id = "" then id = item.Id
        if seen[id] <> true and backdropUrl(item) <> "" and count < most then
            seen[id] = true
            count += 1
            m.slides.push({ item: item, tag: bannerLabel(item, entry.library) })
        end if
    end for
    at = -1
    for i = 0 to m.slides.count() - 1
        if m.slides[i].item <> invalid and m.slides[i].item.Id = showing then at = i
    end for
    ' When the title on show is gone, the next one takes its place
    if at < 0 then at = m.index
    if at >= m.slides.count() then at = 0
    drawDots()
    show(at)
end sub

sub show(at as integer)
    if m.slides.count() = 0 then return
    m.index = at mod m.slides.count()
    slide = m.slides[m.index]
    m.logo.visible = false
    m.logo.uri = ""
    m.title.visible = true
    m.top.findNode("second").control = "stop"
    if slide.special <> invalid then
        m.title.text = slide.special.title
        drawTag(slide.special.label)
        m.text.text = ""
        onSecond()
        if look().countdown = true then m.top.findNode("second").control = "start"
        button("play", slide.special.button, "", 0)
        m.buttons = 1
    else
        item = slide.item
        name = said(item.SeriesName)
        if name = "" then name = said(item.Name)
        m.title.text = name
        drawTag(slide.tag)
        m.meta.text = metaOf(item)
        m.text.text = said(item.Overview)
        logo = logoUrl(item)
        if logo <> "" then m.logo.uri = logo
        if item.Type = "Series" then
            button("play", "See episodes", "tv", 0)
            m.buttons = 1
        else
            words = "Play"
            if item.UserData <> invalid and number(item.UserData.PlaybackPositionTicks) > 0 then words = "Resume"
            width = button("play", words, "play", 0)
            button("more", "More info", "", width + 24)
            m.buttons = 2
        end if
    end if
    m.top.findNode("more").visible = m.buttons = 2
    if m.button >= m.buttons then m.button = 0
    dots = m.top.findNode("dots")
    if m.slides.count() > 1 then
        x = 0
        for i = m.slides.count() - 1 to 0 step -1
            dot = dots.getChild(i)
            wide = 13
            if i = m.index then wide = 38
            dot.width = wide
            x -= wide
            dot.translation = [x, 0]
            x -= 11
            if i = m.index then dot.opacity = 1 else dot.opacity = 0.45
        end for
    end if
    if m.place <> "rows" then art()
    light()
    restart()
end sub

' New Year's: the time that is left, or a welcome in January
sub onSecond()
    now = CreateObject("roDateTime")
    now.toLocalTime()
    if now.getMonth() = 1 then
        m.meta.text = "Welcome to " + now.getYear().toStr()
        return
    end if
    goal = CreateObject("roDateTime")
    goal.fromISO8601String((now.getYear() + 1).toStr() + "-01-01T00:00:00")
    rest = goal.asSeconds() - now.asSeconds()
    m.meta.text = (rest \ 86400).toStr() + "d " + (rest \ 3600 mod 24).toStr() + "h " + right("0" + (rest \ 60 mod 60).toStr(), 2) + "m " + right("0" + (rest mod 60).toStr(), 2) + "s until " + (now.getYear() + 1).toStr()
end sub

sub onLogo()
    if m.logo.loadStatus = "ready" and m.logo.uri <> "" then
        m.logo.visible = true
        m.title.visible = false
    end if
end sub

sub art()
    if not m.top.visible then return
    if m.slides.count() = 0 then
        m.global.bettsApp.callFunc("backdrop", "", 0, false, true)
        return
    end if
    slide = m.slides[m.index]
    uri = ""
    if slide.item <> invalid then uri = backdropUrl(slide.item) else uri = look().folder + "signin.jpg"
    m.global.bettsApp.callFunc("backdrop", uri, 0, true, true)
end sub

sub drawTag(words as string)
    group = m.top.findNode("tag")
    group.removeChildrenIndex(group.getChildCount(), 0)
    label = CreateObject("roSGNode", "Label")
    label.font = fontOf(30, true)
    label.text = words
    width = label.boundingRect().width + 52
    addShape(group, "r32", 0, 0, width, 64, "#ffffff40")
    label.width = width
    label.height = 64
    label.horizAlign = "center"
    label.vertAlign = "center"
    group.appendChild(label)
end sub

function button(id as string, words as string, icon as string, x as float) as float
    group = m.top.findNode(id)
    group.removeChildrenIndex(group.getChildCount(), 0)
    group.translation = [96 + x, 660]
    label = CreateObject("roSGNode", "Label")
    label.font = fontOf(30, true)
    label.text = words
    size = label.boundingRect().width
    width = size + 64
    inner = 32
    if icon <> "" then
        width += 46
        inner = 78
    end if
    addShape(group, "r39", 0, 0, width, 80, "#ffffff")
    if icon <> "" then addIcon(group, icon, 30, 21, 38)
    label.height = 80
    label.vertAlign = "center"
    label.translation = [inner, 0]
    group.appendChild(label)
    return width
end function

sub drawDots()
    dots = m.top.findNode("dots")
    dots.removeChildrenIndex(dots.getChildCount(), 0)
    if m.slides.count() < 2 then return
    for i = 0 to m.slides.count() - 1
        addShape(dots, "r8", 0, 0, 20, 13, "#ffffff")
    end for
end sub

sub light()
    names = ["play", "more"]
    for i = 0 to 1
        group = m.top.findNode(names[i])
        on = m.place = "banner" and i = m.button and m.top.isInFocusChain()
        for n = 0 to group.getChildCount() - 1
            node = group.getChild(n)
            if n = 0 then
                if on then node.blendColor = tone("accent") else node.blendColor = "#ffffff40"
            else
                ink = "#ffffff"
                if on then ink = tone("on-accent")
                if node.subtype() = "Label" then node.color = ink else node.blendColor = ink
            end if
        end for
    end for
end sub

sub restart()
    timer = m.top.findNode("turn")
    timer.control = "stop"
    if m.top.visible and m.place <> "rows" and m.slides.count() > 1 then timer.control = "start"
end sub

sub onTurn()
    if m.top.visible and m.place <> "rows" then
        ' Someone on "More info" gets longer, but it doesn't stay forever
        if m.button = 1 and m.held <> true then
            m.held = true
            restart()
            return
        end if
        m.held = false
        m.button = 0
        show(m.index + 1)
    end if
end sub

sub step1(by as integer)
    if m.slides.count() < 2 then return
    m.button = 0
    m.held = false
    show((m.index + by + m.slides.count()) mod m.slides.count())
end sub

sub choose()
    slide = m.slides[m.index]
    if slide.special <> invalid then
        step1(1)
    else if m.button = 0 and slide.item.Type <> "Series" then
        openPage("PlayerPage", { id: slide.item.Id })
    else
        openPage("TitlePage", { id: slide.item.Id })
    end if
end sub

' ---------- Moving between the parts ----------

sub showPlace()
    open = m.place <> "rows"
    y = 190
    if open and m.slides.count() > 0 then y = 800
    slide = m.top.findNode("slide")
    slide.control = "stop"
    from = m.rows.translation
    m.top.findNode("banner").visible = m.slides.count() > 0
    m.top.findNode("slideTo").keyValue = [from, [0, y]]
    faded = 0
    if open then faded = 1
    m.top.findNode("fadeTo").keyValue = [m.top.findNode("banner").opacity, faded]
    slide.control = "start"
    if open then art() else rowArt()
    if m.top.isInFocusChain() or m.top.hasFocus() then giveFocus()
    light()
    restart()
end sub

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    if m.place = "rows" then
        m.rows.setFocus(true)
    else if m.place = "bar" then
        m.bar.setFocus(true)
    else
        m.top.findNode("banner").setFocus(true)
    end if
    light()
end sub

sub rowArt()
    if not m.top.visible then return
    uri = ""
    spot = m.rows.rowItemFocused
    if spot <> invalid and spot.count() = 2 and m.rows.content <> invalid then
        row = m.rows.content.getChild(spot[0])
        if row <> invalid then
            card = row.getChild(spot[1])
            if card <> invalid then uri = card.art
        end if
    end if
    m.global.bettsApp.callFunc("backdrop", uri, 0.72, false, true)
end sub

sub onFocused()
    if m.place = "rows" then rowArt()
end sub

sub onSelected()
    spot = m.rows.rowItemSelected
    openCard(m.rows.content.getChild(spot[0]).getChild(spot[1]))
end sub

sub onBar()
    chosen = m.bar.chosen
    app = m.global.bettsApp
    if chosen = "menu" then
        app.callFunc("showMenu", "home")
    else if chosen = "user" then
        app.callFunc("signOut")
    else if chosen = "settings" then
        app.callFunc("showSettings")
    else if chosen = "favorites" then
        openPage("FavoritesPage")
    else if chosen = "search" then
        openPage("SearchPage")
    else
        m.place = "banner"
        if m.slides.count() = 0 then m.place = "rows"
        showPlace()
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "bar" then
        if key = "down" then
            m.place = "banner"
            if m.slides.count() = 0 then m.place = "rows"
            showPlace()
            return true
        end if
        return key = "up"
    end if
    if m.place = "rows" then
        if key = "up" then
            m.place = "banner"
            if m.slides.count() = 0 then m.place = "bar"
            showPlace()
            return true
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", "home")
            return true
        else if key = "back" and m.slides.count() > 0 then
            m.rows.jumpToRowItem = [0, 0]
            m.place = "banner"
            showPlace()
            return true
        else if key = "play" then
            playCard(cardAt(m.rows))
            return true
        else if key = "options" then
            cardMenu(cardAt(m.rows))
            return true
        end if
        return false
    end if
    ' On the showcase
    if key = "OK" then
        pressed()
    else if key = "play" and m.slides[m.index].item <> invalid then
        m.button = 0
        pressed()
    else if key = "right" then
        if m.button < m.buttons - 1 then
            m.button += 1
            light()
            restart()
        else
            step1(1)
        end if
    else if key = "left" then
        if m.button > 0 then
            m.button -= 1
            light()
        else if m.index > 0 then
            step1(-1)
        else
            m.global.bettsApp.callFunc("showMenu", "home")
        end if
    else if key = "up" then
        m.place = "bar"
        m.bar.focusedItem = "home"
        showPlace()
    else if key = "down" then
        if m.rows.content <> invalid and m.rows.content.getChildCount() > 0 then
            m.place = "rows"
            showPlace()
        end if
    else
        return false
    end if
    return true
end function

sub pressed()
    if m.slides.count() > 0 then choose()
end sub
