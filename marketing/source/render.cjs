// Renders the listing artwork in marketing/images/ from real in-game captures (marketing/images/screenshots/), the
// mod's own stencil lettering and the bundled OFL fonts. Usage (from the repository root):
//
//     node marketing/source/render.cjs [name...]
//
// Uses the `playwright` package with Chromium when it is installed (NODE_PATH="$(npm root -g)" if installed
// globally). Without it, falls back to a headless Edge or Chrome started from the command line, which needs
// nothing installed beyond the browser itself.
const path = require('path');
const fs = require('fs');
const { pathToFileURL } = require('url');
const { spawnSync } = require('child_process');

// The release and what it runs on (also in the platform line of curseforge/description.md).
const RELEASE = { version: '0.1.1', minecraft: '1.21.1', loader: 'NeoForge' };

// The palette of the game itself: night and steel behind everything, amber lamps, rust, signal red, infection green.
const C = {
  night: '#0b0e11', steel: '#1d262c', paper: '#ece6d8', haze: '#a9b4ba',
  amber: '#f0a13a', rust: '#c4622f', red: '#e0503c', green: '#8fdc6a', ice: '#a9d3ea', dawn: '#ffc98a',
};

const root = path.resolve(__dirname, '..', '..');
const out = path.join(root, 'marketing', 'images');
const shots = path.join(out, 'screenshots');
const fonts = path.join(__dirname, 'fonts');
const url = (file) => pathToFileURL(file).href;
const shot = (name) => url(path.join(shots, name));

// The rule under the chapter titles in the game: two rails and their sleepers.
const rail = (color, width, style = '') => `<svg width="${width}" height="16" style="display:block;${style}">
  <g fill="${color}">${Array.from({ length: Math.floor(width / 12) }, (_, i) => `<rect x="${i * 12 + 3}" y="0" width="5" height="16" opacity=".75"/>`).join('')}
  <rect x="0" y="3" width="${width}" height="3"/><rect x="0" y="10" width="${width}" height="3"/></g></svg>`;

const css = `
@font-face { font-family: Stencil; src: url('${url(path.join(fonts, 'last_stencil.ttf'))}'); }
@font-face { font-family: Body; font-weight: 500; src: url('${url(path.join(fonts, 'barlow-500.woff2'))}'); }
@font-face { font-family: Body; font-weight: 700; src: url('${url(path.join(fonts, 'barlow-700.woff2'))}'); }
@font-face { font-family: Body; font-weight: 800; src: url('${url(path.join(fonts, 'barlow-800.woff2'))}'); }
@font-face { font-family: Cond; font-weight: 700; src: url('${url(path.join(fonts, 'barlow-condensed-700.woff2'))}'); }
* { box-sizing: border-box; }
html, body { margin: 0; overflow: hidden; background: ${C.night}; color: ${C.paper}; font-family: Body, sans-serif; font-weight: 700; }
.stage { position: relative; overflow: hidden; background: linear-gradient(172deg, ${C.steel} 0%, ${C.night} 70%); }
.display { font-family: Stencil, sans-serif; font-weight: 400; letter-spacing: .02em; text-transform: uppercase; }
.title { color: ${C.paper}; }
.shadow { filter: drop-shadow(0 4px 0 rgba(0,0,0,.75)) drop-shadow(0 0 26px rgba(0,0,0,.6)); }
.kicker { font-family: Cond, sans-serif; color: ${C.amber}; letter-spacing: .24em; font-size: 24px; text-transform: uppercase; }
.backdrop { position: absolute; inset: -40px; background-size: cover; background-position: center;
            filter: blur(14px) brightness(.3) saturate(.9); }
.shade { position: absolute; inset: 0; background: linear-gradient(90deg, rgba(11,14,17,.86) 0%, rgba(11,14,17,.6) 40%, rgba(11,14,17,.25) 100%); }
/* The hazard stripes of the train's buffer beam. */
.hazard { position: absolute; left: 0; right: 0; height: 12px;
          background: repeating-linear-gradient(-45deg, ${C.amber} 0 16px, #15181a 16px 32px); opacity: .85; }
.frame { position: relative; overflow: hidden; background: #000; border-radius: 4px; border: 3px solid ${C.paper};
         box-shadow: 0 0 0 3px rgba(0,0,0,.85), 0 24px 56px rgba(0,0,0,.65); }
.frame img.fill { display: block; width: 100%; height: 100%; object-fit: cover; }
.label { position: absolute; display: inline-flex; align-items: center; gap: 9px; padding: 6px 14px 5px; border-radius: 3px;
         font-family: Cond, sans-serif; font-size: 18px; letter-spacing: .1em; text-transform: uppercase; color: #14181b;
         background: ${C.paper}; box-shadow: 0 6px 18px rgba(0,0,0,.5); white-space: nowrap; }
.dot { display: inline-block; width: 12px; height: 12px; border-radius: 50%; }
ul.points { list-style: none; padding: 0; margin: 0; }
ul.points li { position: relative; padding-left: 34px; margin: 0 0 15px; font-size: 25px; line-height: 1.3; color: #d9dcd9; font-weight: 500; }
ul.points li::before { content: ''; position: absolute; left: 2px; top: 9px; width: 16px; height: 16px; background: var(--accent, ${C.amber});
                       clip-path: polygon(0 0, 100% 50%, 0 100%); }
b.hi { color: #fff; font-weight: 800; }
code { font-family: 'Cascadia Mono', Consolas, 'DejaVu Sans Mono', monospace; font-size: .84em; color: #fff;
       background: rgba(255,255,255,.12); border-radius: 4px; padding: 1px 7px 2px; white-space: nowrap; }
.stats { display: flex; border-radius: 4px; overflow: hidden; background: rgba(11,14,17,.92);
         border: 2px solid rgba(236,230,216,.28); box-shadow: 0 18px 50px rgba(0,0,0,.5); }
.stats > div { flex: 1; padding: 12px 20px 10px; border-left: 2px solid rgba(236,230,216,.16); }
.stats > div:first-child { border-left: 0; }
.stats .t { font-family: Cond, sans-serif; font-size: 16px; letter-spacing: .16em; color: ${C.haze}; text-transform: uppercase; }
.stats .v { font-family: Body, sans-serif; font-weight: 800; font-size: 30px; color: ${C.paper}; margin-top: 2px; white-space: nowrap; }
.pill { display: inline-block; border-radius: 3px; padding: 6px 18px 5px; margin-right: 10px; font-family: Cond, sans-serif;
        font-size: 23px; letter-spacing: .08em; color: #14181b; background: ${C.amber}; }
`;

const page = (width, height, body, transparent = false) => ({
  width, height, transparent,
  html: `<!doctype html><html><head><meta charset="utf-8"><style>${css}
body { width: ${width}px; height: ${height}px; } .stage { width: ${width}px; height: ${height}px; }
${transparent ? 'html, body, .stage { background: transparent; }' : ''}</style></head>
<body><div class="stage">${body}</div></body></html>`,
});

// A capture in a frame of the given size; `pos` is the CSS object-position. `zoom` enlarges it about that point (a crop).
const framed = (file, w, h, pos = 'center', style = '', zoom = 1) =>
  `<div class="frame" style="width:${w}px;height:${h}px;${style}"><img class="fill" src="${shot(file)}" style="object-position:${pos}${zoom !== 1 ? `;transform:scale(${zoom});transform-origin:${pos}` : ''}"></div>`;
const label = (text, color, pos) => `<span class="label" style="${pos}"><span class="dot" style="background:${color}"></span>${text}</span>`;
const stats = (items) => `<div class="stats">${items.map(([t, v, flex]) =>
  `<div${flex ? ` style="flex:${flex}"` : ''}><div class="t">${t}</div><div class="v">${v}</div></div>`).join('')}</div>`;
// Captures in rows of `cols`, each with a label.
const grid = (items, w = 462, h = 260, cols = 2, size = 18) => `<div style="display:grid;grid-template-columns:repeat(${cols}, ${w}px);gap:16px">
  ${items.map(([file, text, color, pos, zoom]) => `<div style="position:relative">${framed(file, w, h, pos || 'center', `border-color:${color}`, zoom || 1)}
    ${label(text, color, `left:12px;top:12px;font-size:${size}px`)}</div>`).join('')}</div>`;

// A feature card: copy on the left, artwork on the right.
const card = ({ kicker, title, points, art, width = 1600, height = 900, artWidth = 940, backdrop, color = C.amber }) => page(width, height, `
  <div class="backdrop" style="background-image:url('${shot(backdrop)}')"></div><div class="shade"></div>
  <div class="hazard" style="top:0"></div><div class="hazard" style="bottom:0"></div>
  <div style="position:absolute;left:74px;top:0;bottom:0;width:${width - artWidth - 146}px;display:flex;flex-direction:column;justify-content:center;--accent:${color}">
    <div class="kicker" style="color:${color}">${kicker}</div>
    <div class="display title shadow" style="font-size:62px;line-height:1.08;margin:12px 0 18px">${title}</div>
    ${rail(color, 360, 'margin-bottom:30px')}
    <ul class="points">${points.map((point) => `<li>${point.replace(/ ([^\s<>"=]+(?:<\/\w+>)?)$/, '&nbsp;$1')}</li>`).join('')}</ul>
  </div>
  <div style="position:absolute;right:62px;top:50%;transform:translateY(-50%);width:${artWidth}px">${art}</div>`);

const fade = (from, to) => `-webkit-mask-image:linear-gradient(90deg,${from},${to});mask-image:linear-gradient(90deg,${from},${to})`;

// Headers sit on light and dark pages alike, so the lettering is on a dark plate of its own.
const header = (title, color = C.amber) => page(1400, 120, `
  <div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;gap:22px">
    ${rail(color, 264, fade('transparent', '#000'))}
    <div style="position:relative;background:${C.night};border:3px solid ${color};border-radius:4px;padding:14px 34px 12px">
      <div class="display title" style="font-size:46px;line-height:1.1;white-space:nowrap">${title}</div></div>
    ${rail(color, 264, fade('#000', 'transparent'))}
  </div>`, true);

const divider = () => page(1400, 44, `
  <div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;gap:18px">
    ${rail(C.amber, 480, fade('transparent', '#000'))}
    ${[C.red, C.amber, C.green].map((c) => `<span class="dot" style="width:18px;height:18px;border:3px solid ${C.night};background:${c};outline:2px solid ${c}"></span>`).join('')}
    ${rail(C.amber, 480, fade('#000', 'transparent'))}
  </div>`, true);

// The front of the locomotive at night, three lamps lit.
const iconArt = `
<svg viewBox="0 0 512 512" width="512" height="512" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <clipPath id="tile"><rect width="512" height="512" rx="84"/></clipPath>
    <linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0d1216"/><stop offset=".62" stop-color="#2b3c44"/><stop offset="1" stop-color="#14191c"/></linearGradient>
    <radialGradient id="lamp"><stop offset="0" stop-color="#fff"/><stop offset=".28" stop-color="#ffe9bd"/><stop offset=".55" stop-color="#f0a13a" stop-opacity=".45"/><stop offset="1" stop-color="#f0a13a" stop-opacity="0"/></radialGradient>
    <linearGradient id="beam" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffe3ac" stop-opacity=".55"/><stop offset="1" stop-color="#ffe3ac" stop-opacity="0"/></linearGradient>
    <pattern id="haz" width="44" height="44" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="44" height="44" fill="#15181a"/><rect width="22" height="44" fill="#f0a13a"/></pattern>
  </defs>
  <g clip-path="url(#tile)">
    <rect width="512" height="512" fill="url(#sky)"/>
    <g fill="#10171a"><path d="M0 330 V120 h34 v-40 h26 v60 h30 v190 Z"/><path d="M512 330 V96 h-40 v52 h-26 v-30 h-28 v212 Z"/></g>
    <rect y="326" width="512" height="186" fill="#14181a"/>
    <g fill="#3b2c22"><rect x="150" y="404" width="212" height="13"/><rect x="128" y="432" width="256" height="16"/><rect x="100" y="466" width="312" height="20"/></g>
    <path d="M196 392 L128 512 H146 L206 392 Z M316 392 L384 512 H366 L306 392 Z" fill="#9aa4a8"/>
    <rect x="112" y="92" width="288" height="272" rx="10" fill="#37474a"/>
    <rect x="112" y="92" width="288" height="42" rx="10" fill="#232c2f"/>
    <g fill="#8a4526"><rect x="112" y="250" width="32" height="50"/><rect x="368" y="150" width="32" height="38"/><rect x="224" y="268" width="26" height="20"/><rect x="348" y="286" width="30" height="16"/></g>
    <rect x="138" y="148" width="110" height="82" rx="4" fill="#0c1114"/><rect x="264" y="148" width="110" height="82" rx="4" fill="#0c1114"/>
    <path d="M150 230 L196 148 H222 L176 230 Z M280 230 L326 148 H342 L296 230 Z" fill="#f0a13a" opacity=".3"/>
    <g fill="#1a2124"><rect x="206" y="256" width="100" height="8"/><rect x="206" y="272" width="100" height="8"/><rect x="206" y="288" width="100" height="8"/></g>
    <rect x="96" y="326" width="320" height="50" rx="5" fill="url(#haz)" stroke="#0b0e11" stroke-width="6"/>
    <path d="M160 290 L10 512 H250 Z M352 290 L262 512 H502 Z" fill="url(#beam)"/>
    <circle cx="256" cy="112" r="66" fill="url(#lamp)"/><circle cx="160" cy="288" r="82" fill="url(#lamp)"/><circle cx="352" cy="288" r="82" fill="url(#lamp)"/>
  </g>
  <rect x="7" y="7" width="498" height="498" rx="78" fill="none" stroke="#f0a13a" stroke-width="8"/>
</svg>`;

const assets = {
  banner: () => page(1800, 600, `
    <img src="${shot('forest.jpg')}" style="position:absolute;right:-60px;top:-130px;width:1420px;filter:brightness(1.25);-webkit-mask-image:linear-gradient(90deg,transparent 0%,#000 36%);mask-image:linear-gradient(90deg,transparent 0%,#000 36%)">
    <div style="position:absolute;inset:0;background:linear-gradient(90deg,rgba(11,14,17,.97) 0%,rgba(11,14,17,.9) 30%,rgba(11,14,17,.2) 60%,rgba(11,14,17,0) 80%)"></div>
    <div class="hazard" style="top:0"></div><div class="hazard" style="bottom:0"></div>
    <div style="position:absolute;left:84px;top:84px;width:1100px">
      <div class="kicker">A co-op adventure in eight chapters</div>
      <div class="display title shadow" style="font-size:112px;line-height:1.02;margin:12px 0 18px;white-space:nowrap">The Last Train</div>
      ${rail(C.amber, 756, 'margin-bottom:26px')}
      <div style="font-size:32px;color:${C.paper};line-height:1.32;font-weight:800">Get it running. Keep it running.<br>Something is following the line.</div>
      <div style="margin-top:30px"><span class="pill">${RELEASE.loader}</span>
        <span style="font-family:Cond,sans-serif;font-size:24px;color:${C.haze};margin-left:6px;letter-spacing:.05em">Minecraft ${RELEASE.minecraft} · 1 to 5 players · version ${RELEASE.version}</span></div>
    </div>`),

  icon: () => page(512, 512, iconArt, true),

  'card-train': () => card({
    kicker: 'The train', title: 'You walk on it<br>while it moves', color: C.amber, backdrop: 'checkpoint.jpg',
    points: ['Four carriages on a <b class="hi">7.7 km line</b>: stand, fight and climb on the roof at full speed',
      '<b class="hi">Drive it by hand</b>: ignition, throttle, brake, boost',
      'Fuel, heat, battery and damage all count: leaks, blown fuses, a boiling engine',
      'Repair it with a wrench, a fuse or coolant <b class="hi">while it rolls</b>',
      '<b class="hi">11 upgrades</b> you can see on the outside'],
    art: `<div style="position:relative">${framed('cab.jpg', 940, 480, 'center 60%', `border-color:${C.amber}`)}${label('The driver&rsquo;s desk', C.amber, 'left:16px;top:16px')}</div>
      <div style="height:16px"></div>${grid([['workshop.jpg', 'Workshop', C.ice], ['living.jpg', 'Living car', C.dawn], ['defence.jpg', 'Defence car', C.red]], 302, 170, 3, 15)}
      <div style="margin-top:16px">${stats([['Carriages', '4'], ['Upgrades', '11'], ['The line', '7.7 km']])}</div>` }),

  'card-story': () => card({
    kicker: 'The story', title: 'Eight chapters,<br>one line', color: C.dawn, backdrop: 'city_line.jpg',
    points: ['From an abandoned depot to <b class="hi">the last station by the sea</b>',
      'Most stops need several jobs at once: <b class="hi">split up or stay close</b>',
      'A decision in every chapter',
      'Voices on the radio, with <b class="hi">subtitles</b>',
      'Checkpoints save by themselves; if the whole crew goes down, you go back to the last one'],
    art: `${grid([['city.jpg', 'II  The dead city', C.rust], ['refinery.jpg', 'V  The dead valley', C.red],
      ['sunrise.jpg', 'VII  Sunrise', C.dawn], ['snow_pass.jpg', 'VIII  The pass', C.ice]])}
      <div style="margin-top:20px">${stats([['Chapters', '8'], ['Players', '1 to 5'], ['Plan for', 'About an hour', 1.5]])}</div>` }),

  'card-enemies': () => card({
    kicker: 'The infected', title: 'They hear<br>the engine', color: C.green, backdrop: 'infected.jpg',
    points: ['<b class="hi">Infected, runners and crawlers</b> chase the train, leap aboard and come through the doors',
      'The <b class="hi">Stalker</b> waits between the trees and hates light',
      'The <b class="hi">Brute</b> wears armour plates that you have to break',
      'The <b class="hi">Colossus</b> hunts the train itself',
      'A director paces the attacks and gives you <b class="hi">time to breathe</b>'],
    art: `<div style="position:relative">${framed('colossus.jpg', 940, 480, 'center 60%', `border-color:${C.green}`)}${label('The Colossus', C.green, 'left:16px;top:16px')}</div>
      <div style="height:16px"></div>${grid([['brute.jpg', 'The Brute', C.red, '40% 74%', 1.7], ['stalker.jpg', 'The Stalker', C.ice, '64% 62%', 1.7], ['infected.jpg', 'Infected', C.green, '45% 88%', 1.8]], 302, 190, 3, 15)}` }),

  'card-crew': () => card({
    kicker: 'Your crew', title: 'Somebody has<br>to drive', color: C.red, backdrop: 'hud_bridge.jpg',
    points: ['One at the throttle, one with the wrench, <b class="hi">the others at the doors</b>',
      'Pistol, shotgun, rifle and <b class="hi">a gun on the roof</b>',
      'Somebody is down? Go there and <b class="hi">pull them up</b>',
      'The adventure is tuned for four and adjusts for a fifth',
      '<b class="hi">Simple Voice Chat</b> is supported, with a radio filter for group channels'],
    art: `<div style="position:relative">${framed('hud_bridge.jpg', 940, 494, 'center', `border-color:${C.red}`)}${label('The interface while driving', C.red, 'left:16px;bottom:-14px')}</div>
      <div style="margin-top:34px">${stats([['Tuned for', '4 players'], ['Scales to', '5 players'], ['Firearms', '3 and a turret', 1.3]])}</div>` }),

  'card-camera': () => card({
    kicker: 'For recordings', title: 'A camera seat<br>on board', color: C.ice, backdrop: 'frozen_lake.jpg',
    points: ['<code>/lasttrain cinematic on</code> turns an operator into a camera that creatures ignore',
      '<b class="hi">18 prepared places</b> along the line',
      'Keyframe paths, and a camera that <b class="hi">travels with the train</b>',
      'Slow motion and pictures without interface, <b class="hi">up to 8K</b>',
      'Repeat any chapter or checkpoint for another take'],
    art: `${grid([['haven.jpg', 'Haven Point', C.dawn], ['colossus_train.jpg', 'The canyon', C.green],
      ['overlook.jpg', 'Summit Relay', C.amber], ['frozen_lake.jpg', 'The frozen lake', C.ice]])}
      <div style="margin-top:20px">${stats([['Camera places', '18'], ['Pictures', 'Up to 8K'], ['Slow motion', 'Down to 5 %', 1.2]])}</div>` }),
};

const HEADERS = {
  'header-train': ['The train', C.amber], 'header-story': ['The story', C.dawn], 'header-enemies': ['The infected', C.green],
  'header-crew': ['Your crew', C.red], 'header-camera': ['Recording', C.ice], 'header-start': ['Getting started', C.amber],
  'header-config': ['Settings', C.haze], 'header-faq': ['FAQ', C.haze], 'header-gallery': ['Gallery', C.haze],
};
for (const [name, [title, color]] of Object.entries(HEADERS)) {
  assets[name] = () => header(title, color);
}
assets.divider = divider;

const isTransparent = (name) => name.startsWith('header') || name === 'divider' || name === 'icon';

// ---- two ways to turn a page into a PNG -----------------------------------------------------------------------

async function withPlaywright(names) {
  let chromium;
  try {
    ({ chromium } = require('playwright'));
  } catch (e) {
    return false;
  }
  let browser;
  try {
    browser = await chromium.launch();
  } catch (e) {
    return false;
  }
  const context = await browser.newContext({ deviceScaleFactor: 1 });
  for (const name of names) {
    const { html, width, height } = assets[name]();
    const file = path.join(__dirname, `.render-${name}.html`);
    fs.writeFileSync(file, html);
    const p = await context.newPage();
    await p.setViewportSize({ width, height });
    await p.goto(url(file));
    await p.evaluate(() => document.fonts.ready);
    await p.waitForTimeout(250);
    await p.screenshot({ path: path.join(out, `${name}.png`), omitBackground: isTransparent(name) });
    await p.close();
    fs.unlinkSync(file);
    console.log('rendered', name);
  }
  await browser.close();
  return true;
}

function findBrowser() {
  const candidates = [process.env.BROWSER,
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
    'C:/Program Files/Google/Chrome/Application/chrome.exe', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/chromium-browser', '/usr/bin/microsoft-edge'];
  return candidates.find((c) => c && fs.existsSync(c));
}

function withCommandLine(names) {
  const browser = findBrowser();
  if (!browser) {
    throw new Error('No Playwright and no Edge/Chrome found. Install Playwright, or set BROWSER to a Chromium-based browser.');
  }
  const profile = fs.mkdtempSync(path.join(require('os').tmpdir(), 'lt-render-'));
  for (const name of names) {
    const { html, width, height } = assets[name]();
    const file = path.join(__dirname, `.render-${name}.html`);
    fs.writeFileSync(file, html);
    const target = path.join(out, `${name}.png`);
    const result = spawnSync(browser, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
      `--default-background-color=${isTransparent(name) ? '00000000' : 'ff0b0e11'}`, `--window-size=${width},${height}`,
      '--virtual-time-budget=5000', `--user-data-dir=${profile}`, `--screenshot=${target}`, url(file)], { stdio: 'pipe' });
    fs.unlinkSync(file);
    if (result.status !== 0 || !fs.existsSync(target)) {
      throw new Error(`${name}: the browser did not write ${target}\n${result.stderr}`);
    }
    console.log('rendered', name);
  }
  fs.rmSync(profile, { recursive: true, force: true });
}

(async () => {
  const wanted = process.argv.slice(2);
  const names = (wanted.length ? wanted : Object.keys(assets)).filter((name) => {
    if (!assets[name]) {
      console.error('unknown asset', name);
    }
    return assets[name];
  });
  fs.mkdirSync(out, { recursive: true });
  if (!(await withPlaywright(names))) {
    withCommandLine(names);
  }
})();
