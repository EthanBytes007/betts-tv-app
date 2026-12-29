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
    name.text = m.top.args.name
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
    m.tools = []
    x = 1160
    for each entry in [["sort", "Sort"], ["unwatch", "Unwatched"], ["heart", "Favorites"], ["jump-letter", "Letter"], ["settings", "Settings"], ["house", "Home"]]
        node = m.top.findNode("tools").createChild("Group")
        node.translation = [x, 54]
        plate = addPicture(node, asset("images/circle.png"), 0, 0, 76, 76, "#ffffff")
        icon = addIcon(node, entry[0], 18, 18, 40)
        words = addLabel(node, entry[1], 22, false, -42, 80, "#ffffff", 160)
        words.horizAlign = "center"
        m.tools.push({ id: entry[0], plate: plate, icon: icon, words: words })
        x += 82
    end for
    m.top.observeField("focusedChild", "light")
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    light()
    reload()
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
    card = cardOf(item, "poster")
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

function question(start as integer) as string
    args = m.top.args
    sort = m.sorts[m.sort]
    path = "/Items?startIndex=" + start.toStr() + "&limit=70&sortBy=" + sort.by + "&enableTotalRecordCount=true"
    if sort.down then path += "&sortOrder=Descending" else path += "&sortOrder=Ascending"
    if args.kind = "person" then
        path += "&recursive=true&includeItemTypes=Movie,Series&personIds=" + args.id
    else if args.kind = "movies" then
        path += "&recursive=true&includeItemTypes=Movie&parentId=" + args.id
    else if args.kind = "tvshows" then
        path += "&recursive=true&includeItemTypes=Series&parentId=" + args.id
    else if args.kind = "boxsets" then
        path += "&recursive=true&includeItemTypes=BoxSet&parentId=" + args.id
    else if args.kind = "homevideos" or args.kind = "musicvideos" then
        path += "&recursive=true&includeItemTypes=Video,MusicVideo,Movie&parentId=" + args.id
    else if args.kind = "inside" then
        path += "&parentId=" + args.id
    else
        path += "&recursive=true&includeItemTypes=Movie,Series,Video&parentId=" + args.id
    end if
    filters = []
    if m.unwatched then filters.push("IsUnplayed")
    if m.hearts then filters.push("IsFavorite")
    if filters.count() > 0 then path += "&filters=" + filters.join(",")
    if m.letter <> "" then path += "&nameStartsWithOrGreater=" + m.letter
    return userPath(path + cardFields())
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
    if not m.loading and have < m.total and m.grid.itemFocused > have - 28 then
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
        active = (tool.id = "unwatch" and m.unwatched) or (tool.id = "heart" and m.hearts) or (tool.id = "jump-letter" and m.letter <> "") or (tool.id = "sort" and m.sort > 0)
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
        pickFrom("Sort by", options, "onSort")
    else if id = "jump-letter" then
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

sub onSort()
    m.sort = m.picker.chosen
    save(m.key, m.sort.toStr())
    m.place = "grid"
    closePicker()
    reload()
end sub

sub onLetter()
    m.letter = m.letters[m.picker.chosen]
    if m.letter <> "" then m.sort = 0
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
            card = m.grid.content.getChild(m.grid.itemFocused)
            if card.kind = "Movie" or card.kind = "Video" then openPage("PlayerPage", { id: card.itemId })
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
