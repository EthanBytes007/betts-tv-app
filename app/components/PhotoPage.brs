' One photo at a time. Left and right go through the album, OK or play starts a slideshow.
sub init()
    m.front = "one"
    m.playing = false
end sub

sub begin()
    m.ids = m.top.args.ids
    m.at = m.top.args.at
    m.top.findNode("words").font = fontOf(30)
    seconds = saved3("photoseconds", "8").toInt()
    m.top.findNode("turn").duration = seconds
    m.top.findNode("turn").observeField("fire", "onTurn")
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
    show()
end sub

sub shown()
end sub

sub hidden()
    m.top.findNode("turn").control = "stop"
end sub

sub onLook()
end sub

sub show()
    back = iff(m.front = "one", "two", "one")
    poster = m.top.findNode(back)
    poster.uri = session().server + "/Items/" + m.ids[m.at] + "/Images/Primary?maxWidth=1920&maxHeight=1080&quality=90"
    swap = m.top.findNode("swap")
    swap.control = "stop"
    m.top.findNode("in").fieldToInterp = back + ".opacity"
    m.top.findNode("out").fieldToInterp = m.front + ".opacity"
    m.front = back
    swap.control = "start"
    words = (m.at + 1).toStr() + " / " + m.ids.count().toStr()
    m.top.findNode("words").text = iff(m.playing, "", words)
end sub

sub onTurn()
    m.at = (m.at + 1) mod m.ids.count()
    show()
end sub

sub giveFocus()
    m.top.setFocus(true)
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    timer = m.top.findNode("turn")
    if key = "right" and m.at < m.ids.count() - 1 then
        m.at += 1
    else if key = "left" and m.at > 0 then
        m.at -= 1
    else if key = "OK" or key = "play" then
        m.playing = not m.playing
        timer.control = iff(m.playing, "start", "stop")
        toast(iff(m.playing, "Slideshow", "Slideshow stopped"))
    else
        return key <> "back"
    end if
    if m.playing then timer.control = "start" ' the full time for this one
    show()
    return true
end function
