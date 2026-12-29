' Gets roku.json from GitHub, loads the app that it names, and shows it.
sub init()
    m.top.backgroundColor = "#0b0b0e"
    m.top.backgroundUri = ""
    m.words = m.top.findNode("words")
    m.stage = m.top.findNode("stage")
    m.slow = m.top.findNode("slow")
    m.again = m.top.findNode("again")
    m.slow.observeField("fire", "onSlow")
    m.again.observeField("fire", "start")
    m.running = false
    m.stuck = false ' waiting for OK
    m.top.setFocus(true)
    start()
end sub

sub start()
    if m.running then return
    m.again.control = "stop"
    m.stuck = false
    m.words.text = ""
    m.slow.control = "start"
    m.look = CreateObject("roSGNode", "LookTask")
    m.look.observeField("answer", "onAnswer")
    m.look.control = "RUN"
end sub

sub onSlow()
    if not m.running and m.words.text = "" then m.words.text = "Getting the newest version..."
end sub

sub onAnswer()
    answer = m.look.answer
    if answer.app = invalid then
        trouble(answer.trouble)
        return
    end if
    if m.library <> invalid then m.top.removeChild(m.library)
    m.library = CreateObject("roSGNode", "ComponentLibrary")
    m.library.id = "BettsTV"
    m.library.observeField("loadStatus", "onLibrary")
    m.top.appendChild(m.library)
    m.library.uri = answer.app
end sub

sub onLibrary()
    status = m.library.loadStatus
    if status = "failed" then
        trouble("The app could not be downloaded.")
    else if status = "ready" and not m.running then
        app = CreateObject("roSGNode", "BettsTV:BettsApp")
        if app = invalid then
            trouble("The app was downloaded, but it did not start.")
            return
        end if
        m.running = true
        m.slow.control = "stop"
        m.words.visible = false
        m.stage.appendChild(app)
        m.top.findNode("logo").visible = false
        app.setFocus(true)
        app.callFunc("begin")
    end if
end sub

sub trouble(what as dynamic)
    m.slow.control = "stop"
    if what = invalid then what = "Something went wrong."
    m.words.text = what + chr(10) + "Check that this Roku is online. Press OK to try again."
    m.top.setFocus(true)
    m.stuck = true
    m.again.control = "start"
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "OK" and m.stuck then
        start()
        return true
    end if
    return false ' Back closes the app
end function
