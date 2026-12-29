' The settings, in a panel on the right like in the Android app.
sub init()
    m.page = "main"
    m.at = 0
    m.spot = {}
end sub

sub begin()
    panel = m.top.findNode("panel")
    addShape(panel, "r39", 1104, 30, 776, 1020, tone("surface"))
    m.small = addLabel(panel, "", 24, true, 1164, 92, tone("lamp"))
    m.big = addLabel(panel, "", 50, true, 1164, 124)
    m.under = addLabel(panel, "", 26, false, 1164, 192, "#a9a9b4", 640)
    draw()
end sub

function choice(id as string, words as string, small as string, icon = "" as string, value = invalid as dynamic) as object
    return { id: id, words: words, small: small, icon: icon, value: value }
end function

function entriesOf(page as string) as object
    who = session()
    if page = "main" then
        return [
            choice("page:profiles", "Profiles & sign-in", "Who picks a profile on this TV", "switch_users")
            choice("page:themes", "Themes", look().name, "palette")
            choice("page:appearance", "Appearance", "The startup animation", "adjust")
            choice("page:playback", "Playback", "Video, sound and what plays next", "play")
            choice("page:about", "About Betts.TV", "Version " + appVersion() + " and updates", "info")
            choice("quit", "Quit Betts.TV", "Closes the app completely", "power")
        ]
    else if page = "profiles" then
        return [
            choice("switch", "Switch profile", "Signed in as " + who.userName, "switch_users")
            choice("on:ask", "Ask who's watching", "Each time the app opens", "user", saved("ask", "on") <> "off")
            choice("out", "Sign out", "This Roku forgets " + who.userName, "logout")
        ]
    else if page = "themes" then
        list = []
        chosen = saved("look")
        for each entry in m.global.bettsLooks.list
            small = ""
            if entry.id = "" then small = "Holidays come and go by themselves"
            list.push({ id: "look:" + entry.id, words: entry.name, small: small, icon: "", mark: entry.id = chosen })
        end for
        return list
    else if page = "appearance" then
        return [choice("on:intro", "Startup animation", "Plays when the app opens. Any button skips it.", "", saved("intro", "on") <> "off")]
    else if page = "playback" then
        names = { ask: "Show a button", auto: "Skip by itself", off: "Never" }
        return [
            choice("skip", "Intros and recaps", names[saved("skip", "ask")], "fast_forward")
            choice("on:song", "Theme music", "Play a show's theme song on its page", "album", saved("song", "on") <> "off")
        ]
    end if
    info = CreateObject("roDeviceInfo")
    os = info.getOSVersion()
    return [
        choice("none", "Betts.TV version", appVersion() + " for Roku", "info")
        choice("on:channel", "Beta updates", "New versions early. They can have bugs.", "flask", saved("channel") = "beta")
        choice("none", "This Roku", info.getModelDisplayName() + " (" + info.getModel() + "), Roku OS " + os.major + "." + os.minor, "tv")
        choice("none", "Server", who.server, "house")
    ]
end function

sub draw()
    names = { main: "Settings", profiles: "Profiles & sign-in", themes: "Themes", appearance: "Appearance", playback: "Playback", about: "About" }
    m.big.text = names[m.page]
    if m.page = "main" then m.small.text = "BETTS.TV" else m.small.text = "SETTINGS"
    m.under.text = ""
    if m.page = "main" then m.under.text = "Signed in as " + session().userName
    if session().userId = "" then m.under.text = ""
    list = m.top.findNode("list")
    list.removeChildrenIndex(list.getChildCount(), 0)
    list.translation = [1136, 262]
    m.rows = []
    y = 0
    for each entry in entriesOf(m.page)
        row = list.createChild("Group")
        row.translation = [0, y]
        plate = addShape(row, "r20", 0, 0, 712, 118, "#ffffff")
        x = 28
        icon = invalid
        if said(entry.icon) <> "" then
            tile = addShape(row, "r14", 24, 23, 72, 72, "#ffffff22")
            icon = addIcon(row, entry.icon.replace("_", "-"), 40, 39, 40)
            x = 128
        end if
        top = 38
        if entry.small <> "" then top = 22
        words = addLabel(row, entry.words, 31, true, x, top, "#ffffff", 560 - x + 60)
        small = invalid
        if entry.small <> "" then small = addLabel(row, entry.small, 24, false, x, 64, "#a9a9b4", 560 - x + 40)
        if entry.value <> invalid then
            back = "#ffffff44"
            if entry.value then back = tone("lamp")
            addShape(row, "r20", 610, 38, 76, 42, back)
            place = 613
            if entry.value then place = 647
            addPicture(row, asset("images/circle.png"), place, 41, 36, 36, "#ffffff")
        else if entry.mark = true then
            addIcon(row, "check", 634, 39, 40, tone("lamp"))
        end if
        m.rows.push({ id: entry.id, plate: plate, words: words, small: small, icon: icon, y: y, value: entry.value })
        y += 126
    end for
    if m.at >= m.rows.count() then m.at = 0
    light()
end sub

sub light()
    for i = 0 to m.rows.count() - 1
        row = m.rows[i]
        on = i = m.at
        row.plate.visible = on
        if on then row.words.color = "#101014" else row.words.color = "#ffffff"
        if row.small <> invalid then
            if on then row.small.color = "#4a4a55" else row.small.color = "#a9a9b4"
        end if
        if row.icon <> invalid then
            if on then row.icon.blendColor = "#101014" else row.icon.blendColor = "#ffffff"
        end if
    end for
    list = m.top.findNode("list")
    y = list.translation[1] + m.rows[m.at].y
    if y > 880 then list.translation = [1136, 880 - m.rows[m.at].y]
    if y < 262 then list.translation = [1136, 262 - m.rows[m.at].y]
end sub

sub useRow()
    row = m.rows[m.at]
    app = m.global.bettsApp
    id = row.id
    if left(id, 5) = "page:" then
        m.spot[m.page] = m.at
        m.page = mid(id, 6)
        m.at = 0
        draw()
    else if left(id, 5) = "look:" then
        save("look", mid(id, 6))
        app.callFunc("newLook")
        draw()
    else if left(id, 3) = "on:" then
        name = mid(id, 4)
        value = "on"
        if row.value then value = "off"
        if name = "channel" then
            if row.value then value = "" else value = "beta"
        end if
        save(name, value)
        if name = "song" and value = "off" then app.callFunc("themeSong", invalid)
        if name = "channel" then app.callFunc("notice", "Close Betts.TV and open it again to change over.")
        draw()
    else if id = "skip" then
        turns = { ask: "auto", auto: "off", off: "ask" }
        save("skip", turns[saved("skip", "ask")])
        draw()
    else if id = "switch" then
        app.callFunc("signOut", false)
    else if id = "out" then
        app.callFunc("signOut", true)
    else if id = "quit" then
        app.callFunc("quit")
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "down" then
        if m.at < m.rows.count() - 1 then m.at += 1
        light()
    else if key = "up" then
        if m.at > 0 then m.at -= 1
        light()
    else if key = "OK" then
        useRow()
    else if key = "back" or key = "left" then
        if m.page = "main" then
            m.top.done = true
        else
            m.page = "main"
            m.at = m.spot.main
            draw()
        end if
    end if
    return true
end function

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    m.top.setFocus(true)
end sub
