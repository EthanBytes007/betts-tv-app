#!/bin/bash
# Does YouTube play anything at all on this machine? The same page in Chrome, as an ordinary site and as the app.
mkdir -p yc && cd yc && npm init -y >/dev/null && npm i puppeteer-core >/dev/null 2>&1
cat > t.js <<'X'
const P = require('puppeteer-core');
const page = (id, o) => `<!DOCTYPE html><body style="margin:0;background:#000"><div id="p"></div><script>window.L=[];var p;
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:960,height:540,videoId:'${id}',playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,disablekb:1,origin:'${o}'},events:{onReady(){L.push('ready');p.playVideo()},onStateChange(e){L.push('state '+e.data)},onError(e){L.push('error '+e.data)}}})}
</script><script src="https://www.youtube.com/iframe_api"></script></body>`;
(async () => {
  const b = await P.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox', '--autoplay-policy=no-user-gesture-required'] });
  for (const o of ['https://example.com', 'https://tv.betts.app']) for (const id of ['aqz-KE-bpKQ', 'jNQXAC9IVRw', 'M7lc1UVf-VE']) {
    const t = await b.newPage(); await t.setRequestInterception(true);
    t.on('request', r => r.url() === o + '/' ? r.respond({ contentType: 'text/html', body: page(id, o) }) : r.continue());
    await t.goto(o + '/'); await new Promise(r => setTimeout(r, 12000));
    const f = t.frames().find(f => f.url().includes('/embed/'));
    console.log('STEP', o, id, JSON.stringify(await t.evaluate('L')), f ? (await f.evaluate('document.body.innerText')).replace(/\s+/g, ' ').slice(0, 200) : 'no frame');
    await t.close();
  }
  await b.close();
})().catch(e => console.log('STEP failed', e.message));
X
node t.js
