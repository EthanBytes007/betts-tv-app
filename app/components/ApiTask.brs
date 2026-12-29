' Talks to Jellyfin, many questions at a time, so nothing on screen ever waits.
sub init()
    m.top.functionName = "work"
end sub

sub work()
    port = CreateObject("roMessagePort")
    m.top.observeField("ask", port)
    waiting = {}
    clock = CreateObject("roTimespan")
    while true
        event = wait(500, port)
        if type(event) = "roSGNodeEvent" then
            ask = event.getData()
            if ask <> invalid then send(ask, port, waiting, clock)
        else if type(event) = "roUrlEvent" then
            id = event.getSourceIdentity().toStr()
            entry = waiting[id]
            if entry <> invalid then
                waiting.delete(id)
                finish(entry.ask, event.getResponseCode(), event.getString())
            end if
        end if
        now = clock.totalMilliseconds()
        late = []
        for each id in waiting
            if now > waiting[id].until then late.push(id)
        end for
        for each id in late
            entry = waiting[id]
            waiting.delete(id)
            entry.request.asyncCancel()
            finish(entry.ask, -28, "")
        end for
    end while
end sub

sub send(ask as object, port as object, waiting as object, clock as object)
    who = m.global.bettsSession
    address = ask.path
    if left(address, 4) <> "http" then address = who.server + address
    request = CreateObject("roUrlTransfer")
    request.setCertificatesFile("common:/certs/ca-bundle.crt")
    request.initClientCertificates()
    request.setMessagePort(port)
    request.enableEncodings(true)
    request.retainBodyOnError(true)
    request.setUrl(address)
    request.addHeader("Accept", "application/json")
    ' The token only goes to our own server
    if left(address, len(who.server)) = who.server then
        request.addHeader("Authorization", authorization(who, said(ask.extra.token)))
    else if ask.extra.hello = true then
        request.addHeader("Authorization", authorization(who, "none"))
    end if
    if ask.method = "GET" then
        started = request.asyncGetToString()
    else
        request.setRequest(ask.method)
        if ask.extra.text <> invalid then ' a problem report
            request.addHeader("Content-Type", "text/plain")
            started = request.asyncPostFromString(ask.extra.text)
        else
            request.addHeader("Content-Type", "application/json")
            started = request.asyncPostFromString(ask.body)
        end if
    end if
    limit = 20000
    if ask.extra.limit <> invalid then limit = ask.extra.limit
    if started then
        waiting[request.getIdentity().toStr()] = { ask: ask, request: request, until: clock.totalMilliseconds() + limit }
    else
        finish(ask, 0, "")
    end if
end sub

function authorization(who as object, token as string) as string
    words = "MediaBrowser Client=" + quoted("Betts.TV") + ", Device=" + quoted(who.device) + ", DeviceId=" + quoted(who.deviceId) + ", Version=" + quoted(appVersion())
    if token = "" then token = who.token
    if token <> "" and token <> "none" then words += ", Token=" + quoted(token)
    return words
end function

function quoted(words as string) as string
    return chr(34) + words.replace(chr(34), "") + chr(34)
end function

sub finish(ask as object, code as integer, words as string)
    data = invalid
    if words <> "" then
        start = left(words.trim(), 1)
        if start = "{" or start = "[" or start = chr(34) or start = "t" or start = "f" then data = parseJson(words)
    end if
    ask.answer = { ok: code >= 200 and code < 300, code: code, data: data, tag: ask.tag }
end sub
