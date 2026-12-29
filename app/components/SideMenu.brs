' The menu on the left: pages, libraries, profile and settings.
sub init()
    m.entries = []
    m.at = 0
end sub

sub begin()
    m.top.findNode("panel").color = tone("surface")
    logo = m.top.findNode("logo")
    logo.failedBitmapUri = asset("images/logo.png")
    logo.uri = look().folder + "logo.png"
    libraries = m.global.bettsLibraries
    if libraries = invalid then libraries = []
    m.list = m.top.findNode("list")
    m.y = 142
    entry("home", "Home", "house")
    entry("favorites", "Favorites", "heart")
    entry("search", "Search", "search")
    rule()
    addLabel(m.list, "Libraries", 25, true, 52, m.y + 6, "#b9b9c4")
    m.y += 62
    for each library in libraries
        icon = "folder"
        if library.kind = "movies" then icon = "movie"
        if library.kind = "tvshows" then icon = "tv"
        icons = { music: "album", livetv: "tv_guide", homevideos: "photo", photos: "photo", trailers: "trailer", musicvideos: "clapperboard", boxsets: "grid", playlists: "next_up" }
        if icons[library.kind] <> invalid then icon = icons[library.kind]
        entry(library.id, library.name, icon, library)
    end for
    rule()
    if m.global.bettsMusic.on then entry("music", "Now playing", "album")
    entry("profile", "Switch profile", "switch_users")
    entry("settings", "Settings", "settings")
    at = said(m.top.args.at)
    for i = 0 to m.entries.count() - 1
        if m.entries[i].id = at then m.at = i
    end for
    light()
end sub

sub entry(id as string, words as string, icon as string, library = invalid as dynamic)
    node = m.list.createChild("Group")
    node.translation = [0, m.y]
    plate = addShape(node, "r20", 28, 0, 524, 88, "#ffffff")
    picture = addIcon(node, icon.replace("_", "-"), 56, 24, 40)
    label = addLabel(node, words, 30, true, 134, 0, "#ffffff", 390)
    label.height = 88
    label.vertAlign = "center"
    m.entries.push({ id: id, plate: plate, icon: picture, label: label, y: m.y, library: library })
    m.y += 92
end sub

sub rule()
    line = m.list.createChild("Rectangle")
    line.color = "#ffffff26"
    line.width = 476
    line.height = 2
    line.translation = [52, m.y + 17]
    m.y += 36
end sub

sub light()
    for i = 0 to m.entries.count() - 1
        item = m.entries[i]
        on = i = m.at
        item.plate.visible = on
        ink = iff(item.id = said(m.top.args.at), tone("lamp"), "#ffffff")
        if on then ink = tone("on-accent")
        item.icon.blendColor = ink
        item.label.color = ink
    end for
    ' A long list moves along
    y = m.entries[m.at].y + m.list.translation[1]
    if y > 960 then m.list.translation = [0, 960 - m.entries[m.at].y]
    if y < 142 then m.list.translation = [0, 142 - m.entries[m.at].y]
end sub

sub choose(item as object)
    app = m.global.bettsApp
    m.top.done = true
    if item.id = said(m.top.args.at) then return ' already there
    if item.id = "home" then
        app.callFunc("goHome")
    else if item.id = "settings" then
        app.callFunc("showSettings")
    else if item.id = "profile" then
        app.callFunc("signOut")
    else if item.id = "music" then
        openPage("ListPage", { kind: "queue" })
    else if item.id = "favorites" then
        app.callFunc("goHome")
        openPage("FavoritesPage")
    else if item.id = "search" then
        app.callFunc("goHome")
        openPage("SearchPage")
    else
        app.callFunc("goHome")
        openPage(iff(item.library.kind = "livetv", "LivePage", "LibraryPage"), { id: item.id, name: item.library.name, kind: item.library.kind })
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "down" and m.at < m.entries.count() - 1 then
        m.at += 1
    else if key = "up" and m.at > 0 then
        m.at -= 1
    else if key = "right" then
        m.top.done = true
        return true
    else if key = "OK" then
        choose(m.entries[m.at])
        return true
    else
        return key <> "back"
    end if
    light()
    return true
end function
