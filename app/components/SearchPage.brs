' Search: letters on the left, or by voice, and what was found on the right.
sub init()
    m.place = "keys"
    m.kinds = [["Movie", "Movies"], ["Series", "Shows"], ["Person", "People"], ["Episode", "Episodes"], ["BoxSet", "Collections"], ["Video", "Videos"], ["LiveTvProgram", "Programs"], ["LiveTvChannel", "Channels"], ["Playlist", "Playlists"], ["MusicArtist", "Artists"], ["MusicAlbum", "Albums"], ["Audio", "Songs"], ["PhotoAlbum", "Photo albums"], ["Photo", "Photos"]]
    m.lately = []
    m.run = 0
end sub

sub begin()
    m.rows = m.top.findNode("rows")
    dressRows(m.rows)
    m.rows.itemSize = [1220, 420]
    m.rows.focusXOffset = [20]
    m.rows.rowLabelOffset = [[20, 18]]
    m.rows.observeField("rowItemSelected", "onSelected")
    field = m.top.findNode("field")
    addShape(field, "r39", 0, 0, 1728, 92, "#ffffff")
    addIcon(field, "search", 32, 25, 42, "#101014")
    m.words = addLabel(field, "Movies, shows, people...", 34, false, 98, 0, "#5d5d68", 1580)
    m.words.height = 92
    m.words.vertAlign = "center"
    m.keys = m.top.findNode("keys")
    m.keys.textEditBox.visible = false
    m.keys.observeField("text", "onText")
    m.top.findNode("big").font = fontOf(36)
    m.top.findNode("pause").observeField("fire", "search")
    m.bar = part("TopBar")
    m.top.findNode("bar").appendChild(m.bar)
    m.bar.showLogo = false
    m.bar.current = "search"
    m.bar.callFunc("begin")
    m.bar.focusedItem = "search"
    m.bar.observeField("chosen", "onBar")
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    search()
end sub

sub shown()
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
end sub

sub hidden()
end sub

sub onLook()
    m.bar.look = m.top.look
end sub

sub onText()
    words = m.keys.text
    if words = "" then
        m.words.text = "Movies, shows, people..."
        m.words.color = "#5d5d68"
    else
        m.words.text = words
        m.words.color = "#101014"
    end if
    m.top.findNode("pause").control = "stop"
    m.top.findNode("pause").control = "start"
end sub

sub search()
    m.run += 1
    m.found = {}
    m.asks = []
    words = m.keys.text.trim()
    if words = "" then
        m.waiting = 1
        m.asks.push(api(userPath("/Items?recursive=true&limit=15&sortBy=DateCreated&sortOrder=Descending&enableTotalRecordCount=false&includeItemTypes=Movie,Series" + cardFields()), "onFound", "GET", invalid, m.run.toStr() + "|Just added"))
        return
    end if
    m.waiting = m.kinds.count()
    for each kind in m.kinds
        path = "/Items?recursive=true&limit=30&enableTotalRecordCount=false&includeItemTypes=" + kind[0] + "&searchTerm=" + words.encodeUriComponent()
        if kind[0] = "Person" then path = "/Persons?limit=30&searchTerm=" + words.encodeUriComponent()
        m.asks.push(api(userPath(path + cardFields()), "onFound", "GET", invalid, m.run.toStr() + "|" + kind[0]))
    end for
end sub

sub onFound(event as object)
    answer = event.getData()
    parts = answer.tag.split("|")
    if parts[0] <> m.run.toStr() then return ' of an earlier word
    m.found[parts[1]] = listOf(answer.data)
    m.waiting -= 1
    if m.waiting > 0 then return
    rows = []
    shapes = []
    if m.found["Just added"] <> invalid then
        words = recent()
        if words.count() > 0 then
            row = CreateObject("roSGNode", "ContentNode")
            row.title = "Recent searches"
            for each word in words
                row.appendChild(cardOf({ Id: word, Name: word, Type: "Search" }, "word"))
            end for
            row.appendChild(cardOf({ Id: "", Name: "Clear", Type: "Search" }, "word"))
            rows.push(row)
            shapes.push("word")
        end if
        if m.found["Just added"].count() > 0 then
            rows.push(rowOf("Just added", m.found["Just added"], "poster"))
            shapes.push("poster")
        end if
    else
        for each kind in m.kinds
            items = m.found[kind[0]]
            if items <> invalid and items.count() > 0 then
                if kind[0] = "Person" then
                    for each person in items
                        person.PrimaryImageTag = tagOf(person, "Primary")
                    end for
                end if
                rows.push(rowOf(kind[1], items, shapeOf(items[0].Type)))
                shapes.push(shapeOf(items[0].Type))
            end if
        end for
    end if
    fillRows(m.rows, rows, shapes)
    if rows.count() = 0 and m.keys.text <> "" then
        m.top.findNode("big").text = "Nothing found for " + m.keys.text
    else
        m.top.findNode("big").text = ""
    end if
end sub

sub onSelected()
    spot = m.rows.rowItemSelected
    card = m.rows.content.getChild(spot[0]).getChild(spot[1])
    if card.kind = "Search" then
        if card.itemId = "" then
            save("searches-" + session().userId, "")
            search()
        else
            m.keys.text = card.itemId
        end if
        m.place = "keys"
        giveFocus()
        return
    end if
    remember(m.keys.text.trim())
    openCard(card)
end sub

' What someone looked for lately, everyone their own list, the newest first
function recent() as object
    list = parseJson(saved("searches-" + session().userId, "[]"))
    if type(list) = "roArray" then return list
    return []
end function

sub remember(words as string)
    if words = "" then return
    list = [words]
    for each word in recent()
        if lcase(word) <> lcase(words) and list.count() < 6 then list.push(word)
    end for
    save("searches-" + session().userId, formatJson(list))
end sub

sub onBar()
    if m.bar.chosen = "search" then
        m.place = "keys"
        giveFocus()
    else
        barChosen(m.bar.chosen, "search")
    end if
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
        m.keys.setFocus(true)
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "keys" then
        if key = "right" and m.rows.content <> invalid and m.rows.content.getChildCount() > 0 then
            m.place = "rows"
        else if key = "up" then
            m.place = "bar"
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", "search")
            return true
        else
            return false
        end if
    else if m.place = "rows" then
        if key = "left" or key = "back" then
            m.place = "keys"
        else if key = "up" then
            m.place = "bar"
        else if key = "options" then
            cardMenu(cardAt(m.rows))
            return true
        else if key = "play" then
            playCard(cardAt(m.rows))
            return true
        else
            return false
        end if
    else if key = "down" then
        m.place = "keys"
    else
        return false
    end if
    giveFocus()
    return true
end function
