' Finds out which look today has. Dates, greetings and wording come from betts-tv-theme, as for the
' website and the Android app. The pictures come from live/looks. Without internet, or when a file has a
' mistake in it, the copies inside the app are used.
sub init()
    m.top.functionName = "work"
end sub

sub work()
    base = findAssets()
    store = CreateObject("roRegistrySection", "betts")
    branch = "main"
    if store.read("channel") = "beta" then branch = "beta"
    theme = "https://raw.githubusercontent.com/EthanBytes007/betts-tv-theme/" + branch + "/"
    looksAt = "https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/live/looks/"

    port = CreateObject("roMessagePort")
    asked = { seasons: theme + "seasons.json", settings: theme + "settings.json", looks: looksAt + "looks.json" }
    requests = {}
    found = {}
    for each name in asked
        request = askFor(asked[name], port)
        if request.asyncGetToString() then requests[request.getIdentity().toStr()] = { name: name, request: request }
    end for
    clock = CreateObject("roTimespan")
    while found.count() < 3 and clock.totalMilliseconds() < 4000
        event = wait(250, port)
        if type(event) = "roUrlEvent" then
            entry = requests[event.getSourceIdentity().toStr()]
            if entry <> invalid then
                found[entry.name] = {}
                if event.getResponseCode() = 200 then
                    data = parseJson(event.getString())
                    if type(data) = "roAssociativeArray" then found[entry.name] = data
                end if
            end if
        end if
    end while
    for each name in asked
        if found[name] = invalid or found[name].count() = 0 then
            data = parseJson(readAsciiFile(base + "data/" + name + ".json"))
            if type(data) = "roAssociativeArray" then found[name] = data else found[name] = {}
        end if
    end for

    looks = found.looks
    seasons = found.seasons.seasons
    if type(seasons) <> "roArray" then seasons = []
    id = store.read("look")
    if id = "" or looks[id] = invalid then id = seasonOn(seasons, looks)
    current = looks[id]
    if current = invalid then
        id = "everyday"
        current = { id: "everyday", name: "Orbit", colors: { accent: "#ffffff", "on-accent": "#0b0b0e", lamp: "#ff8a00", bg: "#0b0b0e", "bg-glow": "#26262e", surface: "#1b1b20", blank: "#3c3c44" }, greeting: "", countdown: false, top: [], home: [], signin: [] }
    end if
    for each season in seasons
        if season.id = id and season.greeting <> invalid then current.greeting = season.greeting
    end for
    current.folder = looksAt + id + "/"
    names = [{ id: "", name: "By the calendar" }]
    if looks.everyday <> invalid then names.push({ id: "everyday", name: looks.everyday.name })
    for each season in seasons
        if looks[season.id] <> invalid then names.push({ id: season.id, name: looks[season.id].name })
    end for

    ' The film of the startup animation is kept, so it starts at once next time
    kept = "cachefs:/betts-" + id + "-" + appVersion() + ".mp4"
    film = current.folder + "intro.mp4"
    files = CreateObject("roFileSystem")
    have = files.exists(kept)
    if have then film = kept
    m.top.result = { base: base, look: current, looks: names, settings: found.settings, film: film }
    if not have then
        port = CreateObject("roMessagePort") ' late answers from above must not be taken for the film
        request = askFor(current.folder + "intro.mp4", port)
        temporary = "tmp:/intro.mp4"
        if request.asyncGetToFile(temporary) then
            event = wait(90000, port)
            if type(event) = "roUrlEvent" and event.getResponseCode() = 200 then files.copyFile(temporary, kept)
            files.delete(temporary)
        end if
    end if
end sub

function askFor(address as string, port as object) as object
    request = CreateObject("roUrlTransfer")
    request.setCertificatesFile("common:/certs/ca-bundle.crt")
    request.initClientCertificates()
    request.setMessagePort(port)
    request.setUrl(address)
    return request
end function

' Where the app's own files are. If a Roku knows neither name, they come from GitHub.
function findAssets() as string
    files = CreateObject("roFileSystem")
    for each base in ["libpkg:/", "pkg:/"]
        if files.exists(base + "images/i-menu.png") then return base
    end for
    return "https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/app/"
end function

' ---------- The calendar, the same rules as the website ----------

function seasonOn(seasons as object, looks as object) as string
    now = CreateObject("roDateTime")
    now.toLocalTime()
    today = { year: now.getYear(), month: now.getMonth(), day: now.getDayOfMonth() }
    for each season in seasons
        if season.on = true and looks[season.id] <> invalid and showsOn(season, today) then return season.id
    end for
    return "everyday"
end function

function showsOn(season as object, today as object) as boolean
    if season.around <> invalid then
        if season.around.day = "easter" then
            holiday = easter(today.year)
        else if season.around.day = "thanksgiving" then
            holiday = thanksgiving(today.year)
        else
            holiday = invalid
        end if
        if holiday <> invalid then
            days = dayNumber(today.year, today.month, today.day) - dayNumber(today.year, holiday[0], holiday[1])
            return days >= season.around.from and days <= season.around.to
        end if
    end if
    if season.from = invalid or season.to = invalid then return false
    ' An end date of its own for apps that know what to say after January 1
    last = season.to
    if season["website-to"] <> invalid then last = season["website-to"]
    day = today.month * 100 + today.day
    a = season.from[0] * 100 + season.from[1]
    b = last[0] * 100 + last[1]
    if a <= b then return day >= a and day <= b
    return day >= a or day <= b ' the second half crosses New Year
end function

function dayNumber(year as integer, month as integer, day as integer) as integer
    y = year
    n = month
    if n <= 2 then
        y = y - 1
        n = n + 12
    end if
    return 365 * y + y \ 4 - y \ 100 + y \ 400 + (153 * (n - 3) + 2) \ 5 + day
end function

' The first Sunday after the first full moon of spring
function easter(year as integer) as object
    a = year mod 19
    b = year \ 100
    c = year mod 100
    d = (19 * a + b - b \ 4 - (b - (b + 8) \ 25 + 1) \ 3 + 15) mod 30
    e = (32 + 2 * (b mod 4) + 2 * (c \ 4) - d - c mod 4) mod 7
    f = d + e - 7 * ((a + 11 * d + 22 * e) \ 451) + 114
    return [f \ 31, f mod 31 + 1]
end function

' The fourth Thursday of November. Day 0 of dayNumber is a Wednesday.
function thanksgiving(year as integer) as object
    first = (dayNumber(year, 11, 1) + 2) mod 7 ' 0 is Sunday
    return [11, 22 + (11 - first) mod 7]
end function
