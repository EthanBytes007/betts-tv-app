' Things that move on their own: lights, snow, hearts, bats, glowing specks and fireworks.
sub init()
    m.moves = []
end sub

sub build()
    m.top.removeChildrenIndex(m.top.getChildCount(), 0)
    m.moves = []
    m.nth = 0
    for each piece in m.top.pieces
        if piece.type = "wire" then addPicture(m.top, m.top.base + piece.src + ".png", 0, 0, 1920, 54)
        if piece.type = "lights" then lights(piece)
        if piece.type = "fall" then falling(piece)
        if piece.type = "fly" then flying(piece)
        if piece.type = "orbit" then orbit(piece)
        if piece.type = "fireworks" then fireworks(piece)
    end for
    for each move in m.moves
        move.control = "start"
    end for
end sub

' Evenly spread numbers that look like chance and are the same every time
function pick(i as integer, share as float) as float
    n = (i + 1) * share + m.nth * 0.237
    return n - int(n)
end function

function animate(target as object, field as string, kind as string, keys as object, values as object, seconds as float) as object
    move = m.top.createChild("Animation")
    move.duration = seconds
    move.repeat = true
    move.easeFunction = "linear"
    addTrack(move, target, field, kind, keys, values)
    m.moves.push(move)
    return move
end function

sub addTrack(move as object, target as object, field as string, kind as string, keys as object, values as object)
    if target.id = "" then
        m.count = number(m.count) + 1
        target.id = "thing" + int(m.count).toStr()
    end if
    track = move.createChild(kind + "FieldInterpolator")
    track.key = keys
    track.keyValue = values
    track.fieldToInterp = target.id + "." + field
end sub

sub lights(piece as object)
    for i = 0 to piece.src.count() - 1
        lamp = addPicture(m.top, m.top.base + piece.src[i] + ".png", 0, 0, 1920, 54)
        if i mod 2 = 0 then values = [1, 1, 0.25, 0.25, 1] else values = [0.25, 0.25, 1, 1, 0.25]
        animate(lamp, "opacity", "Float", [0, 0.4, 0.5, 0.9, 1], values, 4)
    end for
end sub

sub falling(piece as object)
    m.nth += 1
    for i = 0 to piece.count - 1
        depth = pick(i, 0.43)
        size = piece.size[0] + (piece.size[1] - piece.size[0]) * depth
        speed = piece.speed[0] + (piece.speed[1] - piece.speed[0]) * depth
        if piece.src <> invalid then
            thing = addPicture(m.top, m.top.base + piece.src + ".png", 0, 0, size, size)
        else
            thing = addPicture(m.top, asset("images/circle.png"), 0, 0, size, size, piece.color)
        end if
        thing.opacity = piece.opacity[0] + (piece.opacity[1] - piece.opacity[0]) * depth
        ' Once from top to bottom, starting somewhere on the way
        x = pick(i, 0.618) * 1920
        way = 1080 + 2 * size
        begin = pick(i, 0.755)
        keys = []
        values = []
        for n = 0 to 8
            at = begin + n / 8
            if at >= 1 then exit for
            keys.push((at - begin))
            values.push([x + sin(at * 12.566 + i) * 26, -size + way * at])
        end for
        keys.push(1 - begin - 0.0001)
        values.push([x + sin(12.566 + i) * 26, -size + way])
        for n = 0 to 8
            at = n / 8 * begin
            keys.push(1 - begin + at)
            values.push([x + sin(at * 12.566 + i) * 26, -size + way * at])
        end for
        if speed < 0 then ' hearts rise
            turned = []
            for each spot in values
                turned.push([spot[0], 1080 - spot[1]])
            end for
            values = turned
            speed = -speed
        end if
        move = animate(thing, "translation", "Vector2D", keys, values, way / speed)
        if piece.src <> invalid then
            thing.scaleRotateCenter = [size / 2, size / 2]
            if piece.spin = true then
                addTrack(move, thing, "rotation", "Float", [0, 1], [0, 6.2832 * int(1 + way / speed / 14)])
            else
                addTrack(move, thing, "rotation", "Float", [0, 0.25, 0.5, 0.75, 1], [-0.2, 0.2, -0.2, 0.2, -0.2])
            end if
        end if
    end for
end sub

sub orbit(piece as object)
    m.nth += 1
    turn = piece.tilt * 0.0174533
    for i = 0 to piece.count - 1
        far = pick(i, 0.618)
        size = (piece.size[0] + (piece.size[1] - piece.size[0]) * pick(i, 0.43) ^ 2)
        speck = addPicture(m.top, asset("images/speck.png"), 0, 0, size, size, piece.colors[i mod piece.colors.count()])
        radius = piece.radius[0] + (piece.radius[1] - piece.radius[0]) * far
        begin = pick(i, 0.755) * 6.2832
        keys = []
        values = []
        for n = 0 to 24
            a = begin + n / 24 * 6.2832
            px = radius * cos(a)
            py = radius * piece.flat * sin(a) + 46 * sin(a * 2) + (pick(i, 0.31) - 0.5) * 120
            keys.push(n / 24)
            values.push([piece.at[0] + px * cos(turn) - py * sin(turn) - size / 2, piece.at[1] + px * sin(turn) + py * cos(turn) - size / 2])
        end for
        seconds = piece.seconds[0] + (piece.seconds[1] - piece.seconds[0]) * far
        animate(speck, "translation", "Vector2D", keys, values, seconds)
        animate(speck, "opacity", "Float", [0, 0.5, 1], [piece.opacity[0] * 0.4, piece.opacity[1], piece.opacity[0] * 0.4], 1.6 + pick(i, 0.37) * 3)
    end for
end sub

sub flying(piece as object)
    if m.frames = invalid then
        m.frames = []
        m.frame = 0
        m.beat = m.top.createChild("Timer")
        m.beat.duration = 0.14
        m.beat.repeat = true
        m.beat.observeField("fire", "onBeat")
        m.beat.control = "start"
    end if
    for each flight in piece.flights
        size = flight.scale
        thing = CreateObject("roSGNode", "Group")
        m.top.appendChild(thing)
        wings = []
        ' Pictures face right, so one that goes left is turned around
        back = flight.x[1] < flight.x[0]
        for n = 0 to piece.frames - 1
            wing = addPicture(thing, m.top.base + piece.src + "-" + n.toStr() + ".png", 0, 0, piece.width * size, piece.height * size)
            if back then
                wing.scaleRotateCenter = [piece.width * size / 2, 0]
                wing.scale = [-1, 1]
            end if
            wing.visible = n = 0
            wings.push(wing)
        end for
        m.frames.push(wings)
        keys = [0, flight.at / piece.every]
        first = [-900, -900]
        values = [first, first]
        for n = 0 to 8
            p = n / 8
            rest = 1 - p
            control = 2 * flight.y[1] - (flight.y[0] + flight.y[2]) / 2
            x = (flight.x[0] + (flight.x[1] - flight.x[0]) * p) / 100 * 1920 - piece.width * size / 2
            y = (rest * rest * flight.y[0] + 2 * rest * p * control + p * p * flight.y[2]) / 100 * 1080
            keys.push((flight.at + flight.seconds * p) / piece.every + 0.0001)
            values.push([x, y])
        end for
        keys.push(keys.peek() + 0.0001)
        values.push(first)
        keys.push(1)
        values.push(first)
        animate(thing, "translation", "Vector2D", keys, values, piece.every)
    end for
end sub

sub onBeat()
    m.frame += 1
    for each wings in m.frames
        for n = 0 to wings.count() - 1
            wings[n].visible = (m.frame mod wings.count()) = n
        end for
    end for
end sub

sub fireworks(piece as object)
    m.nth += 1
    spots = [[330, 210, 1.1], [1500, 260, 0.9], [620, 150, 0.7], [1240, 170, 1.2], [1720, 330, 0.7], [180, 340, 0.6]]
    for i = 0 to spots.count() - 1
        size = 420 * spots[i][2]
        glow = addPicture(m.top, asset("images/burst.png"), spots[i][0] - size / 2, spots[i][1] - size / 2, size, size, piece.colors[i mod piece.colors.count()])
        glow.scaleRotateCenter = [size / 2, size / 2]
        glow.opacity = 0
        at = 0.08 + i / spots.count() * 0.8
        move = animate(glow, "opacity", "Float", [0, at, at + 0.01, at + 0.06, at + 0.16, 1], [0, 0, 1, 0.9, 0, 0], 13)
        addTrack(move, glow, "scale", "Vector2D", [0, at, at + 0.04, at + 0.16, 1], [[0.05, 0.05], [0.05, 0.05], [0.8, 0.8], [1.05, 1.05], [1.05, 1.05]])
    end for
end sub
