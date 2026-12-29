' Betts.TV starter. It is put on the Roku once and then never has to change: each time it opens,
' it gets the newest Betts.TV app from GitHub and hands over to it. See components/Starter.brs.
sub Main(args as dynamic)
    screen = CreateObject("roSGScreen")
    port = CreateObject("roMessagePort")
    screen.setMessagePort(port)
    scene = screen.CreateScene("Starter")
    screen.show()
    scene.observeField("leave", port)
    if type(args) = "roAssociativeArray" then scene.launch = args

    ' Voice commands and links from the Roku app. Only this thread can receive them.
    remote = CreateObject("roInput")
    remote.setMessagePort(port)

    while true
        event = wait(0, port)
        if type(event) = "roSGScreenEvent" then
            if event.isScreenClosed() then return
        else if type(event) = "roSGNodeEvent" then
            if event.getField() = "leave" then return
        else if type(event) = "roInputEvent" then
            if event.isInput() then
                info = event.getInfo()
                scene.remote = info
                if info <> invalid and info.id <> invalid then remote.eventResponse({ id: info.id, status: "success" })
            end if
        end if
    end while
end sub
