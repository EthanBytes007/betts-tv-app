' A song, or a video of a playlist, as one line of a list.
sub init()
    m.plate = m.top.findNode("plate")
    m.number = m.top.findNode("number")
    m.title = m.top.findNode("title")
    m.artist = m.top.findNode("artist")
    m.length = m.top.findNode("length")
    m.heart = m.top.findNode("heart")
    m.plate.uri = asset("images/r14.9.png")
    m.plate.height = 80
    m.heart.uri = asset("images/i-heart.png")
    m.heart.blendColor = "#e5262f"
    m.number.font = fontOf(26)
    m.title.font = fontOf(29, true)
    m.artist.font = fontOf(23)
    m.length.font = fontOf(26)
end sub

sub onContent()
    row = m.top.itemContent
    if row = invalid or m.top.width = 0 then return
    w = m.top.width
    m.plate.width = w
    m.number.text = row.number
    m.number.translation = [6, 25]
    m.title.text = row.title
    m.title.width = w - 280
    m.artist.text = row.under
    m.artist.width = w - 280
    m.artist.translation = [88, 47]
    if row.under = "" then m.title.translation = [88, 23] else m.title.translation = [88, 10]
    m.length.text = row.span
    m.length.translation = [w - 152, 25]
    m.heart.translation = [w - 180, 28]
    m.heart.visible = row.heart
    onFocus()
end sub

sub onFocus()
    row = m.top.itemContent
    if row = invalid then return
    on = m.top.itemHasFocus and (m.top.listHasFocus or m.top.gridHasFocus)
    m.plate.visible = on
    m.plate.blendColor = tone("accent")
    ink = "#ffffff"
    soft = "#a9a9b4"
    if row.now then
        ink = tone("lamp")
        soft = ink
    end if
    if on then
        ink = tone("on-accent")
        soft = ink
    end if
    m.title.color = ink
    m.number.color = soft
    m.artist.color = soft
    m.length.color = soft
end sub
