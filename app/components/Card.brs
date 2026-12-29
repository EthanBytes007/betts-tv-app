' One title in a row or grid.
sub init()
    m.all = m.top.findNode("all")
    m.ring = m.top.findNode("ring")
    m.title = m.top.findNode("title")
    m.line2 = m.top.findNode("line2")
    m.title.font = fontOf(26)
    m.line2.font = fontOf(23)
    m.line2.color = "#a9a9b4"
    m.icon = m.top.findNode("icon")
    m.picture = m.top.findNode("picture")
    m.picture.observeField("loadStatus", "onPicture")
    m.dressed = ""
end sub

sub onContent()
    card = m.top.itemContent
    if card = invalid or m.top.width = 0 then return
    w = m.top.width
    if card.margin > 0 then w -= 2 * card.margin
    m.top.findNode("whole").translation = [card.margin, card.margin]
    h = w * 1.5
    if card.shape = "wide" or card.shape = "folder" then h = w * 0.5625
    if card.shape = "person" or card.shape = "square" then h = w
    if card.shape = "word" then h = 74
    if m.dressed <> card.shape + w.toStr() then dressFor(card.shape, w, h)

    m.title.text = card.title
    m.line2.text = card.line2
    m.picture.uri = card.picture
    m.icon.uri = asset("images/i-" + card.icon.replace("_", "-") + ".png")
    m.icon.visible = card.shape <> "word"

    going = card.progress > 0
    m.top.findNode("line").visible = going
    done = m.top.findNode("lineDone")
    done.visible = going
    if going then done.width = (w - 24) * card.progress

    badge = m.top.findNode("badge")
    words = m.top.findNode("badgeText")
    mark = m.top.findNode("badgeIcon")
    badge.visible = card.done or card.count > 0
    words.visible = card.count > 0 and not card.done
    mark.visible = card.done
    if card.count > 99 then words.text = "99+" else words.text = card.count.toStr()
    m.top.findNode("heart").visible = card.heart
    onFocus()
end sub

' Everything that stays the same as long as the shape does
sub dressFor(shape as string, w as float, h as float)
    m.dressed = shape + w.toStr()
    round = shape = "person"
    under = m.top.findNode("under")
    mask = m.top.findNode("mask")
    if round then
        under.uri = asset("images/circle.png")
        mask.maskUri = asset("images/circle.png")
        m.ring.uri = asset("images/circle-ring.png")
    else
        under.uri = asset("images/r14.9.png")
        name = "wide"
        if shape = "poster" or shape = "square" then name = shape
        mask.maskUri = asset("images/mask-" + name + ".png")
        m.ring.uri = asset("images/ring22.9.png")
    end if
    under.blendColor = tone("surface")
    mask.maskSize = [w, h]
    for each node in [under, m.picture]
        node.width = w
        node.height = h
    end for
    m.ring.translation = [-9, -9]
    m.ring.width = w + 18
    m.ring.height = h + 18
    m.ring.blendColor = tone("accent")
    size = 88
    m.icon.width = size
    m.icon.height = size
    m.icon.translation = [(w - size) / 2, (h - size) / 2]
    line = m.top.findNode("line")
    line.translation = [12, h - 22]
    line.width = w - 24
    done = m.top.findNode("lineDone")
    done.translation = [12, h - 22]
    done.color = tone("lamp")
    badge = m.top.findNode("badge")
    badge.uri = asset("images/circle.png")
    badge.blendColor = "#101014"
    badge.width = 46
    badge.height = 46
    badge.translation = [w - 56, 10]
    words = m.top.findNode("badgeText")
    words.font = fontOf(23, true)
    words.width = 46
    words.height = 46
    words.translation = [w - 56, 10]
    mark = m.top.findNode("badgeIcon")
    mark.uri = asset("images/i-check.png")
    mark.width = 30
    mark.height = 30
    mark.translation = [w - 48, 18]
    heart = m.top.findNode("heart")
    heart.uri = asset("images/i-heart.png")
    heart.blendColor = "#e5262f"
    heart.width = 38
    heart.height = 38
    heart.translation = [12, 12]
    for each label in [m.title, m.line2]
        label.width = w
        if shape = "wide" or shape = "folder" then label.horizAlign = "left" else label.horizAlign = "center"
    end for
    m.title.translation = [0, h + 18]
    if shape = "word" then m.title.translation = [0, 20]
    m.line2.translation = [0, h + 52]
end sub

sub onPicture()
    if m.picture.loadStatus = "ready" then m.icon.visible = false
end sub

sub onFocus()
    on = m.top.itemHasFocus and (m.top.rowListHasFocus or m.top.gridHasFocus)
    m.ring.visible = on
    if on then m.title.color = "#ffffff" else m.title.color = "#d6d6de"
end sub
