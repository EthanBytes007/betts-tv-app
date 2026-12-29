' A list to pick one thing from: sorting, subtitles, letters. options: [{ text, on }]
sub init()
    m.rows = []
end sub

sub begin()
    options = m.top.options
    m.count = options.count()
    m.most = 9
    height = m.count
    if height > m.most then height = m.most
    tall = height * 82 + 150
    y = (1080 - tall) / 2
    panel = m.top.findNode("panel")
    addShape(panel, "r32", 1240, y, 600, tall, tone("surface"))
    addLabel(panel, m.top.title, 40, true, 1284, y + 40, "#ffffff", 520)
    view = m.top.findNode("view")
    view.translation = [1264, y + 116]
    view.clippingRect = [0, 0, 552, height * 82]
    list = m.top.findNode("list")
    for i = 0 to m.count - 1
        row = list.createChild("Group")
        row.translation = [0, i * 82]
        plate = addShape(row, "r20", 0, 0, 552, 78, "#ffffff")
        label = addLabel(row, options[i].text, 29, true, 28, 0, "#ffffff", 440)
        label.height = 78
        label.vertAlign = "center"
        mark = addIcon(row, "check", 490, 20, 38, tone("lamp"))
        mark.visible = options[i].on = true
        m.rows.push({ plate: plate, label: label, mark: mark })
        if options[i].on = true then m.top.at = i
    end for
    light()
end sub

sub light()
    for i = 0 to m.count - 1
        on = i = m.top.at
        m.rows[i].plate.visible = on
        if on then m.rows[i].label.color = "#101014" else m.rows[i].label.color = "#ffffff"
    end for
    list = m.top.findNode("list")
    y = m.top.at * 82 + list.translation[1]
    if y > (m.most - 1) * 82 then list.translation = [0, (m.most - 1 - m.top.at) * 82]
    if y < 0 then list.translation = [0, -m.top.at * 82]
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "down" and m.top.at < m.count - 1 then
        m.top.at += 1
        light()
    else if key = "up" and m.top.at > 0 then
        m.top.at -= 1
        light()
    else if key = "OK" then
        m.top.chosen = m.top.at
    else if key = "back" or key = "left" then
        m.top.closed = true
    end if
    return true
end function
