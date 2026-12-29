' Asks GitHub which version of the app is the newest.
sub init()
    m.top.functionName = "look"
end sub

sub look()
    ' TVs that joined the beta in the app's settings get the beta
    name = "roku.json"
    if CreateObject("roRegistrySection", "betts").read("channel") = "beta" then name = "roku-beta.json"
    time = CreateObject("roDateTime").asSeconds()
    address = "https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/live/" + name + "?" + (time \ 60).toStr()

    port = CreateObject("roMessagePort")
    request = CreateObject("roUrlTransfer")
    request.setCertificatesFile("common:/certs/ca-bundle.crt")
    request.initClientCertificates()
    request.setMessagePort(port)
    request.setUrl(address)
    text = ""
    if request.asyncGetToString() then
        event = wait(12000, port)
        if type(event) = "roUrlEvent" then
            if event.getResponseCode() = 200 then text = event.getString()
        else
            request.asyncCancel()
        end if
    end if
    if text = "" then
        m.top.answer = { trouble: "The newest version could not be found." }
        return
    end if

    file = parseJson(text)
    if type(file) <> "roAssociativeArray" or not isText(file.app) or not ours(file.app) then
        m.top.answer = { trouble: "The newest version has a mistake in it." }
        return
    end if
    m.top.answer = { app: file.app }
end sub

function isText(value as dynamic) as boolean
    return type(value) = "roString" or type(value) = "String"
end function

' Only apps from this GitHub account are loaded, whatever the file says
function ours(address as string) as boolean
    for each start in ["https://raw.githubusercontent.com/EthanBytes007/", "https://github.com/EthanBytes007/", "https://ethanbytes007.github.io/"]
        if left(address, len(start)) = start then return true
    end for
    return false
end function
