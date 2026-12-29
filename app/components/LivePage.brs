' Live TV: a row for each channel with what is on now and later, the recordings, and what is planned.
sub init()
    m.place = "rows"
    m.tool = 0
    m.mode = "guide"
    m.channels = []
    m.acts = []
    m.timers = {}
end sub

sub begin()
    m.rows = m.top.findNode("rows")
    dressRows(m.rows)
    m.rows.observeField("rowItemSelected", "onSelected")
    m.top.findNode("name").font = fontOf(54, true)
    m.top.findNode("name").text = m.top.args.name
    m.top.findNode("clock").font = fontOf(42)
    m.top.findNode("empty").font = fontOf(34)
    m.top.findNode("tick").observeField("fire", "onTick")
    m.top.findNode("tick").control = "start"
    m.top.findNode("fresh").observeField("fire", "load")
    m.top.findNode("fresh").control = "start"
    m.tools = []
    list = [["guide", "tv-guide", "Guide"], ["recordings", "movie", "Recordings"], ["planned", "calendar", "Planned"], ["house", "house", "Home"]]
    x = 1652 - list.count() * 82
    for each tool in list
        node = m.top.findNode("tools").createChild("Group")
        node.translation = [x, 54]
        plate = addPicture(node, asset("images/circle.png"), 0, 0, 76, 76, "#ffffff")
        icon = addIcon(node, tool[1], 18, 18, 40)
        words = addLabel(node, tool[2], 22, false, -42, 80, "#ffffff", 160)
        words.horizAlign = "center"
        m.tools.push({ id: tool[0], plate: plate, icon: icon, words: words })
        x += 82
    end for
    m.top.observeField("focusedChild", "light")
    onTick()
    backdropOff()
    say("Loading...")
    load()
end sub

sub backdropOff()
    m.global.bettsApp.callFunc("backdrop", "", 0, false)
end sub

sub shown()
    backdropOff()
    load()
end sub

sub hidden()
end sub

sub onLook()
    light()
end sub

sub onTick()
    m.top.findNode("clock").text = clockText()
end sub

sub say(words as string)
    m.top.findNode("empty").text = words
end sub

sub load()
    if m.mode = "guide" then
        ' What is planned already comes first, because the guide itself doesn't always say it
        m.timersAsk = api("/LiveTv/Timers", "onTimers")
        m.asked = api(userPath("/LiveTv/Channels?limit=100&addCurrentProgram=true&enableFavoriteSorting=true&enableImageTypes=Primary&imageTypeLimit=1"), "onChannels")
    else if m.mode = "recordings" then
        m.asked = api(userPath("/LiveTv/Recordings?limit=100" + cardFields()), "onRecordings")
    else
        m.planned = {}
        m.asks = [api("/LiveTv/Timers", "onPlanned", "GET", invalid, "timers"), api("/LiveTv/SeriesTimers", "onPlanned", "GET", invalid, "series")]
    end if
end sub

function isoAt(ahead as integer) as string
    time = CreateObject("roDateTime")
    time.fromSeconds(time.asSeconds() + ahead)
    return time.toISOString()
end function

sub onTimers(event as object)
    m.timers = {}
    for each timer in listOf(event.getData().data)
        if said(timer.ProgramId) <> "" and said(timer.Status) <> "Cancelled" then m.timers[timer.ProgramId] = timer
    end for
end sub

sub onChannels(event as object)
    answer = event.getData()
    if m.mode <> "guide" then return
    if not answer.ok then
        say("The server doesn't answer right now.")
        return
    end if
    m.channels = listOf(answer.data)
    if m.channels.count() = 0 then
        say("There are no channels.")
        fillRows(m.rows, [], [])
        m.place = "tools"
        if m.top.isInFocusChain() then giveFocus()
        return
    end if
    ids = []
    for each channel in m.channels
        ids.push(channel.Id)
    end for
    m.programsAsk = api("/LiveTv/Programs", "onPrograms", "POST", { "ChannelIds": ids, "UserId": session().userId, "MinEndDate": isoAt(0), "MaxStartDate": isoAt(21600), "SortBy": ["StartDate"], "EnableTotalRecordCount": false, "EnableImages": true, "ImageTypeLimit": 1, "EnableImageTypes": ["Primary", "Thumb"] })
end sub

sub onPrograms(event as object)
    if m.mode <> "guide" then return
    found = {}
    for each program in listOf(event.getData().data)
        id = said(program.ChannelId)
        if found[id] = invalid then found[id] = []
        if found[id].count() < 12 then found[id].push(program)
    end for
    rows = []
    shapes = []
    for each channel in m.channels
        row = CreateObject("roSGNode", "ContentNode")
        row.title = joined([channel.ChannelNumber, channel.Name], "  ")
        list = found[channel.Id]
        if list = invalid or list.count() = 0 then
            row.appendChild(cardOf(channel, "wide"))
        else
            for each program in list
                card = cardOf(program, "wide")
                begins = secondsOf(program.StartDate)
                ends = secondsOf(program.EndDate)
                now = CreateObject("roDateTime").asSeconds()
                card.line2 = programTime(program)
                airing = begins <= now and ends > now
                if airing and ends > begins then card.progress = (now - begins) / (ends - begins)
                if card.picture = "" and tagOf(channel, "Primary") <> "" and airing then card.picture = imageUrl(channel.Id, "Primary", tagOf(channel, "Primary"), 448, 252)
                timer = said(program.TimerId)
                series = said(program.SeriesTimerId)
                planned = m.timers[program.Id]
                if timer = "" and planned <> invalid then timer = said(planned.Id)
                if series = "" and planned <> invalid then series = said(planned.SeriesTimerId)
                if timer <> "" then card.line2 = "Recording   " + card.line2
                card.addFields({ airing: airing, timer: timer, seriesTimer: series, isSeries: program.IsSeries = true, info: channel.Id })
                row.appendChild(card)
            end for
        end if
        rows.push(row)
        shapes.push("wide")
    end for
    display(rows, shapes)
end sub

sub display(rows as object, shapes as object)
    say("")
    fillRows(m.rows, rows, shapes)
    if rows.count() = 0 then m.place = "tools"
    if m.top.isInFocusChain() then giveFocus()
end sub

sub onRecordings(event as object)
    if m.mode <> "recordings" then return
    items = listOf(event.getData().data)
    if items.count() = 0 then
        display([], [])
        say("There are no recordings.")
    else
        display([rowOf("Recordings", items, "wide")], ["wide"])
    end if
end sub

sub onPlanned(event as object)
    answer = event.getData()
    if m.mode <> "planned" then return
    m.planned[answer.tag] = listOf(answer.data)
    if m.planned.count() < 2 then return
    rows = []
    shapes = []
    for each group in [["timers", "Planned recordings"], ["series", "Shows that are recorded"]]
        list = m.planned[group[0]]
        if list.count() > 0 then
            row = CreateObject("roSGNode", "ContentNode")
            row.title = group[1]
            for each timer in list
                card = cardOf({ Id: timer.Id, Name: timer.Name, Type: "Program", StartDate: iff(group[0] = "timers", timer.StartDate, ""), EndDate: timer.EndDate, ChannelName: timer.ChannelName }, "wide")
                card.addFields({ airing: false, timer: iff(group[0] = "timers", timer.Id, ""), seriesTimer: iff(group[0] = "series", timer.Id, ""), isSeries: false })
                row.appendChild(card)
            end for
            rows.push(row)
            shapes.push("wide")
        end if
    end for
    display(rows, shapes)
    if rows.count() = 0 then say("Nothing is planned.")
end sub

' ---------- Choosing ----------

sub onSelected()
    spot = m.rows.rowItemSelected
    card = m.rows.content.getChild(spot[0]).getChild(spot[1])
    if card = invalid then return
    if card.kind <> "Program" then
        if card.kind = "TvChannel" then watch(card.itemId) else openCard(card)
        return
    end if
    if card.airing and card.timer = "" and card.seriesTimer = "" then
        watch(card.info) ' the star button has the rest
        return
    end if
    programMenu(card)
end sub

sub watch(channel as string)
    ids = []
    at = 0
    for i = 0 to m.channels.count() - 1
        ids.push(m.channels[i].Id)
        if m.channels[i].Id = channel then at = i
    end for
    if ids.count() = 0 then openPage("PlayerPage", { id: channel }) else openPage("PlayerPage", { queue: ids, from: at })
end sub

sub programMenu(card as object)
    m.card = card
    list = []
    if card.airing then list.push(["watch", "Watch"])
    if card.timer <> "" then list.push(["cancel", "Don't record"]) else if card.seriesTimer = "" then list.push(["record", "Record"])
    if card.seriesTimer <> "" then list.push(["cancelseries", "Stop recording the show"]) else if card.isSeries then list.push(["recordseries", "Record the whole show"])
    m.acts = []
    options = []
    for each one in list
        m.acts.push(one[0])
        options.push({ text: one[1], on: false })
    end for
    pickFrom(card.title, options, "onAct")
end sub

sub onAct()
    act = m.acts[m.picker.chosen]
    closePicker()
    if act <> "watch" then toast("One moment...")
    if act = "watch" then
        watch(m.card.info)
    else if act = "cancel" then
        m.doing = api("/LiveTv/Timers/" + m.card.timer, "onDone", "DELETE")
    else if act = "cancelseries" then
        m.doing = api("/LiveTv/SeriesTimers/" + m.card.seriesTimer, "onDone", "DELETE")
    else
        m.doing = api("/LiveTv/Timers/Defaults?programId=" + m.card.itemId, "onDefaults", "GET", invalid, act)
    end if
end sub

sub onDefaults(event as object)
    answer = event.getData()
    if not answer.ok then
        onDone(event)
        return
    end if
    m.doing = api(iff(answer.tag = "recordseries", "/LiveTv/SeriesTimers", "/LiveTv/Timers"), "onDone", "POST", answer.data)
end sub

sub onDone(event as object)
    answer = event.getData()
    if answer.ok then
        toast("Done.")
        load()
    else if answer.code = 401 or answer.code = 403 then
        toast("This account isn't allowed to record.")
    else
        toast("That didn't work. The server answered " + answer.code.toStr() + ".")
    end if
end sub

' ---------- Moving ----------

sub light()
    if m.tools = invalid then return
    inside = m.top.isInFocusChain() and m.place = "tools"
    for i = 0 to m.tools.count() - 1
        tool = m.tools[i]
        on = inside and i = m.tool
        tool.words.visible = on
        tool.plate.opacity = iff(on, 1, 0)
        tool.icon.blendColor = iff(on, "#101014", iff(tool.id = m.mode, tone("lamp"), "#ffffff"))
    end for
end sub

sub giveFocus()
    if m.picker <> invalid then
        m.picker.setFocus(true)
    else if m.place = "rows" and m.rows.content <> invalid and m.rows.content.getChildCount() > 0 then
        m.rows.setFocus(true)
    else
        m.top.findNode("tools").setFocus(true)
    end if
    light()
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if m.place = "rows" and m.rows.isInFocusChain() then
        if key = "up" then
            m.place = "tools"
            giveFocus()
        else if key = "left" then
            m.global.bettsApp.callFunc("showMenu", m.top.args.id)
        else if key = "options" then
            card = cardAt(m.rows)
            if card <> invalid and card.kind = "Program" then programMenu(card) else cardMenu(card)
        else if key = "play" then
            card = cardAt(m.rows)
            if card <> invalid and card.kind = "Program" and card.airing then watch(card.info) else playCard(card)
        else
            return false
        end if
        return true
    end if
    if key = "left" then
        if m.tool > 0 then m.tool -= 1 else m.global.bettsApp.callFunc("showMenu", m.top.args.id)
    else if key = "right" then
        if m.tool < m.tools.count() - 1 then m.tool += 1
    else if key = "down" then
        m.place = "rows"
        giveFocus()
    else if key = "OK" and m.place = "tools" then
        id = m.tools[m.tool].id
        if id = "house" then
            m.global.bettsApp.callFunc("goHome")
        else
            m.mode = id
            m.place = "rows"
            say("Loading...")
            load()
        end if
    else
        return key = "up"
    end if
    light()
    return true
end function
