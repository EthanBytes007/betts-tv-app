sub init()
    m.top.functionName = "check"
end sub

sub check()
    saved = CreateObject("roRegistrySection", "betts")
    count = saved.read("opened").toInt() + 1
    saved.write("opened", count.toStr())
    saved.flush()
    m.top.result = { id: "settings", good: true, text: "opened " + count.toStr() + " times" }

    code = ask("https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/live/roku.json").code
    m.top.result = { id: "internet", good: code = 200, text: "GitHub answered " + code.toStr() }

    ' Only the public name and version, the same as any app sees before signing in
    for each address in ["https://betts.tv", "http://betts.tv:8096", "https://betts.tv:8920", "http://betts.tv"]
        answer = ask(address + "/System/Info/Public")
        if answer.code = 200 then
            info = parseJson(answer.text)
            if type(info) = "roAssociativeArray" and info.version <> invalid then
                m.top.result = { id: "server", good: true, text: address + " is Jellyfin " + info.version }
                return
            end if
        end if
    end for
    m.top.result = { id: "server", good: false, text: "no answer from betts.tv" }
end sub

function ask(address as string) as object
    port = CreateObject("roMessagePort")
    request = CreateObject("roUrlTransfer")
    request.setCertificatesFile("common:/certs/ca-bundle.crt")
    request.initClientCertificates()
    request.setMessagePort(port)
    request.setUrl(address)
    if request.asyncGetToString() then
        event = wait(8000, port)
        if type(event) = "roUrlEvent" then return { code: event.getResponseCode(), text: event.getString() }
        request.asyncCancel()
    end if
    return { code: 0, text: "" }
end function
