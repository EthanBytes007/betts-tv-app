' Everything with a heart.
sub init()
    m.place = "rows"
    m.kinds = [["Movie", "Movies", "poster"], ["Series", "Shows", "poster"], ["Episode", "Episodes", "wide"], ["BoxSet", "Collections", "poster"], ["Person", "People", "person"]]
end sub

sub begin()
    m.rows = m.top.findNode("rows")
    dressRows(m.rows)
    m.rows.observeField("rowItemSelected", "onSelected")
    m.rows.observeField("rowItemFocused", "art")
    m.top.findNode("big").font = fontOf(46, true)
    m.top.findNode("small").font = fontOf(30)
    m.top.findNode("small").color = "#a9a9b4"
    m.bar = part("TopBar")
    m.top.findNode("bar").appendChild(m.bar)
    m.bar.showLogo = false
    m.bar.current = "favorites"
    m.bar.callFunc("begin")
    m.bar.focusedItem = "favorites"
    m.bar.observeField("chosen", "onBar")
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    load()
end sub

sub shown()
    load()
end sub

sub hidden()
end sub

sub onLook()
    m.bar.look = m.top.look
end sub

sub load()
    m.found = {}
    m.asks = []
    m.waiting = m.kinds.count()
    for each kind in m.kinds
        path = "/Items?recursive=true&filters=IsFavorite&sortBy=SortName&limit=200&includeItemTypes=" + kind[0]
        if kind[0] = "Person" then path = "/Persons?isFavorite=true&limit=200"
        m.asks.push(api(userPath(path + cardFields()), "onFound", "GET", invalid, kind[0]))
    end for
end sub

sub onFound(event as object)
    answer = event.getData()
    m.found[answer.tag] = listOf(answer.data)
    m.waiting -= 1
    if m.waiting > 0 then return
    rows = []
    shapes = []
    for each kind in m.kinds
        items = m.found[kind[0]]
        if items.count() > 0 then
            if kind[0] = "Person" then
                for each person in items
                    person.PrimaryImageTag = tagOf(person, "Primary")
                end for
            end if
            rows.push(rowOf(kind[1], items, kind[2]))
            shapes.push(kind[2])
        end if
    end for
    spot = m.rows.rowItemFocused
    fillRows(m.rows, rows, shapes)
    if rows.count() = 0 then
        m.top.findNode("big").text = "No favorites yet"
        m.top.findNode("small").text = "Press the heart on a movie or show to keep it here."
        m.place = "bar"
    else
        m.top.findNode("big").text = ""
        m.top.findNode("small").text = ""
        if spot <> invalid and spot.count() = 2 and spot[0] >= 0 and spot[0] < rows.count() and spot[1] < rows[spot[0]].getChildCount() then m.rows.jumpToRowItem = spot
    end if
    art()
    if m.top.isInFocusChain() then giveFocus()
end sub

sub art()
    uri = ""
    spot = m.rows.rowItemFocused
    if spot <> invalid and spot.count() = 2 and m.rows.content <> invalid and m.rows.content.getChild(spot[0]) <> invalid then
        card = m.rows.content.getChild(spot[0]).getChild(spot[1])
        if card <> invalid then uri = card.art
    end if
    if m.top.visible then m.global.bettsApp.callFunc("backdrop", uri, 0.72, false)
end sub

sub onSelected()
    spot = m.rows.rowItemSelected
    openCard(m.rows.content.getChild(spot[0]).getChild(spot[1]))
end sub

sub onBar()
    chosen = m.bar.chosen
    if chosen = "favorites" then
        if m.rows.content.getChildCount() > 0 then
            m.place = "rows"
            giveFocus()
        end if
    else
        barChosen(chosen, "favorites")
    end if
end sub

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    if m.place = "rows" then m.rows.setFocus(true) else m.bar.setFocus(true)
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "rows" then
        if key = "up" then
            m.place = "bar"
            giveFocus()
            return true
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", "favorites")
            return true
        end if
    else if key = "down" and m.rows.content <> invalid and m.rows.content.getChildCount() > 0 then
        m.place = "rows"
        giveFocus()
        return true
    end if
    return false
end function
