' The frame around all pages: the picture behind them, the menu, the settings, and going back.
sub init()
    m.stack = []
    m.pages = m.top.findNode("pages")
    m.layers = m.top.findNode("layers")
    m.layer = invalid
    m.artShown = ""
    m.artNext = "artA"
    m.song = m.top.findNode("song")
    m.songOwner = ""
    m.introDone = false
    m.ready = false
end sub

' The starter calls this once the app has arrived
sub begin()
    info = CreateObject("roDeviceInfo")
    m.global.addFields({
        bettsApp: m.top,
        bettsApi: part("ApiTask"),
        bettsAsset: "",
        bettsLook: { colors: {} },
        bettsLooks: { list: [] },
        bettsSettings: {},
        bettsSaved: readSaved(),
        bettsPrefs: {},
        bettsMusic: { on: false, tunes: [], at: 0, playing: false, seconds: 0, repeat: "off" },
        bettsLibraries: [],
        bettsPlayer: m.top.findNode("music"),
        bettsSession: { server: "", token: "", userId: "", userName: "", deviceId: info.getChannelClientId(), device: info.getModelDisplayName() }
    })
    m.global.bettsApi.control = "RUN"
    m.top.findNode("daily").observeField("fire", "onMinute")
    scene = m.top.getScene()
    if scene.hasField("remote") then scene.observeField("remote", "onRemote")
    m.day = today()
    musicBegin()
    loadLook()
end sub

' Everything the settings keep, except for who is signed in
function readSaved() as object
    store = CreateObject("roRegistrySection", "betts")
    kept = {}
    for each name in store.getKeyList()
        if name <> "people" then kept[name] = store.read(name)
    end for
    return kept
end function

function today() as string
    now = CreateObject("roDateTime")
    now.toLocalTime()
    return now.getMonth().toStr() + "-" + now.getDayOfMonth().toStr()
end function

' ---------- The look of the season ----------

sub loadLook()
    m.themes = part("ThemeTask")
    m.themes.observeField("result", "onLook")
    m.themes.control = "RUN"
end sub

sub newLook()
    loadLook()
end sub

sub onMinute()
    if m.day <> today() then
        m.day = today()
        loadLook() ' a holiday may have begun
    end if
end sub

sub onLook()
    result = m.themes.result
    m.global.bettsAsset = result.base
    m.global.bettsLook = result.look
    m.global.bettsLooks = { list: result.looks }
    m.global.bettsSettings = result.settings
    dress()
    if m.ready then
        for each page in m.stack
            if page.node.hasField("look") then page.node.look = result.look.id
        end for
        return
    end if
    m.ready = true
    readCrash()
    m.top.findNode("daily").control = "start"
    startIntro(result.film)
    start()
end sub

sub dress()
    current = look()
    base = m.top.findNode("base")
    base.loadingBitmapUri = asset("images/home.jpg")
    base.failedBitmapUri = asset("images/home.jpg")
    base.uri = current.folder + "home.jpg"
    m.top.findNode("shadeLeft").uri = asset("images/shade-left.png")
    m.top.findNode("shadeTop").uri = asset("images/shade-top.png")
    m.top.findNode("shadeBottom").uri = asset("images/shade-bottom.png")
    decorate()
end sub

' The lights and snow. While a movie plays they are gone, so they neither show nor cost anything.
sub decorate()
    current = look()
    playing = isFull()
    m.undecorated = playing
    for each place in [["decorTop", current.top], ["decorHome", current.home]]
        group = m.top.findNode(place[0])
        group.removeChildrenIndex(group.getChildCount(), 0)
        if not playing and place[1] <> invalid and place[1].count() > 0 then
            decor = part("Decor")
            group.appendChild(decor)
            decor.base = current.folder
            decor.pieces = place[1]
            decor.callFunc("build")
        end if
    end for
end sub

' Videos and photos have the whole screen
function isFull() as boolean
    if m.stack.count() = 0 then return false
    return m.stack.peek().name = "PlayerPage" or m.stack.peek().name = "PhotoPage"
end function

' ---------- The startup animation ----------

sub startIntro(film as string)
    if saved("intro", "on") = "off" then
        m.introDone = true
        return
    end if
    m.intro = m.top.findNode("intro")
    m.intro.setCertificatesFile("common:/certs/ca-bundle.crt")
    content = CreateObject("roSGNode", "ContentNode")
    content.url = film
    content.streamFormat = "mp4"
    m.intro.observeField("state", "onIntro")
    m.intro.content = content
    m.intro.visible = true
    m.top.findNode("cover").visible = true ' until the first picture is there
    limit = m.top.findNode("introLimit")
    limit.observeField("fire", "endIntro")
    limit.control = "start"
    m.intro.control = "play"
    m.top.setFocus(true)
end sub

sub onIntro()
    state = m.intro.state
    if state = "finished" or state = "error" or state = "stopped" then endIntro()
end sub

sub endIntro()
    if m.introDone then return
    m.introDone = true
    m.top.findNode("introLimit").control = "stop"
    m.intro.unobserveField("state")
    m.intro.control = "stop"
    m.intro.visible = false
    m.top.findNode("cover").visible = false
    m.intro.content = invalid
    focusPage()
end sub

' ---------- Pages ----------

sub start()
    go("WelcomePage", {})
end sub

sub go(name as string, args = {} as object)
    closeLayer()
    page = part(name)
    if page = invalid then return
    if m.stack.count() > 0 then
        above = m.stack.peek().node
        above.callFunc("hidden")
        above.visible = false
    end if
    page.args = args
    m.stack.push({ node: page, name: name })
    if name = "PlayerPage" then musicDo("stop")
    save("trail", name) ' for the problem report, should the app stop here
    m.pages.appendChild(page)
    page.callFunc("begin")
    focusPage()
end sub

function goBack() as boolean
    if m.stack.count() <= 1 then return false
    page = m.stack.pop().node
    page.callFunc("hidden")
    page.visible = false ' answers that still come in leave the screen alone
    m.pages.removeChild(page)
    under = m.stack.peek().node
    under.visible = true
    save("trail", m.stack.peek().name)
    under.callFunc("shown")
    focusPage()
    return true
end function

' Home stays at the bottom, so going back always ends there
sub goHome()
    closeLayer()
    if m.stack.count() = 1 then
        focusPage()
        return
    end if
    while m.stack.count() > 1
        page = m.stack.pop().node
        page.callFunc("hidden")
        page.visible = false ' answers that still come in leave the screen alone
        m.pages.removeChild(page)
    end while
    under = m.stack.peek().node
    under.visible = true
    under.callFunc("shown")
    focusPage()
end sub

sub replaceAll(name as string, args as object)
    themeSong(invalid)
    musicDo("stop")
    while m.stack.count() > 0
        page = m.stack.pop().node
        page.callFunc("hidden")
        page.visible = false ' answers that still come in leave the screen alone
        m.pages.removeChild(page)
    end while
    go(name, args)
end sub

sub signedIn(who as object)
    old = session()
    old.append(who)
    m.global.bettsSession = old
    m.global.bettsPrefs = {}
    m.global.bettsLibraries = []
    ' How this person set up Jellyfin: the rows of the home screen and how far the arrows skip
    m.prefsAsk = api(userPath("/DisplayPreferences/usersettings?client=emby"), "onPrefs", "GET", invalid, who.userId, { limit: 5000 })
    if not sendCrash() then m.crash = ""
end sub

sub onPrefs(event as object)
    answer = event.getData()
    if answer.tag <> session().userId or session().token = "" then return
    if answer.ok and answer.data <> invalid and type(answer.data.CustomPrefs) = "roAssociativeArray" then m.global.bettsPrefs = answer.data.CustomPrefs
    replaceAll("HomePage", {})
end sub

sub signOut(forget = false as boolean)
    who = session()
    if forget then
        api("/Sessions/Logout", "", "POST", {}, "", { token: who.token })
        people = parseJson(saved("people", "[]"))
        kept = []
        for each person in people
            if person.id <> who.userId then kept.push(person)
        end for
        save("people", formatJson(kept))
    end if
    who.token = ""
    who.userId = ""
    m.global.bettsSession = who
    replaceAll("WelcomePage", { again: true })
end sub

sub focusPage()
    if m.stack.count() > 0 and isFull() <> (m.undecorated = true) then decorate()
    if not m.introDone then return ' any button still skips the animation
    if m.layer <> invalid then
        m.layer.setFocus(true)
    else if m.stack.count() > 0 then
        m.stack.peek().node.callFunc("giveFocus")
    end if
end sub

' ---------- The menu and the settings, over the page ----------

sub showMenu(at = "" as string)
    openLayer("SideMenu", { at: at })
end sub

sub showSettings()
    openLayer("SettingsPanel", {})
end sub

sub openLayer(name as string, args as object)
    closeLayer()
    m.layer = part(name)
    m.layerName = name
    m.layer.args = args
    m.layer.observeField("done", "onLayerDone")
    m.layers.appendChild(m.layer)
    m.layer.callFunc("begin")
    m.layer.setFocus(true)
end sub

sub onLayerDone()
    closeLayer()
    ' The home screen shows a changed setting right away
    if m.layerName = "SettingsPanel" and m.stack.count() > 0 and m.stack.peek().name = "HomePage" then m.stack.peek().node.callFunc("shown")
    focusPage()
end sub

sub closeLayer()
    if m.layer = invalid then return
    m.layer.unobserveField("done")
    m.layers.removeChild(m.layer)
    m.layer = invalid
end sub

' ---------- The picture behind a page ----------

' uri may be empty. dark is how much of it is hidden, shades puts the showcase's shadows over it.
sub backdrop(uri as string, dark as float, shades as boolean, decor = false as boolean)
    if not shades and saved3("backdrops", "on") = "off" then uri = ""
    m.top.findNode("decorHome").visible = decor
    m.top.findNode("shades").opacity = iif(shades, 1, 0)
    m.top.findNode("veil").opacity = iif(uri = "", 0, dark)
    art = m.top.findNode("art")
    if uri = "" then
        art.opacity = 0
        m.artShown = ""
        return
    end if
    if uri = m.artShown then return
    fresh = m.top.findNode(m.artNext)
    other = "artB"
    if m.artNext = "artB" then other = "artA"
    fresh.uri = uri
    swap = m.top.findNode("swap")
    swap.control = "stop"
    m.top.findNode("swapIn").fieldToInterp = m.artNext + ".opacity"
    m.top.findNode("swapOut").fieldToInterp = other + ".opacity"
    if m.artShown = "" then m.top.findNode(other).opacity = 0
    art.opacity = 1
    m.artShown = uri
    m.artNext = other
    swap.control = "start"
end sub

function iif(yes as boolean, a as dynamic, b as dynamic) as dynamic
    if yes then return a
    return b
end function

' ---------- Small things ----------

sub notice(words as string)
    group = m.top.findNode("toast")
    group.removeChildrenIndex(group.getChildCount(), 0)
    label = CreateObject("roSGNode", "Label")
    label.font = fontOf(32)
    label.text = words
    width = label.boundingRect().width + 80
    if width > 1600 then width = 1600
    addShape(group, "r32", (1920 - width) / 2, 0, width, 72, "#26262eF2")
    label.width = width
    label.height = 72
    label.horizAlign = "center"
    label.vertAlign = "center"
    label.translation = [(1920 - width) / 2, 0]
    label.color = "#ffffff"
    group.appendChild(label)
    m.top.findNode("toastMove").control = "start"
end sub

' A show's song plays on its pages. show is { id } or invalid to stop.
sub themeSong(show as dynamic)
    if show = invalid or saved3("song", "on") = "off" or m.global.bettsMusic.on then
        if m.songOwner <> "" then m.song.control = "stop"
        m.songOwner = ""
        return
    end if
    if show.id = m.songOwner then return
    m.song.control = "stop"
    m.songOwner = show.id
    m.songAsk = api(userPath("/Items/" + show.id + "/ThemeSongs?inheritFromParent=true"), "onSong", "GET", invalid, show.id)
end sub

sub onSong(event as object)
    answer = event.getData()
    if not answer.ok or answer.tag <> m.songOwner then return
    songs = listOf(answer.data)
    if songs.count() = 0 then return
    content = CreateObject("roSGNode", "ContentNode")
    content.url = songUrl(songs[0].Id)
    content.streamFormat = "mp3"
    m.song.setCertificatesFile("common:/certs/ca-bundle.crt")
    m.song.content = content
    m.song.control = "play"
end sub

sub quit()
    scene = m.top.getScene()
    if scene.hasField("leave") then scene.leave = true
end sub

' Voice commands such as "pause"
sub onRemote()
    info = m.top.getScene().remote
    if info = invalid or m.stack.count() = 0 then return
    page = m.stack.peek().node
    if info.type <> "transport" then return
    if page.hasField("transport") then
        page.transport = info
    else if m.global.bettsMusic.on then
        names = { pause: "pause", play: "resume", stop: "stop", next: "next", replay: "restart", startover: "restart" }
        if info.command <> invalid and names[info.command] <> invalid then musicDo(names[info.command])
    end if
end sub

' ---------- Problem reports ----------

' Roku says why the app stopped last time. What it was showing is in "trail".
sub readCrash()
    m.crash = ""
    save("trail-before", saved("trail"))
    scene = m.top.getScene()
    if saved3("reports", "on") = "off" or not scene.hasField("launch") or scene.launch = invalid then return
    why = said(scene.launch.lastExitOrTerminationReason)
    if why = "" then why = said(scene.launch.lastExitReason)
    for each word in ["CRASH", "OUT_OF_MEMORY", "MEMORY_LIMIT", "TIMEOUT", "MEDIA_FAILURE"]
        if instr(1, ucase(why), word) > 0 then m.crash = why
    end for
end sub

function sendCrash() as boolean
    if said(m.crash) = "" then return false
    info = CreateObject("roDeviceInfo")
    os = info.getOSVersion()
    words = ["Betts.TV for Roku " + appVersion(), "Stopped by itself: " + m.crash, "On the page: " + saved("trail-before"), "Roku: " + info.getModelDisplayName() + " " + info.getModel() + ", Roku OS " + os.major + "." + os.minor + "." + os.revision + " build " + os.build, "Memory: " + said(info.getGeneralMemoryLevel()), "Screen: " + info.getVideoMode()]
    m.crash = ""
    m.crashAsk = api("/ClientLog/Document", "", "POST", invalid, "", { text: words.join(chr(10)) })
    return true
end function

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if not m.introDone then
        endIntro()
        return true
    end if
    if key = "back" then
        if m.layer <> invalid then
            closeLayer()
            focusPage()
        else if not goBack() then
            quit()
        end if
        return true
    end if
    ' Music goes on while someone looks around
    if m.global.bettsMusic.on then
        names = { play: "toggle", fastforward: "next", rewind: "before" }
        if names[key] <> invalid then
            musicDo(names[key])
            return true
        end if
    end if
    return false
end function

' ---------- Music ----------

sub musicBegin()
    m.music = m.top.findNode("music")
    m.music.setCertificatesFile("common:/certs/ca-bundle.crt")
    m.music.observeField("state", "onMusic")
    m.top.findNode("musicReport").observeField("fire", "onMusicReport")
    m.tunes = []
    m.tune = 0
    m.tuneFrom = ""
    m.stumbles = 0
end sub

sub tellMusic()
    seconds = 0
    if m.tunes.count() > 0 then seconds = m.tunes[m.tune].seconds
    m.global.bettsMusic = { on: m.tunes.count() > 0, tunes: m.tunes, at: m.tune, playing: m.music.state <> "paused", seconds: seconds, repeat: saved3("repeat", "off") }
end sub

sub playMusic(tunes as object, at as integer)
    if tunes.count() = 0 then return
    themeSong(invalid)
    m.tunes = tunes
    m.stumbles = 0
    startTune(at)
end sub

sub addMusic(tunes as object)
    if m.tunes.count() = 0 then
        playMusic(tunes, 0)
        return
    end if
    m.tunes.append(tunes)
    tellMusic()
    notice(iff(tunes.count() = 1, "Added to the queue", tunes.count().toStr() + " songs added to the queue"))
end sub

function songUrl(id as string) as string
    return session().server + "/Audio/" + id + "/stream.mp3?audioCodec=mp3&audioBitRate=320000&maxAudioChannels=2&deviceId=" + session().deviceId + "&ApiKey=" + session().token
end function

sub startTune(at as integer)
    if at < 0 or at >= m.tunes.count() then return
    reportMusic("Stopped")
    m.tune = at
    tune = m.tunes[at]
    content = CreateObject("roSGNode", "ContentNode")
    ' Anything that isn't MP3 is converted by the server, so every Roku can play it
    content.url = songUrl(tune.id)
    content.streamFormat = "mp3"
    content.title = tune.title
    m.music.control = "stop"
    m.tuneFrom = ""
    m.music.content = content
    m.music.control = "play"
    tellMusic()
end sub

sub onMusic()
    state = m.music.state
    if m.tunes.count() = 0 then return
    if state = "playing" then
        m.stumbles = 0
        if m.tuneFrom <> m.tunes[m.tune].id then
            m.tuneFrom = m.tunes[m.tune].id
            reportMusic("")
            m.top.findNode("musicReport").control = "start"
        else
            reportMusic("Progress")
        end if
        tellMusic()
    else if state = "paused" then
        reportMusic("Progress")
        tellMusic()
    else if state = "finished" then
        if saved3("repeat", "off") = "one" then
            startTune(m.tune)
        else if m.tune < m.tunes.count() - 1 then
            startTune(m.tune + 1)
        else if saved3("repeat", "off") = "all" then
            startTune(0)
        else
            musicDo("stop")
        end if
    else if state = "error" then
        m.stumbles += 1
        notice("This song can't be played: " + m.tunes[m.tune].title)
        if m.stumbles < 4 and m.tune < m.tunes.count() - 1 then startTune(m.tune + 1) else musicDo("stop")
    end if
end sub

sub onMusicReport()
    if m.music.state = "playing" then reportMusic("Progress")
end sub

sub reportMusic(what as string)
    if m.tuneFrom = "" or m.tune >= m.tunes.count() then return
    path = "/Sessions/Playing"
    if what <> "" then path += "/" + what
    where& = 0 ' a new song: the player still has the position of the last one
    if what <> "" then where& = int(m.music.position * 1000)
    api(path, "", "POST", { "ItemId": m.tuneFrom, "PositionTicks": where& * 10000&, "IsPaused": m.music.state = "paused", "CanSeek": true, "PlayMethod": "DirectStream" })
end sub

' toggle, pause, resume, next, before, restart, stop, shuffle, repeat, to (a song), remove (a song)
sub musicDo(what as string, nth = 0 as integer)
    if m.tunes.count() = 0 then return
    if what = "toggle" then what = iff(m.music.state = "paused", "resume", "pause")
    if what = "pause" or what = "resume" then
        m.music.control = what
    else if what = "next" then
        if m.tune < m.tunes.count() - 1 then
            startTune(m.tune + 1)
        else if saved3("repeat", "off") = "all" then
            startTune(0)
        end if
    else if what = "restart" or (what = "before" and (m.music.position > 5 or m.tune = 0)) then
        startTune(m.tune) ' a converted song can't be wound back
    else if what = "before" then
        startTune(m.tune - 1)
    else if what = "to" then
        startTune(nth)
    else if what = "stop" then
        reportMusic("Stopped")
        m.tuneFrom = ""
        m.tunes = []
        m.tune = 0
        m.music.control = "stop"
        m.top.findNode("musicReport").control = "stop"
        tellMusic()
    else if what = "shuffle" then
        ' What plays now stays, the rest gets another order
        rest = []
        for i = 0 to m.tunes.count() - 1
            if i <> m.tune then rest.push(m.tunes[i])
        end for
        for i = rest.count() - 1 to 1 step -1
            n = rnd(i + 1) - 1
            other = rest[i]
            rest[i] = rest[n]
            rest[n] = other
        end for
        rest.unshift(m.tunes[m.tune])
        m.tunes = rest
        m.tune = 0
        tellMusic()
    else if what = "repeat" then
        turns = { off: "all", all: "one", one: "off" }
        save("repeat", turns[saved3("repeat", "off")])
        tellMusic()
    else if what = "remove" then
        if m.tunes.count() = 1 then
            musicDo("stop")
        else if nth = m.tune then
            m.tunes.delete(nth)
            reportMusic("Stopped")
            m.tuneFrom = ""
            startTune(iff(nth >= m.tunes.count(), 0, nth))
        else
            m.tunes.delete(nth)
            if nth < m.tune then m.tune -= 1
            tellMusic()
        end if
    end if
end sub
