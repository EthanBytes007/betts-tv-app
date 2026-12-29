' The words on the showcase, such as "New Documentary". The same rules as core/labels.js of betts-tv-theme.
function bannerLabel(item as object, library as string) as string
    rules = { movie: "New {library}", episode: "New {library} Episode", episodes: "{count} New {library} Episodes", libraries: {}, words: { movies: "Movie" } }
    given = m.global.bettsSettings.label
    if type(given) = "roAssociativeArray" then rules.append(given)
    name = oneOf(library.trim(), rules)
    count = 0
    if item.Type = "Series" then count = int(number(item.ChildCount))
    if item.Type = "Movie" then
        words = rules.movie
        if name = "" then name = "Movie"
    else if count > 1 then
        words = rules.episodes
    else
        words = rules.episode
    end if
    counted = ""
    if count > 0 then counted = count.toStr()
    words = words.replace("{library}", name).replace("{count}", counted).trim()
    while instr(1, words, "  ") > 0
        words = words.replace("  ", " ")
    end while
    return words
end function

function findRule(list as dynamic, name as string) as dynamic
    if type(list) <> "roAssociativeArray" then return invalid
    for each key in list
        if lcase(key) = lcase(name) then return list[key]
    end for
    return invalid
end function

' "Kids Movies" to "Kids Movie": only the last word changes
function oneOf(library as string, rules as object) as string
    known = findRule(rules.libraries, library)
    if known <> invalid then return known
    words = library.tokenize(" ")
    if words.count() = 0 then return ""
    parts = []
    for each word in words
        parts.push(word)
    end for
    last = parts.pop()
    changed = findRule(rules.words, last)
    if changed = invalid then
        low = lcase(last)
        changed = last
        if right(low, 3) = "ies" and len(low) > 4 and instr(1, "aeiou", mid(low, len(low) - 3, 1)) = 0 then
            changed = left(last, len(last) - 3) + "y"
        else if right(low, 1) = "s" and right(low, 2) <> "ss" and len(low) > 3 then
            changed = left(last, len(last) - 1)
        end if
    end if
    parts.push(changed)
    return parts.join(" ")
end function
