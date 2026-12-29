' Menu, profile, logo, pages, settings and clock. The page gives it focus and hears what was chosen.
sub init()
    m.items = []
    m.at = -1
end sub

sub begin()
    group = m.top.findNode("items")
    for each entry in [["menu", "menu", 137], ["user", "user", 235], ["home", "Home", 779], ["favorites", "Favorites", 953], ["search", "Search", 1134], ["settings", "settings", 1660]]
        picture = entry[0] = "menu" or entry[0] = "user" or entry[0] = "settings"
        node = group.createChild("Group")
        if picture then
            plate = addPicture(node, asset("images/circle.png"), entry[2] - 39, 56, 78, 78, "#ffffff")
            icon = addIcon(node, entry[1], entry[2] - 21, 74, 42)
            m.items.push({ id: entry[0], plate: plate, icon: icon })
        else
            label = CreateObject("roSGNode", "Label")
            label.font = fontOf(30, true)
            label.text = entry[1]
            width = label.boundingRect().width + 62
            plate = addShape(node, "r39", entry[2] - width / 2, 56, width, 78, "#ffffff")
            label.width = width
            label.height = 78
            label.horizAlign = "center"
            label.vertAlign = "center"
            label.translation = [entry[2] - width / 2, 56]
            node.appendChild(label)
            m.items.push({ id: entry[0], plate: plate, label: label })
        end if
    end for
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.observeField("focusedChild", "light")
    onTick()
    onLook()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
end sub

sub onLook()
    if m.items.count() = 0 then return
    logo = m.top.findNode("logo")
    logo.loadingBitmapUri = asset("images/logo.png")
    logo.failedBitmapUri = asset("images/logo.png")
    logo.uri = look().folder + "logo.png"
    light()
end sub

sub onLogo()
    m.top.findNode("logo").visible = m.top.showLogo
end sub

sub onAsked()
    for i = 0 to m.items.count() - 1
        if m.items[i].id = m.top.focusedItem then m.at = i
    end for
    light()
end sub

sub light()
    inside = m.top.isInFocusChain()
    for i = 0 to m.items.count() - 1
        item = m.items[i]
        ink = "#ffffff"
        if inside and i = m.at then
            item.plate.opacity = 1
            item.plate.blendColor = tone("accent")
            ink = tone("on-accent")
        else if item.id = m.top.current then
            item.plate.opacity = 0.28
            item.plate.blendColor = "#ffffff"
        else
            item.plate.opacity = 0
        end if
        if item.icon <> invalid then item.icon.blendColor = ink else item.label.color = ink
    end for
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "left" then
        if m.at > 0 then m.at -= 1 else m.top.chosen = "menu"
    else if key = "right" then
        if m.at < m.items.count() - 1 then m.at += 1
    else if key = "OK" then
        m.top.chosen = m.items[m.at].id
        return true
    else
        return false
    end if
    light()
    return true
end function
