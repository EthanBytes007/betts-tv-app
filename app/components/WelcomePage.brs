' "Who's watching?": finds the server, shows its people and signs them in.
sub init()
    m.spots = []       ' everything that can have focus: { node, ring, action, ... }
    m.at = 0
    m.publicPeople = []
    m.version = ""
    m.serverName = ""
    m.trying = invalid
end sub

sub begin()
    m.ask = m.top.findNode("ask")
    m.ask.font = fontOf(42, true)
    m.ask.text = "Who's watching?"
    m.busy = m.top.findNode("busy")
    m.busy.font = fontOf(32)
    m.busy.color = "#d6d6de"
    clock = m.top.findNode("clock")
    clock.font = fontOf(42)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.findNode("poll").observeField("fire", "onPoll")
    m.top.findNode("again").observeField("fire", "tryAgain")
    onLook()
    onTick()
    m.people = parseJson(saved("people", "[]"))
    if type(m.people) <> "roArray" then m.people = []
    draw()
    findServer(saved("server"))
end sub

sub shown()
end sub

sub hidden()
    m.top.findNode("tick").control = "stop"
    m.top.findNode("poll").control = "stop"
    m.top.findNode("again").control = "stop"
end sub

sub onLook()
    current = look()
    m.top.findNode("scene").loadingBitmapUri = asset("images/signin.jpg")
    m.top.findNode("scene").failedBitmapUri = asset("images/signin.jpg")
    m.top.findNode("scene").uri = current.folder + "signin.jpg"
    m.top.findNode("logo").loadingBitmapUri = asset("images/logo.png")
    m.top.findNode("logo").failedBitmapUri = asset("images/logo.png")
    m.top.findNode("logo").uri = current.folder + "logo.png"
    group = m.top.findNode("decor")
    group.removeChildrenIndex(group.getChildCount(), 0)
    decor = part("Decor")
    group.appendChild(decor)
    decor.base = current.folder
    decor.pieces = current.signin
    decor.callFunc("build")
    if m.spots.count() > 0 then draw()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
    if m.count <> invalid then
        words = newYearText()
        if words <> m.count.text then m.count.text = words
    end if
end sub

' All of January says welcome, so it never counts down to the year after
function newYearText() as string
    now = CreateObject("roDateTime")
    now.toLocalTime()
    if now.getMonth() = 1 then return "Welcome to " + now.getYear().toStr()
    goal = CreateObject("roDateTime")
    goal.fromISO8601String((now.getYear() + 1).toStr() + "-01-01T00:00:00")
    rest = goal.asSeconds() - now.asSeconds()
    days = rest \ 86400
    hours = rest \ 3600 mod 24
    words = ""
    if days > 0 then words = days.toStr() + "d "
    if days > 0 or hours > 0 then words += hours.toStr() + "h "
    return words + right("0" + (rest \ 60 mod 60).toStr(), 2) + "m " + right("0" + (rest mod 60).toStr(), 2) + "s until " + (now.getYear() + 1).toStr()
end function

' ---------- The server ----------

' Typed or known addresses are tried one by one, the safer ones first
sub findServer(address as string)
    m.top.findNode("again").control = "stop"
    if address = "" then address = said(m.global.bettsSettings.server)
    if address = "" then
        askServer()
        return
    end if
    address = address.trim()
    while right(address, 1) = "/"
        address = left(address, len(address) - 1)
    end while
    if left(address, 4) = "http" then
        m.tries = [address]
        if instr(9, address, ":") = 0 then m.tries.push(address + ":8096")
    else if instr(1, address, ":") > 0 then
        m.tries = ["https://" + address, "http://" + address]
    else
        m.tries = ["https://" + address, "https://" + address + ":8920", "http://" + address + ":8096", "http://" + address]
    end if
    m.typed = address
    say("Connecting to " + address + "...")
    tryNext()
end sub

sub tryNext()
    if m.tries.count() = 0 then
        m.noServer = true
        say(m.typed + " doesn't answer." + chr(10) + "Check that the server is on and this Roku is online.")
        draw()
        m.top.findNode("again").control = "start"
        return
    end if
    m.trying = m.tries.shift()
    m.hello = api(m.trying + "/System/Info/Public", "onHello", "GET", invalid, m.trying, { hello: true, limit: 7000 })
end sub

' Every ten seconds by itself, and with the button. The server may only be starting up.
sub tryAgain()
    if m.noServer <> true or m.dialog <> invalid then return
    findServer(m.typed)
end sub

sub onHello(event as object)
    answer = event.getData()
    if answer.tag <> m.trying then return
    if not answer.ok or type(answer.data) <> "roAssociativeArray" or answer.data.Version = invalid then
        tryNext()
        return
    end if
    m.noServer = false
    who = session()
    who.server = m.trying
    who.token = ""
    m.global.bettsSession = who
    save("server", m.trying)
    ' What proves who someone is only goes to the server that gave it
    home = said(answer.data.Id)
    if saved("serverId") <> "" and saved("serverId") <> home then
        m.people = []
        save("people", "[]")
    end if
    save("serverId", home)
    m.version = said(answer.data.Version)
    m.serverName = said(answer.data.ServerName)
    m.publicAsk = api("/Users/Public", "onPeople")
end sub

sub onPeople(event as object)
    answer = event.getData()
    m.publicPeople = listOf(answer.data)
    say("")
    draw()
    ' One person and "don't ask" goes straight in
    if m.top.args.again <> true and saved("ask", "on") = "off" and m.people.count() > 0 then
        last = saved("last")
        for each person in m.people
            if person.id = last then
                enter(person)
                return
            end if
        end for
    end if
end sub

' ---------- What is on screen ----------

sub say(words as string)
    m.busy.text = words
    m.top.findNode("people").visible = words = ""
end sub

sub draw()
    group = m.top.findNode("people")
    group.removeChildrenIndex(group.getChildCount(), 0)
    m.spots = []
    people = []
    known = {}
    for each person in m.people
        people.push(person)
        known[person.id] = true
    end for
    for each user in m.publicPeople
        if known[user.Id] <> true then people.push({ id: user.Id, name: user.Name, token: "", tag: said(user.PrimaryImageTag), open: user.HasPassword = false })
    end for
    if m.noServer = true then people = []
    step1 = 246
    x = (1920 - people.count() * step1 + 26) / 2
    if x < 96 then x = 96
    m.firstX = x
    for each person in people
        node = group.createChild("Group")
        node.translation = [x, 0]
        addPicture(node, asset("images/circle.png"), 0, 0, 220, 220, "#ffffff14")
        icon = addIcon(node, "user", 55, 55, 110)
        if person.tag <> "" and session().server <> "" then
            mask = node.createChild("MaskGroup")
            mask.maskUri = asset("images/circle.png")
            mask.maskSize = [220, 220]
            face = addPicture(mask, session().server + "/Users/" + person.id + "/Images/Primary?tag=" + person.tag + "&fillWidth=220&fillHeight=220&quality=90", 0, 0, 220, 220)
            face.loadDisplayMode = "scaleToZoom"
            icon.visible = false
        end if
        ring = addPicture(node, asset("images/circle-ring.png"), -6, -6, 232, 232, "#ffffff44")
        label = addLabel(node, person.name, 30, false, -12, 236, "#d6d6de", 244)
        label.horizAlign = "center"
        m.spots.push({ node: node, ring: ring, label: label, action: "person", person: person, row: 0, x: x })
        x += step1
    end for
    m.top.findNode("ask").visible = people.count() > 0

    buttons = m.top.findNode("buttons")
    buttons.removeChildrenIndex(buttons.getChildCount(), 0)
    if m.noServer = true then
        addButton(buttons, 476, 285, "update", "Try again", "", "again")
        addButton(buttons, 793, 651, "house-edit", "Change the server", said(m.typed), "server")
    else
        addButton(buttons, 476, 285, "user-add", "Add account", "", "add")
        addButton(buttons, 793, 651, "house-edit", m.serverName, session().server, "server")
    end if
    if m.version <> "" and m.noServer <> true then
        version = addLabel(buttons, m.version, 24, false, 1412 - 200, 54, "#ffffffcc", 200)
        version.horizAlign = "right"
    end if

    greeting = m.top.findNode("greeting")
    greeting.removeChildrenIndex(greeting.getChildCount(), 0)
    m.count = invalid
    words = look().greeting
    if look().countdown = true then words = newYearText()
    if words <> "" then
        label = CreateObject("roSGNode", "Label")
        label.font = fontOf(32, true)
        label.text = words
        width = label.boundingRect().width + 72
        if look().countdown = true then width = 560
        addShape(greeting, "r32", (1920 - width) / 2, 0, width, 70, "#00000088")
        label.width = width
        label.height = 70
        label.horizAlign = "center"
        label.vertAlign = "center"
        label.translation = [(1920 - width) / 2, 0]
        greeting.appendChild(label)
        if look().countdown = true then m.count = label
    end if
    if m.at >= m.spots.count() then m.at = 0
    light()
end sub

sub addButton(group as object, x as integer, width as integer, icon as string, words as string, small as string, action as string)
    node = group.createChild("Group")
    node.translation = [x, 0]
    plate = addShape(node, "r14", 0, 0, width, 102, "#ffffff2e")
    picture = addIcon(node, icon, 34, 29, 44)
    if small = "" then
        label = addLabel(node, words, 28, false, 96, 34)
        second = invalid
    else
        label = addLabel(node, words, 28, false, 96, 16)
        second = addLabel(node, small, 24, false, 96, 54, "#ffffffcc")
    end if
    m.spots.push({ node: node, plate: plate, label: label, second: second, icon: picture, action: action, row: 1, x: x })
end sub

sub light()
    for i = 0 to m.spots.count() - 1
        spot = m.spots[i]
        on = i = m.at
        if spot.action = "person" then
            if on then spot.ring.blendColor = tone("lamp") else spot.ring.blendColor = "#ffffff44"
            if on then spot.label.color = "#ffffff" else spot.label.color = "#d6d6de"
        else
            if on then spot.plate.blendColor = "#ffffff" else spot.plate.blendColor = "#ffffff2e"
            ink = "#ffffff"
            if on then ink = "#101014"
            spot.label.color = ink
            spot.icon.blendColor = ink
            if spot.second <> invalid then spot.second.color = ink
        end if
    end for
    ' With many people the row moves along
    group = m.top.findNode("people")
    if m.spots.count() > 0 and m.spots[m.at].row = 0 then
        x = m.spots[m.at].x + group.translation[0]
        if x > 1920 - 330 then group.translation = [1920 - 330 - m.spots[m.at].x, 372]
        if x < 96 then group.translation = [96 - m.spots[m.at].x, 372]
        if m.at = 0 then group.translation = [0, 372]
    end if
end sub

' ---------- Signing in ----------

sub enter(person as object)
    m.person = person
    if said(person.token) <> "" and saved3("always", "off") <> "on" then
        say("Welcome back, " + person.name)
        m.check = api("/Users/Me", "onCheck", "GET", invalid, "", { token: person.token })
    else if person.open = true then
        signIn(person.name, "")
    else
        askPassword()
    end if
end sub

sub onCheck(event as object)
    answer = event.getData()
    if answer.ok and answer.data <> invalid then
        welcome(answer.data, m.person.token)
    else if answer.code = 401 or answer.code = 403 then
        say("")
        askPassword()
    else
        say("")
        toast("The server doesn't answer right now.")
    end if
end sub

sub signIn(name as string, words as string)
    say("Signing in...")
    m.signing = api("/Users/AuthenticateByName", "onSignedIn", "POST", { "Username": name, "Pw": words }, name)
end sub

sub onSignedIn(event as object)
    answer = event.getData()
    if answer.ok and answer.data <> invalid and answer.data.User <> invalid then
        welcome(answer.data.User, answer.data.AccessToken)
        return
    end if
    say("")
    if answer.code = 401 then
        toast("Wrong username or password. Check capital letters and try again.")
    else if answer.code = 403 then
        toast("The server blocked this sign-in. The account may be disabled or not allowed on this network.")
    else if answer.code < 100 then
        toast("Couldn't reach the server. Check that it's on.")
    else
        toast("The server had a problem signing you in (error " + answer.code.toStr() + "). Check the server log.")
    end if
end sub

sub welcome(user as object, token as string)
    kept = []
    for each person in m.people
        if person.id <> user.Id then kept.push(person)
    end for
    entry = { id: user.Id, name: user.Name, token: token, tag: said(user.PrimaryImageTag) }
    place = kept.count()
    for i = 0 to m.people.count() - 1
        if m.people[i].id = user.Id then place = i
    end for
    m.people = []
    for i = 0 to kept.count()
        if i = place then m.people.push(entry)
        if i < kept.count() then m.people.push(kept[i])
    end for
    save("people", formatJson(m.people))
    save("last", user.Id)
    settings = user.Configuration
    if settings = invalid then settings = {}
    m.global.bettsApp.callFunc("signedIn", { token: token, userId: user.Id, userName: user.Name, tag: said(user.PrimaryImageTag), settings: settings, admin: user.Policy <> invalid and user.Policy.IsAdministrator = true })
end sub

' ---------- Dialogs ----------

sub showDialog(dialog as object, handler as string)
    m.dialog = dialog
    dialog.observeField("buttonSelected", handler)
    dialog.observeField("wasClosed", "onDialogClosed")
    m.top.getScene().dialog = dialog
end sub

sub onDialogClosed()
    m.dialog = invalid
    m.top.findNode("poll").control = "stop"
    m.top.setFocus(true)
end sub

function keyboard(title as string, hint as string, words as string, secret as boolean) as object
    dialog = CreateObject("roSGNode", "StandardKeyboardDialog")
    dialog.title = title
    if hint <> "" then dialog.message = [hint]
    dialog.text = words
    if secret then dialog.textEditBox.secureMode = true
    dialog.buttons = ["OK", "Cancel"]
    return dialog
end function

function closeDialog() as string ' gives back what was typed
    words = ""
    if m.dialog <> invalid then
        if m.dialog.hasField("text") then words = m.dialog.text
        m.dialog.close = true
    end if
    return words
end function

sub askPassword()
    showDialog(keyboard("Password for " + m.person.name, "", "", true), "onPassword")
end sub

sub onPassword()
    ok = m.dialog.buttonSelected = 0
    words = closeDialog()
    if ok then signIn(m.person.name, words)
end sub

sub askAdd()
    dialog = CreateObject("roSGNode", "StandardMessageDialog")
    dialog.title = "Add account"
    dialog.message = ["Quick Connect signs you in with a code that you type in on your phone or computer, where you're already signed in."]
    dialog.buttons = ["Type a name and password", "Use Quick Connect", "Cancel"]
    showDialog(dialog, "onAdd")
end sub

sub onAdd()
    chosen = m.dialog.buttonSelected
    closeDialog()
    if chosen = 0 then showDialog(keyboard("Name", "", "", false), "onName")
    if chosen = 1 then m.quick = api("/QuickConnect/Initiate", "onQuick", "POST")
end sub

sub onName()
    ok = m.dialog.buttonSelected = 0
    words = closeDialog()
    if ok and words <> "" then
        m.person = { name: words, token: "" }
        askPassword()
    end if
end sub

sub askServer()
    showDialog(keyboard("Server address", "For example betts.tv or 192.168.1.20:8096", said(m.global.bettsSettings.server), false), "onServer")
end sub

sub onServer()
    ok = m.dialog.buttonSelected = 0
    words = closeDialog()
    if ok and words <> "" then
        m.publicPeople = []
        findServer(words)
    end if
end sub

sub onQuick(event as object)
    answer = event.getData()
    if not answer.ok or answer.data = invalid then
        toast("Quick Connect is turned off on this server.")
        return
    end if
    m.secret = answer.data.Secret
    dialog = CreateObject("roSGNode", "StandardMessageDialog")
    dialog.title = "Your code is " + answer.data.Code
    dialog.message = ["On your phone or computer, open Betts.TV, go to your profile and then Quick Connect, and type in this code."]
    dialog.buttons = ["Cancel"]
    showDialog(dialog, "onQuickCancel")
    m.top.findNode("poll").control = "start"
end sub

sub onQuickCancel()
    m.secret = ""
    closeDialog()
end sub

sub onPoll()
    if said(m.secret) = "" then return
    m.pollAsk = api("/QuickConnect/Connect?secret=" + m.secret.encodeUriComponent(), "onQuickState")
end sub

sub onQuickState(event as object)
    answer = event.getData()
    if said(m.secret) = "" or not answer.ok or answer.data = invalid or answer.data.Authenticated <> true then return
    secret = m.secret
    m.secret = ""
    closeDialog()
    say("Signing in...")
    m.signing = api("/Users/AuthenticateWithQuickConnect", "onSignedIn", "POST", { "Secret": secret })
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press or m.spots.count() = 0 then return false
    spot = m.spots[m.at]
    if key = "OK" then
        if m.busy.text <> "" and m.noServer <> true then return true
        if spot.action = "person" then
            enter(spot.person)
        else if spot.action = "server" then
            askServer()
        else if spot.action = "add" then
            if session().server = "" then askServer() else askAdd()
        else if spot.action = "again" then
            tryAgain()
        end if
        return true
    end if
    if key = "left" and m.at > 0 and m.spots[m.at - 1].row = spot.row then
        m.at -= 1
    else if key = "right" and m.at < m.spots.count() - 1 and m.spots[m.at + 1].row = spot.row then
        m.at += 1
    else if key = "down" and spot.row = 0 then
        for i = 0 to m.spots.count() - 1
            if m.spots[i].row = 1 then
                m.at = i
                exit for
            end if
        end for
    else if key = "up" and spot.row = 1 then
        m.at = 0
    else
        return key <> "back"
    end if
    light()
    return true
end function

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
        return
    end if
    m.top.setFocus(true)
end sub
