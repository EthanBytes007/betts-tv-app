sub init()
    m.rows = {}
end sub

sub begin()
    m.top.findNode("version").text = "Test app " + appVersion() + " came from GitHub"
    info = CreateObject("roDeviceInfo")
    os = info.getOSVersion()
    m.top.findNode("device").text = info.getModelDisplayName() + "  -  model " + info.getModel() + "  -  Roku OS " + os.major + "." + os.minor + "  -  " + info.getDisplayMode()
    m.top.findNode("keys").text = "Press any button to test the remote. Back closes the app."

    ' 1: how parts of the app find each other
    withName = CreateObject("roSGNode", "BettsTV:CheckRow")
    without = CreateObject("roSGNode", "CheckRow")
    if withName <> invalid then m.kind = "BettsTV:CheckRow" else m.kind = "CheckRow"
    add("parts", "Parts of the app", "full name " + found(withName) + ", short name " + found(without), withName <> invalid or without <> invalid)

    ' 2: pictures inside the app
    add("picture", "Pictures in the app", "loading...", invalid)
    logo = m.top.findNode("logo")
    logo.observeField("loadStatus", "onPicture")
    logo.uri = "libpkg:/images/logo.png"

    ' 3: work in the background
    add("settings", "Remembers settings", "waiting...", invalid)
    add("internet", "Internet from the app", "waiting...", invalid)
    add("server", "Your server", "waiting...", invalid)
    m.work = CreateObject("roSGNode", "BettsTV:CheckTask")
    if m.work = invalid then m.work = CreateObject("roSGNode", "CheckTask")
    if m.work = invalid then
        set("settings", "no background work possible", false)
    else
        m.work.observeField("result", "onResult")
        m.work.control = "RUN"
        m.wait = CreateObject("roSGNode", "Timer")
        m.wait.duration = 45
        m.wait.observeField("fire", "onLate")
        m.wait.control = "start"
    end if
    m.top.setFocus(true)
end sub

function found(node as dynamic) as string
    if node = invalid then return "no"
    return "yes"
end function

sub add(id as string, title as string, text as string, good as dynamic)
    row = CreateObject("roSGNode", m.kind)
    if row = invalid then return
    m.top.findNode("list").appendChild(row)
    m.rows[id] = row
    row.title = title
    set(id, text, good)
end sub

sub set(id as string, text as string, good as dynamic)
    row = m.rows[id]
    if row = invalid then return
    row.text = text
    if good = invalid then
        row.state = "waiting"
    else if good then
        row.state = "good"
    else
        row.state = "bad"
    end if
end sub

sub onPicture()
    status = m.top.findNode("logo").loadStatus
    logo = m.top.findNode("logo")
    if status = "ready" then set("picture", "shown from " + left(logo.uri, instr(1, logo.uri, "/")), true)
    if status = "failed" then
        ' Not every Roku OS may know the first way
        if left(logo.uri, 3) = "lib" then
            logo.uri = "pkg:/images/logo.png"
        else
            set("picture", "could not be shown", false)
        end if
    end if
end sub

sub onResult()
    result = m.work.result
    set(result.id, result.text, result.good)
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "back" then
        m.top.getScene().leave = true
        return true
    end if
    m.top.findNode("keys").text = "You pressed: " + key
    return true
end function

sub onLate()
    for each id in ["settings", "internet", "server"]
        if m.rows[id] <> invalid and m.rows[id].state = "waiting" then set(id, "no answer", false)
    end for
end sub
