// The download buttons fetch the newest APK directly. Without this they open the release page.
fetch("https://api.github.com/repos/osamabinjannat/zuno/releases/latest")
  .then(r => r.ok ? r.json() : Promise.reject())
  .then(rel => {
    const apk = (rel.assets || []).find(a => a.name.endsWith(".apk"));
    if (!apk) return;
    const text = `Free, version ${rel.tag_name.replace(/^v/, "")}, ${(apk.size / 1048576).toFixed(1)} MB, for Android 8 and newer`;
    document.querySelectorAll(".apk-link").forEach(a => a.href = apk.browser_download_url);
    document.querySelectorAll(".apk-meta").forEach(e => e.textContent = text);
  })
  .catch(() => {});

const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
if (calm) { const demo = document.getElementById("demo"); demo.autoplay = false; demo.pause(); demo.controls = true; }

/* Zuno. zuno-turn.webp holds 14 pictures in a row: 0 looks to the right of the page, 3 at you, 6 to the left, 7-13 are the same with
   his eyes shut. zuno-spin.webp is one full turn in 12. Made by docs/mascot3d. */
(() => {
  const stage = document.getElementById("stage"), button = document.getElementById("zuno"), says = document.getElementById("says");
  const g = stage.getContext("2d"), S = stage.width;
  const wait = ms => new Promise(r => setTimeout(r, ms));
  const load = src => { const i = new Image(); i.src = src; return i.decode().then(() => i); };
  const draw = (sheet, n) => { const h = sheet.naturalHeight; g.clearRect(0, 0, S, S); g.drawImage(sheet, n * h, 0, h, h, 0, 0, S, S); };
  let turn, spin, at = 3, goal = 3, busy = false, taps = 0, quiet;

  const say = (text, back = true) => {
    says.textContent = text;
    clearTimeout(quiet);
    if (back) quiet = setTimeout(() => says.textContent = "Tap me!", 5000);
  };

  load("assets/zuno-turn.webp").then(async sheet => {
    turn = sheet; draw(turn, at); stage.classList.add("on");
    if (calm) return;
    load("assets/zuno-spin.webp").then(s => spin = s).catch(() => {});
    (async () => { for (;;) { if (!busy && at !== goal) { at += Math.sign(goal - at); draw(turn, at); } await wait(38); } })();
    for (;;) {
      await wait(1800 + Math.random() * 2800);
      if (busy || at !== goal) continue;
      draw(turn, at + 7); await wait(120); if (!busy) draw(turn, at);
    }
  }).catch(() => {});

  // He looks at the pointer.
  addEventListener("pointermove", e => {
    if (e.pointerType === "touch") return;
    const r = stage.getBoundingClientRect(), d = (e.clientX - r.left - r.width / 2) / (innerWidth * .32);
    goal = Math.max(0, Math.min(6, Math.round(3 - 3 * d)));
  }, { passive: true });

  button.addEventListener("click", async () => {
    say(["Wheee!", "Again!", "I could do this all day.", "Got a link for me?"][taps++ % 4]);
    if (calm || busy || !turn) return;
    busy = true;
    button.classList.remove("hop"); void button.offsetWidth; button.classList.add("hop");
    if (spin) for (let i = 0; i <= 12; i++) { draw(spin, i % 12); await wait(52); }
    await wait(spin ? 500 : 0);
    busy = false; at = goal = 3; draw(turn, at);
  });

  const stickers = [...document.querySelectorAll("#stickers button")];
  const pick = b => { stickers.forEach(o => o.setAttribute("aria-pressed", o === b)); say(b.dataset.say, false); };
  stickers.forEach(b => {
    b.addEventListener("pointerenter", () => pick(b));
    b.addEventListener("focus", () => pick(b));
    b.addEventListener("click", () => { pick(b); if (innerWidth < 1021) goal = 3; });
  });
})();
