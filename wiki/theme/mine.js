/* The mine on the home page: click blocks to mine them, it refills like a real one. */
(function () {
  "use strict";

  const BLOCKS_URL = new URL("blocks.png", document.currentScript.src).href;
  const SIZE = 6, HEIGHT = 4, TOTAL = SIZE * SIZE * HEIGHT;
  const A = 32, CUBE = 36, PAD = 26;               // half width and height of a cube, space around the mine
  const WIDTH = 2 * SIZE * A + 2 * PAD;
  const TALL = SIZE * A + (HEIGHT + 0.4) * CUBE + 2 * PAD;
  const TIMER = 30, JACKPOT = 0.2;
  const calm = matchMedia("(prefers-reduced-motion: reduce)");

  const VARIANTS = {
    main: [["stone", 70], ["diamond_ore", 16], ["emerald_ore", 14]],
    jackpot: [["gold_block", 40], ["diamond_block", 35], ["emerald_block", 25]]
  };
  // The order of the blocks in blocks.png
  const BLOCKS = ["stone", "diamond_ore", "emerald_ore", "gold_block", "diamond_block", "emerald_block", "bedrock"];
  const PARTICLES = {
    stone: ["#7f7f7f", "#747474", "#8f8f8f"],
    diamond: ["#4aedd9", "#a1fbe8", "#20c5b5"],
    emerald: ["#17dd62", "#41f384", "#00aa2c"],
    gold: ["#fad64a", "#fdf55f", "#e9b115"]
  };

  function texture(sheet, name, shade) {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 16;
    const g = canvas.getContext("2d");
    g.drawImage(sheet, BLOCKS.indexOf(name) * 16, 0, 16, 16, 0, 0, 16, 16);
    g.fillStyle = `rgba(0, 0, 0, ${shade})`;
    g.fillRect(0, 0, 16, 16);
    return canvas;
  }

  const element = (tag, name, text) => {
    const e = document.createElement(tag);
    e.className = name;
    if (text) e.textContent = text;
    return e;
  };

  function start(root, sheet) {
    const textures = {};
    for (const name of BLOCKS) {
      textures[name] = [texture(sheet, name, 0), texture(sheet, name, 0.2), texture(sheet, name, 0.4)];
    }

    const bar = element("div", "cm-bossbar"), label = element("span", "cm-bossbar__text");
    const track = element("div", "cm-bossbar__track"), fill = element("div", "cm-bossbar__fill");
    track.append(fill);
    bar.append(label, track);
    const stage = element("div", "cm-mine__stage"), canvas = element("canvas", "cm-mine__canvas");
    canvas.setAttribute("role", "img");
    canvas.setAttribute("aria-label", "A small mine. Click its blocks to mine them.");
    const title = element("div", "cm-mine__title", "JACKPOT!");
    stage.append(canvas, title);
    const chat = element("div", "cm-chat");
    chat.setAttribute("aria-live", "polite");
    const commands = element("div", "cm-commands");
    root.append(bar, stage, chat, commands);

    const g = canvas.getContext("2d");
    const ratio = Math.min(3, Math.max(2, window.devicePixelRatio || 1));
    canvas.width = WIDTH * ratio;
    canvas.height = TALL * ratio;

    const blocks = new Array(TOTAL).fill(null);
    let left = 0, hovered = -1, particles = [], filling = null, deadline = 0, ticker = 0, frame = 0, last = 0, lastMined = 0;

    const index = (x, y, z) => z * SIZE * SIZE + y * SIZE + x;
    const inside = (x, y, z) => x >= 0 && y >= 0 && z >= 0 && x < SIZE && y < SIZE && z < HEIGHT;
    const at = (x, y, z) => inside(x, y, z) ? blocks[index(x, y, z)] : null;
    // Screen position of the back corner of a cube's top face
    const project = (x, y, z) => [WIDTH / 2 + (x - y) * A, PAD + (x + y) * A / 2 + (HEIGHT - 1 - z) * CUBE];

    function face(image, a, b, c, d, x, y) {
      g.setTransform(a / 16 * ratio, b / 16 * ratio, c / 16 * ratio, d / 16 * ratio, x * ratio, y * ratio);
      g.drawImage(image, 0, 0, 16.2, 16.2);
    }

    function cube(name, x, y, z, height, lit) {
      const [px, py] = project(x, y, z), t = textures[name];
      if (!at(x, y, z + 1)) face(t[0], A, A / 2, -A, A / 2, px, py);
      if (z < 0 ? y === SIZE - 1 : !at(x, y + 1, z)) face(t[1], A, A / 2, 0, height, px - A, py + A / 2);
      if (z < 0 ? x === SIZE - 1 : !at(x + 1, y, z)) face(t[2], A, -A / 2, 0, height, px, py + A);
      if (lit) {
        g.setTransform(ratio, 0, 0, ratio, px * ratio, py * ratio);
        g.beginPath();
        g.moveTo(0, 0);
        g.lineTo(A, A / 2);
        g.lineTo(A, A / 2 + height);
        g.lineTo(0, A + height);
        g.lineTo(-A, A / 2 + height);
        g.lineTo(-A, A / 2);
        g.closePath();
        g.fillStyle = "rgba(255, 255, 255, .22)";
        g.fill();
        g.lineWidth = 2;
        g.strokeStyle = "#0b1416";
        g.stroke();
      }
    }

    function draw() {
      g.setTransform(1, 0, 0, 1, 0, 0);
      g.clearRect(0, 0, canvas.width, canvas.height);
      g.imageSmoothingEnabled = false;
      for (let y = 0; y < SIZE; y++) for (let x = 0; x < SIZE; x++) cube("bedrock", x, y, -1, CUBE * 0.4, false);
      for (let z = 0; z < HEIGHT; z++) for (let y = 0; y < SIZE; y++) for (let x = 0; x < SIZE; x++) {
        const block = at(x, y, z);
        if (block) cube(block, x, y, z, CUBE, index(x, y, z) === hovered);
      }
      g.setTransform(ratio, 0, 0, ratio, 0, 0);
      for (const p of particles) {
        g.fillStyle = p.color;
        g.fillRect(Math.round(p.x), Math.round(p.y), p.size, p.size);
      }
    }

    function animate(now) {
      const delta = Math.min(0.05, (now - last) / 1000 || 0.016);
      last = now;
      for (const p of particles) {
        p.speed += 520 * delta;
        p.x += p.drift * delta;
        p.y += p.speed * delta;
        p.life -= delta;
      }
      particles = particles.filter(p => p.life > 0);
      if (filling && now >= filling.next) {
        fillLayer(filling.layer++, filling.variant);
        filling.next = now + 130;
        if (filling.layer === HEIGHT) filling = null;
        status();
      }
      draw();
      frame = particles.length || filling ? requestAnimationFrame(animate) : 0;
    }

    function wake() {
      if (!frame) {
        last = performance.now();
        frame = requestAnimationFrame(animate);
      }
    }

    function status() {
      const share = left / TOTAL;
      const seconds = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
      label.textContent = deadline ? `demo resets in ${seconds}s` : `demo: ${Math.round(share * 100)}% left`;
      fill.style.transform = `scaleX(${share})`;
    }

    function say(...parts) {
      const line = element("p", "cm-chat__line");
      for (const [name, text] of parts) line.append(element("span", "cm-chat--" + name, text));
      chat.replaceChildren(line);
    }

    function fillLayer(z, variant) {
      const entries = VARIANTS[variant];
      for (let i = z * SIZE * SIZE; i < (z + 1) * SIZE * SIZE; i++) {
        let roll = Math.random() * 100;
        if (!blocks[i]) left++;
        blocks[i] = (entries.find(([, weight]) => (roll -= weight) < 0) || entries[0])[0];
      }
    }

    function reset(variant) {
      clearInterval(ticker);
      deadline = 0;
      hovered = -1;
      variant = variant || (Math.random() < JACKPOT ? "jackpot" : "main");
      blocks.fill(null);
      left = 0;
      if (calm.matches) {
        for (let z = 0; z < HEIGHT; z++) fillLayer(z, variant);
      } else {
        filling = { layer: 0, next: 0, variant };
      }
      title.classList.remove("cm-mine__title--shown");
      if (variant === "jackpot") {
        void title.offsetWidth;                      // starts the animation again
        title.classList.add("cm-mine__title--shown");
      }
      status();
      wake();
    }

    function announceReset(variant) {
      reset(variant);
      say(["aqua", "demo "], ["gray", "has been reset!"]);
    }

    function pick(event) {
      const box = canvas.getBoundingClientRect();
      const mx = (event.clientX - box.left) * WIDTH / box.width, my = (event.clientY - box.top) * TALL / box.height;
      for (let z = HEIGHT - 1; z >= 0; z--) for (let y = SIZE - 1; y >= 0; y--) for (let x = SIZE - 1; x >= 0; x--) {
        if (!at(x, y, z)) continue;
        const [px, py] = project(x, y, z), dx = Math.abs(mx - px), dy = my - py;
        if (dx <= A && dy >= dx / 2 && dy <= A + CUBE - dx / 2) return [x, y, z];
      }
      return null;
    }

    function mine(cell) {
      if (!cell || filling) return;
      const [x, y, z] = cell, block = at(x, y, z), [px, py] = project(x, y, z);
      blocks[index(x, y, z)] = null;
      left--;
      if (!calm.matches) {
        const colors = PARTICLES[block.split("_")[0]];
        for (let i = 0; i < 12; i++) {
          particles.push({
            x: px + (Math.random() - 0.5) * A * 1.4, y: py + A / 2 + Math.random() * CUBE * 0.7,
            drift: (Math.random() - 0.5) * 130, speed: -60 - Math.random() * 120,
            size: 3 + Math.floor(Math.random() * 3), life: 0.35 + Math.random() * 0.35,
            color: colors[Math.floor(Math.random() * 3)]
          });
        }
      }
      if (!deadline) {
        deadline = Date.now() + TIMER * 1000;
        ticker = setInterval(() => {
          const seconds = Math.ceil((deadline - Date.now()) / 1000);
          if (seconds <= 0) return announceReset();
          if (seconds === 10) say(["aqua", "demo "], ["gray", "resets in "], ["green", "10s"], ["gray", "!"]);
          status();
        }, 1000);
      }
      if (left === 0) return announceReset();
      status();
      wake();
    }

    function hover(event) {
      const cell = event && event.pointerType === "mouse" ? pick(event) : null;
      const next = cell ? index(...cell) : -1;
      canvas.style.cursor = cell ? "pointer" : "";
      if (next !== hovered) {
        hovered = next;
        wake();
      }
      return cell;
    }

    canvas.addEventListener("pointermove", event => {
      const cell = hover(event);
      if (cell && event.buttons & 1 && event.timeStamp - lastMined > 90) {
        lastMined = event.timeStamp;
        mine(cell);
        hover(event);
      }
    });
    canvas.addEventListener("pointerleave", () => hover(null));
    canvas.addEventListener("pointerdown", event => {
      if (event.pointerType !== "mouse" || event.button !== 0) return;
      event.preventDefault();
      lastMined = event.timeStamp;
      mine(pick(event));
      hover(event);
    });
    canvas.addEventListener("click", event => {
      if (event.pointerType !== "mouse") mine(pick(event));
    });

    for (const [text, variant] of [["/cm reset demo", null], ["/cm reset demo:jackpot", "jackpot"]]) {
      const button = element("button", "cm-command", text);
      button.type = "button";
      button.addEventListener("click", () => announceReset(variant));
      commands.append(button);
    }

    reset("main");
    say(["gray", "Go on, mine it. It resets after "], ["green", TIMER + "s"], ["gray", " or at "],
      ["green", "0%"], ["gray", " left."]);
  }

  function clips() {
    const videos = document.querySelectorAll(".cm-clip video");
    if (calm.matches || !("IntersectionObserver" in window)) {
      videos.forEach(video => video.controls = true);
      return;
    }
    const observer = new IntersectionObserver(entries => entries.forEach(({ target, isIntersecting }) => {
      if (isIntersecting) target.play().catch(() => target.controls = true);
      else target.pause();
    }), { threshold: 0.35 });
    videos.forEach(video => observer.observe(video));
  }

  function init() {
    const mines = document.querySelectorAll("[data-cm-mine]");
    if (mines.length) {
      const sheet = new Image();
      sheet.onload = () => mines.forEach(root => start(root, sheet));
      sheet.src = BLOCKS_URL;
    }
    clips();
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init);
  else init();
})();
