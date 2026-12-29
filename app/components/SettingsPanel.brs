' The settings, in a panel on the right like in the Android app.
sub init()
    m.page = "main"
    m.at = 0
    m.spot = {}
    m.parents = {}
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

' A setting with a few values. Each press goes to the next one.
function turn(key as string, words as string, standard as string, values as object, icon = "" as string) as object
    now = saved3(key, standard)
    small = values[0][1]
    for each value in values
        if value[0] = now then small = value[1]
    end for
    one = choice("turn:" + key, words, small, icon)
    one.values = values
    one.standard = standard
    return one
end function

function entriesOf(page as string) as object
    who = session()
    signed = who.userId <> ""
    if page = "main" then
        list = [
            choice("page:profiles", "Profiles & sign-in", "Who picks a profile on this TV", "switch_users")
            choice("page:appearance", "Appearance", "Home screen, clock and pictures", "adjust")
        ]
        ' Only for admins, as in the Android app
        if who.admin = true then list.push(choice("page:themes", "Themes", look().name, "palette"))
        list.push(choice("page:playback", "Playback", "Video, sound, subtitles and what plays next", "play"))
        list.push(choice("page:reports", "Problem reports", "What this TV sends when something breaks", "error"))
        list.push(choice("page:about", "About Betts.TV", "Version " + appVersion() + " and updates", "info"))
        list.push(choice("quit", "Quit Betts.TV", "Closes the app completely", "power"))
        return list
    else if page = "profiles" then
        list = [choice("on:ask", "Ask who's watching", "Each time the app opens", "user", saved3("ask", "on") <> "off")]
        list.push(choice("on:always", "Always ask for the password", "Also for people who signed in before", "logout", saved3("always", "off") = "on"))
        if signed then
            list.unshift(choice("switch", "Switch profile", "Signed in as " + who.userName, "switch_users"))
            list.push(choice("out", "Sign out", "This Roku forgets " + who.userName, "logout"))
        end if
        return list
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
        return [
            choice("page:sections", "Home screen", "Which rows, and in which order", "house")
            choice("on:intro", "Startup animation", "Any button skips it", "play", saved3("intro", "on") <> "off")
            choice("on:clock", "Clock", "At the top right, and when a movie ends", "time", saved3("clock", "on") <> "off")
            choice("on:backdrops", "Backgrounds", "Pictures of the title behind the pages", "photo", saved3("backdrops", "on") <> "off")
            choice("on:marks", "Watched marks", "Check marks, hearts, numbers", "check", saved3("marks", "on") <> "off")
            choice("on:thumbs", "Use the show's picture", "Instead of the scene", "tv", saved3("thumbs", "off") = "on")
            turn("nextdays", "Next up goes back", "0", [["0", "Without limit"], ["30", "30 days"], ["90", "90 days"], ["180", "180 days"], ["365", "A year"]], "next_up")
        ]
    else if page = "sections" then
        list = []
        names = sectionNames()
        now = homeRows()
        for i = 0 to 6
            list.push(choice("row:" + i.toStr(), "Row " + (i + 1).toStr(), names[now[i]]))
        end for
        return list
    else if page = "playback" then
        return [
            choice("page:next", "What plays next", "The next episode, and who is still watching", "next")
            choice("page:skipping", "Skipping", "Intros, recaps, credits and ads", "fast_forward")
            choice("page:subtitles", "Subtitles", "How they look and where they come from", "select_subtitle")
            turn("quality", "Highest quality", "0", [["0", "As good as possible"], ["1", "20 Mbps"], ["2", "10 Mbps"], ["3", "6 Mbps"], ["4", "3 Mbps"], ["5", "1.5 Mbps"]], "select_quality")
            turn("rewind", "When you resume", "0", [["0", "Start right where you left off"], ["3", "Go back 3 seconds"], ["5", "Go back 5 seconds"], ["7", "Go back 7 seconds"], ["10", "Go back 10 seconds"], ["20", "Go back 20 seconds"], ["30", "Go back 30 seconds"], ["60", "Go back a minute"]], "previous")
            choice("on:song", "Theme music", "Play a show's theme song on its page", "album", saved3("song", "on") <> "off")
            choice("on:prerolls", "Clips before a movie", "When the server has them", "trailer", saved3("prerolls", "on") <> "off")
            turn("photoseconds", "Slideshow", "8", [["3", "3 seconds a photo"], ["5", "5 seconds a photo"], ["8", "8 seconds a photo"], ["15", "15 seconds a photo"], ["30", "30 seconds a photo"]], "photo")
        ]
    else if page = "next" then
        return [
            choice("on:nextepisode", "Play the next episode", "One after the other", "next", saved3("nextepisode", "on") <> "off")
            turn("nextcard", "Next up card", "large", [["large", "With picture and description"], ["small", "Small"], ["off", "Off: goes on right away"]], "next_up")
            turn("nexttime", "Countdown", "7", [["0", "Waits for you"], ["3", "3 seconds"], ["5", "5 seconds"], ["7", "7 seconds"], ["10", "10 seconds"], ["15", "15 seconds"], ["30", "30 seconds"]], "time")
            turn("still", "Ask if you're still watching", "off", [["off", "Never"], ["short", "After 2 episodes or an hour"], ["normal", "After 3 episodes or 90 minutes"], ["long", "After 5 episodes or 2 and a half hours"], ["verylong", "After 8 episodes or 4 hours"]], "user")
        ]
    else if page = "skipping" then
        how = [["ask", "Show a button"], ["auto", "Skip by itself"], ["off", "Do nothing"]]
        return [
            turn("skip-intro", "Intros", "ask", how)
            turn("skip-recap", "Recaps", "ask", how)
            turn("skip-outro", "Credits", "ask", how)
            turn("skip-preview", "Previews", "off", how)
            turn("skip-commercial", "Ads", "off", how)
        ]
    else if page = "subtitles" then
        return [
            choice("tell", "Size, color and font", "Press OK to see where", "select_subtitle")
            choice("on:burn", "Put them in the picture", "When the server converts a video anyway", "movie", saved3("burn", "off") = "on")
        ]
    else if page = "reports" then
        return [choice("on:reports", "Send problem reports", "To your own Jellyfin server", "error", saved3("reports", "on") <> "off")]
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

function sectionNames() as object
    return { smalllibrarytiles: "My media", resume: "Continue watching", resumeaudio: "Continue listening", livetv: "Live TV", nextup: "Next up", latestmedia: "Recently added", activerecordings: "Recordings", none: "Nothing" }
end function

' What each of the seven rows has now
function homeRows() as object
    usual = ["smalllibrarytiles", "resume", "resumeaudio", "livetv", "nextup", "latestmedia", "none"]
    standard = ["smalllibrarytiles", "resume", "resumeaudio", "resumebook", "livetv", "nextup", "latestmedia", "none", "none", "none"]
    prefs = m.global.bettsPrefs
    names = sectionNames()
    list = []
    for i = 0 to 9
        section = lcase(said(prefs["homesection" + i.toStr()]))
        if section = "" then section = standard[i]
        if section = "librarybuttons" then section = "smalllibrarytiles"
        if names[section] <> invalid and section <> "none" then list.push(section)
    end for
    while list.count() < 7
        list.push("none")
    end while
    return list
end function

sub saveRows(rows as object)
    prefs = m.global.bettsPrefs
    for i = 0 to 9
        prefs["homesection" + i.toStr()] = iff(i < rows.count(), rows[i], "none")
    end for
    m.global.bettsPrefs = prefs
    ' The server keeps them, so the website and the other TVs show the same rows. Its other wishes stay as they are.
    m.prefsAsk = api(userPath("/DisplayPreferences/usersettings?client=emby"), "onPrefs")
end sub

sub onPrefs(event as object)
    answer = event.getData()
    if not answer.ok or answer.data = invalid then
        toast("The server couldn't save this.")
        return
    end if
    all = answer.data
    if type(all.CustomPrefs) <> "roAssociativeArray" then all.CustomPrefs = {}
    for i = 0 to 9
        name = "homesection" + i.toStr()
        all.CustomPrefs[name] = m.global.bettsPrefs[name]
    end for
    m.prefsSave = api(userPath("/DisplayPreferences/usersettings?client=emby"), "onPrefsSaved", "POST", all)
end sub

sub onPrefsSaved(event as object)
    if not event.getData().ok then toast("The server couldn't save this.")
end sub

sub draw()
    names = { main: "Settings", profiles: "Profiles & sign-in", themes: "Themes", appearance: "Appearance", playback: "Playback", about: "About", sections: "Home screen", next: "What plays next", skipping: "Skipping", subtitles: "Subtitles", reports: "Problem reports" }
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
        m.rows.push({ id: entry.id, plate: plate, words: words, small: small, icon: icon, y: y, value: entry.value, values: entry.values, standard: entry.standard })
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
        m.above = m.page
        m.page = mid(id, 6)
        m.parents[m.page] = m.above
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
    else if left(id, 5) = "turn:" then
        key = mid(id, 6)
        now = saved3(key, row.standard)
        at = 0
        for i = 0 to row.values.count() - 1
            if row.values[i][0] = now then at = (i + 1) mod row.values.count()
        end for
        save(key, row.values[at][0])
        draw()
    else if left(id, 4) = "row:" then
        nth = mid(id, 5).toInt()
        order = ["smalllibrarytiles", "resume", "resumeaudio", "livetv", "nextup", "latestmedia", "activerecordings", "none"]
        rows = homeRows()
        old = rows[nth]
        used = {}
        for each row1 in rows
            used[row1] = true
        end for
        at = 0
        for i = 0 to order.count() - 1
            if order[i] = old then at = i
        end for
        ' An empty row gets something that isn't there yet. Others change places, so nothing gets lost.
        for i = 1 to order.count()
            fresh = order[(at + i) mod order.count()]
            if old <> "none" or fresh = "none" or used[fresh] <> true then exit for
        end for
        for i = 0 to rows.count() - 1
            if fresh <> "none" and rows[i] = fresh then rows[i] = old
        end for
        rows[nth] = fresh
        saveRows(rows)
        draw()
    else if id = "tell" then
        toast("On the Roku: Settings > Accessibility > Captions style. It counts for all apps.")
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
            m.page = m.parents[m.page]
            m.at = m.spot[m.page]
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
