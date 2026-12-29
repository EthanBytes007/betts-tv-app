comp () 
{ 
    { 
        echo '<?xml version="1.0" encoding="utf-8"?>';
        echo "<component name=\"$1\" extends=\"$2\">";
        echo '    <interface>';
        printf '%s\n' "$3" | sed 's/^/        /';
        echo '    </interface>';
        echo "    <script type=\"text/brightscript\" uri=\"$1.brs\" />";
        echo '    <script type="text/brightscript" uri="Shared.brs" />';
        [ -n "$5" ] && echo "    <script type=\"text/brightscript\" uri=\"$5.brs\" />";
        if [ -n "$4" ]; then
            echo '    <children>';
            printf '%s\n' "$4" | sed 's/^/        /';
            echo '    </children>';
        fi;
        echo '</component>'
    } > $C/$1.xml
}
