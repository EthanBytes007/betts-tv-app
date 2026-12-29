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
        bettsSession: { server: "", token: "", userId: "", userName: "", deviceId: info.getChannelClientId(), device: info.getModelDisplayName() }
    })
    m.global.bettsApi.control = "RUN"
    m.top.findNode("daily").observeField("fire", "onMinute")
    scene = m.top.getScene()
    if scene.hasField("remote") then scene.observeField("remote", "onRemote")
    m.day = today()
    loadLook()
end sub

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
    playing = m.stack.count() > 0 and m.stack.peek().name = "PlayerPage"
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
    m.pages.appendChild(page)
    page.callFunc("begin")
    focusPage()
end sub

function goBack() as boolean
    if m.stack.count() <= 1 then return false
    page = m.stack.pop().node
    page.callFunc("hidden")
    m.pages.removeChild(page)
    under = m.stack.peek().node
    under.visible = true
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
        m.pages.removeChild(page)
    end while
    under = m.stack.peek().node
    under.visible = true
    under.callFunc("shown")
    focusPage()
end sub

sub replaceAll(name as string, args as object)
    themeSong(invalid)
    while m.stack.count() > 0
        page = m.stack.pop().node
        page.callFunc("hidden")
        m.pages.removeChild(page)
    end while
    go(name, args)
end sub

sub signedIn(who as object)
    old = session()
    old.append(who)
    m.global.bettsSession = old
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
    if m.stack.count() > 0 and (m.stack.peek().name = "PlayerPage") <> (m.undecorated = true) then decorate()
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
    m.layer.args = args
    m.layer.observeField("done", "onLayerDone")
    m.layers.appendChild(m.layer)
    m.layer.callFunc("begin")
    m.layer.setFocus(true)
end sub

sub onLayerDone()
    closeLayer()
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
    if show = invalid or saved("song", "on") = "off" then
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
    content.url = session().server + "/Audio/" + songs[0].Id + "/universal?userId=" + session().userId + "&deviceId=" + session().deviceId + "&container=mp3,aac,flac&audioCodec=mp3&transcodingContainer=mp3&transcodingProtocol=http&ApiKey=" + session().token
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
    if info.type = "transport" and page.hasField("transport") then page.transport = info
end sub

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
    return false
end function
