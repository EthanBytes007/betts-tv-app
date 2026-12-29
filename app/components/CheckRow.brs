sub onState()
    colors = { waiting: "#55555f", good: "#35c46f", bad: "#ff4d62" }
    m.top.findNode("light").color = colors[m.top.state]
end sub
