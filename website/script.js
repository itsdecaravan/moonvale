// Moonvale website: starfield + the launcher screenshot tilting toward the mouse.
// No libraries, nothing loaded from other sites. Respects "reduce motion".

(function () {
  const hero = document.querySelector(".hero");
  const sky = document.querySelector(".sky");
  const shot = document.querySelector(".shot");
  if (!hero || !sky || !shot) return;

  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;

  // ---- stars ----
  // Placed with a fixed seed so the sky looks the same on every visit.
  let seed = 7;
  const rand = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);

  const count = innerWidth < 700 ? 70 : 150;
  const frag = document.createDocumentFragment();
  for (let i = 0; i < count; i++) {
    const s = document.createElement("i");
    const big = rand() > 0.9;
    s.className = "star" + (big ? " big" : "");
    s.style.left = (rand() * 100).toFixed(2) + "%";
    s.style.top = (Math.pow(rand(), 1.4) * 100).toFixed(2) + "%"; // more stars high up
    s.style.setProperty("--o", (0.25 + rand() * 0.6).toFixed(2));
    s.style.setProperty("--d", (2.5 + rand() * 4).toFixed(2) + "s");
    s.style.setProperty("--delay", (-rand() * 6).toFixed(2) + "s");
    s.style.setProperty("--depth", (0.3 + rand() * 0.7).toFixed(2));
    frag.appendChild(s);
  }
  sky.appendChild(frag);
  sky.classList.add("has-stars");

  if (calm || !matchMedia("(hover: hover) and (pointer: fine)").matches) return;

  // ---- tilt + parallax ----
  let targetX = 0, targetY = 0, x = 0, y = 0, frame = 0;

  function tick() {
    // ease toward the mouse so it glides instead of snapping
    x += (targetX - x) * 0.08;
    y += (targetY - y) * 0.08;
    shot.style.transform =
      `perspective(1400px) rotateX(${(-y * 5).toFixed(2)}deg) rotateY(${(x * 7).toFixed(2)}deg) ` +
      `translate3d(${(x * 10).toFixed(1)}px, ${(y * 6).toFixed(1)}px, 0)`;
    sky.style.transform = `translate3d(${(-x * 14).toFixed(1)}px, ${(-y * 10).toFixed(1)}px, 0)`;
    frame = Math.abs(targetX - x) + Math.abs(targetY - y) > 0.001 ? requestAnimationFrame(tick) : 0;
  }
  const start = () => { if (!frame) frame = requestAnimationFrame(tick); };

  // Only while the mouse is over the screenshot itself.
  shot.addEventListener("pointermove", (e) => {
    const r = shot.getBoundingClientRect();
    targetX = (e.clientX - r.left) / r.width * 2 - 1;  // -1 … 1
    targetY = (e.clientY - r.top) / r.height * 2 - 1;
    start();
  });
  shot.addEventListener("pointerleave", () => { targetX = 0; targetY = 0; start(); });
})();
