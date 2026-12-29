#!/bin/bash
# The app as one normal package, because the simulator can't run background work inside a library
R=$(cd "$(dirname "$0")/.." && pwd); T=$R/test; S=$T/merged; mkdir -p $S; find $S -type f -delete
cp -r $R/starter/. $S/; cp -r $R/app/components $R/app/images $R/app/fonts $R/app/data $S/
python3 - $S <<'P'
import sys,glob
S=sys.argv[1]
for f in glob.glob(S+'/components/*'):
    s=open(f).read(); n=s.replace('BettsTV:','')
    if f.endswith('/Starter.brs'): n=n.replace('    m.library.uri = answer.app','    m.library = { loadStatus: "ready" }\n    onLibrary()')
    if n!=s: open(f,'w').write(n)
P
cd $S; test -f $T/www/merged.zip && unlink $T/www/merged.zip; find . -type f | sed 's|^\./||' | zip -q -X $T/www/merged.zip -@
