"use strict";

const DATA = "/dashboard/data/";
const WEBSITE = "https://bluscream.github.io/device-tweaks-app/";
const TOKEN = "token";
const REFRESH_MILLIS = 5000;
const MESSAGE_MILLIS = 6000;

// Material Symbols by Google, Apache License 2.0
const ICONS = {
  display: "M17 1H7a2 2 0 0 0-2 2v18a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V3a2 2 0 0 0-2-2zm0 18H7V5h10v14z",
  lock: "M18 8h-1V6A5 5 0 0 0 7 6v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2zm-6 9a2 2 0 1 1 0-4 2 2 0 0 1 0 4zm3.1-9H8.9V6a3.1 3.1 0 0 1 6.2 0v2z",
  privacy: "M12 1 3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm1 16h-2v-6h2v6zm0-8h-2V7h2v2z",
  tweaks: "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z",
  audio: "M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 7.97v8.05A4.5 4.5 0 0 0 16.5 12zM14 3.23v2.06a7 7 0 0 1 0 13.42v2.06a9 9 0 0 0 0-17.54z",
  apps: "M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z",
  vr: "M20 6H4a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h4l2.5-3h3l2.5 3h4a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2zM8 14a2 2 0 1 1 0-4 2 2 0 0 1 0 4zm8 0a2 2 0 1 1 0-4 2 2 0 0 1 0 4z",
  remote: "M15 1H9a2 2 0 0 0-2 2v18a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2V3a2 2 0 0 0-2-2zm-3 11a3 3 0 1 1 0-6 3 3 0 0 1 0 6zm-1 3h2v2h-2zm0 3h2v2h-2z",
  settings: "M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96a7 7 0 0 0-1.62-.94l-.36-2.54A.48.48 0 0 0 13.92 2.4h-3.84a.47.47 0 0 0-.47.41l-.36 2.54a7 7 0 0 0-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58a6 6 0 0 0-.02 1.88l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54a7 7 0 0 0 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.47.47 0 0 0-.12-.61l-2.01-1.58zM12 15.6a3.6 3.6 0 1 1 0-7.2 3.6 3.6 0 0 1 0 7.2z",
  help: "M11 18h2v-2h-2v2zm1-16a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 18a8 8 0 1 1 0-16 8 8 0 0 1 0 16zm0-14a4 4 0 0 0-4 4h2a2 2 0 1 1 4 0c0 2-3 1.75-3 5h2c0-2.25 3-2.5 3-5a4 4 0 0 0-4-4z",
  about: "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z",
  light: "M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM11 1h2v4h-2zm0 18h2v4h-2zM1 11h4v2H1zm18 0h4v2h-4zM3.5 4.9l1.4-1.4 2.9 2.9-1.4 1.4zm12.7 12.7 1.4-1.4 2.9 2.9-1.4 1.4zM19.1 3.5l1.4 1.4-2.9 2.9-1.4-1.4zM6.4 16.2l1.4 1.4-2.9 2.9-1.4-1.4z",
  dark: "M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36A5.5 5.5 0 0 1 12.36 3.1 9 9 0 0 0 12 3z",
  reset: "M12 5V2L8 6l4 4V7a6 6 0 1 1-6 6H4a8 8 0 1 0 8-8z",
};

/** What can't be taken back from here. */
const ASKS = /^(power_|panic$)/;

const byId = (id) => document.getElementById(id);
let pages = [];
let current = "";
let controls = [];
/** Shows a new value in what was built for a control, by id. */
let updaters = new Map();
let timer = 0;
/** Counts orders, so that an answer from before one doesn't put a switch back. */
let orders = 0;
/** Count attempts to start and to open an app, so that a late answer to an older one is dropped. */
let starts = 0;
let openings = 0;

class WrongToken extends Error {}

const readToken = () => sessionStorage.getItem(TOKEN) ?? localStorage.getItem(TOKEN);

/** A new element. Everything from the device goes in as text, never as HTML. */
function make(tag, properties = {}, ...children) {
  const element = Object.assign(document.createElement(tag), properties);
  element.append(...children);
  return element;
}

function icon(name) {
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("aria-hidden", "true");
  const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
  path.setAttribute("d", ICONS[name] ?? ICONS.tweaks);
  svg.append(path);
  return svg;
}

async function request(path, value) {
  const headers = { Authorization: `Bearer ${readToken()}` };
  const options = { headers };
  if (value !== undefined) {
    headers["Content-Type"] = "application/json";
    Object.assign(options, { method: "POST", body: JSON.stringify(path.startsWith("apps/") ? value : { value }) });
  }
  const response = await fetch(DATA + path, options);
  const answer = await response.json();
  if (response.status === 401) throw new WrongToken(answer.error);
  if (!response.ok) throw new Error(answer.error);
  return answer;
}

let messageTimer = 0;
function say(text) {
  byId("message").textContent = text;
  byId("message").hidden = false;
  clearTimeout(messageTimer);
  messageTimer = setTimeout(() => { byId("message").hidden = true; }, MESSAGE_MILLIS);
}

/** Sends an order and shows what came of it. */
async function order(control, value) {
  if (ASKS.test(control.id) && !confirm(`${control.name}?`)) return;
  orders++;
  const box = updaters.get(control.id)?.box;
  box?.classList.add("busy");
  try {
    const answer = await request(`controls/${control.id}`, value);
    if (answer.id) show(answer);
    else say(`Done: ${control.name}`);
  } catch (error) {
    if (error instanceof WrongToken) return logIn(error.message);
    say(error instanceof TypeError ? "The device doesn’t answer." : error.message);
    show(control);
  } finally {
    orders++;
    box?.classList.remove("busy");
  }
  // One change can move others: a dark overlay ends a white one.
  schedule(500);
}

function show(control) {
  const index = controls.findIndex((each) => each.id === control.id);
  if (index >= 0) controls[index] = control;
  const entry = updaters.get(control.id);
  if (!entry) return;
  const isKnown = control.available;
  entry.box.classList.toggle("off", !isKnown);
  entry.box.title = isKnown ? "" : "This can’t be read now. It may need Shizuku, root or Dhizuku.";
  entry.update(control, isKnown);
}

function switchRow(control, label) {
  const input = make("input", { type: "checkbox" });
  input.setAttribute("role", "switch");
  input.addEventListener("change", () => order(control, input.checked));
  return {
    box: make("label", { className: "control switch" }, make("span", { textContent: label }), input),
    update: ({ value }, isKnown) => {
      input.checked = value === true || value?.state === "ON";
      input.disabled = !isKnown;
    },
  };
}

function slider(control) {
  const label = make("label", { htmlFor: control.id });
  const input = make("input", { type: "range", id: control.id, min: control.min, max: control.max });
  const unit = control.unit ? ` ${control.unit}` : "";
  let isHeld = false;
  const paint = (text = input.value) => {
    label.textContent = `${control.name}: ${text}${unit}`;
    input.style.setProperty("--share", `${((input.value - control.min) / (control.max - control.min)) * 100}%`);
    if (reset) reset.disabled = input.disabled || Number(input.value) === control.default;
  };
  const send = () => { isHeld = false; paint(); order(control, Number(input.value)); };
  const reset = control.default === undefined ? null : make("button", { className: "reset", title: "Reset to default" }, icon("reset"));
  reset?.setAttribute("aria-label", `Reset ${control.name}`);
  reset?.addEventListener("click", () => { input.value = control.default; send(); });
  input.addEventListener("input", () => { isHeld = true; paint(); });
  input.addEventListener("change", send);
  return {
    box: make("div", { className: "control" }, label, make("div", { className: "slider" }, input, ...(reset ? [reset] : []))),
    update: ({ value }, isKnown) => {
      // Never out of someone's hand.
      if (isHeld) return;
      input.disabled = !isKnown;
      if (isKnown) input.value = value;
      paint(isKnown ? value : "?");
    },
  };
}

function chip(text, onClick) {
  const button = make("button", { className: "chip", textContent: text });
  button.addEventListener("click", onClick);
  return button;
}

function press(button, isPressed, isKnown) {
  button.setAttribute("aria-pressed", String(isPressed));
  button.disabled = !isKnown;
}

function choice(control) {
  const chips = control.options.map((option) => chip(option, () => order(control, option)));
  return {
    box: make("div", { className: "control" }, make("div", { textContent: control.name }), make("div", { className: "row" }, ...chips)),
    update: ({ value }, isKnown) => chips.forEach((each, index) => press(each, control.options[index] === value, isKnown)),
  };
}

/** One of several switches that share a heading. */
function groupChip(control) {
  const button = chip(control.name.replace(`${control.group}: `, ""), () => order(control, button.getAttribute("aria-pressed") !== "true"));
  button.classList.add("control");
  return { box: button, update: ({ value }, isKnown) => press(button, value === true, isKnown) };
}

function pushButton(control) {
  const button = make("button", { className: "control outlined", textContent: control.name });
  button.addEventListener("click", () => order(control, "press"));
  return { box: button, update: () => {} };
}

function lamp(control) {
  const row = switchRow(control, control.name);
  const brightness = make("input", { type: "range", min: 1, max: 255, ariaLabel: `${control.name}: brightness` });
  const color = make("input", { type: "color", ariaLabel: `${control.name}: colour`, hidden: !control.colored });
  const send = () => {
    const value = { state: "ON", brightness: Number(brightness.value) };
    if (control.colored) {
      const [r, g, b] = [1, 3, 5].map((start) => parseInt(color.value.slice(start, start + 2), 16));
      value.color = { r, g, b };
    }
    order(control, value);
  };
  const paint = () => brightness.style.setProperty("--share", `${(brightness.value / 255) * 100}%`);
  let isHeld = false;
  brightness.addEventListener("input", () => { isHeld = true; paint(); });
  brightness.addEventListener("change", () => { isHeld = false; send(); });
  color.addEventListener("change", send);
  return {
    box: make("div", { className: "control" }, row.box, make("div", { className: "slider" }, brightness, color)),
    update: (next, isKnown) => {
      row.update(next, isKnown);
      brightness.disabled = color.disabled = !isKnown;
      if (next.value?.brightness !== undefined && !isHeld) brightness.value = next.value.brightness;
      if (next.value?.color) {
        const { r, g, b } = next.value.color;
        color.value = `#${[r, g, b].map((part) => part.toString(16).padStart(2, "0")).join("")}`;
      }
      paint();
    },
  };
}

function build(control) {
  if (control.group) return groupChip(control);
  switch (control.kind) {
    case "number": return slider(control);
    case "select": return choice(control);
    case "button": return pushButton(control);
    case "lamp": return lamp(control);
    default: return switchRow(control, control.name);
  }
}

/** The cards of the current page. Chips of a group and buttons in a row share a line. */
function draw() {
  updaters = new Map();
  const cards = new Map();
  for (const control of controls.filter((each) => each.page === current)) {
    if (!cards.has(control.card)) cards.set(control.card, { card: make("section", { className: "card" }, make("h2", { textContent: control.card })), line: null, shared: "" });
    const place = cards.get(control.card);
    const entry = build(control);
    updaters.set(control.id, entry);
    const shared = control.group ?? (control.kind === "button" ? "button" : "");
    if (shared && shared !== place.shared) {
      if (control.group) place.card.append(make("div", { textContent: control.group }));
      place.line = make("div", { className: "row" });
      place.card.append(place.line);
    }
    place.shared = shared;
    (shared ? place.line : place.card).append(entry.box);
    show(control);
  }
  byId("cards").replaceChildren(...[...cards.values()].map(({ card }) => card));
  byId("title").textContent = pages.find((page) => page.id === current)?.title ?? "";
}

function open(page) {
  openings++;
  current = page;
  history.replaceState(null, "", `#${page}`);
  for (const tab of byId("tabs").children) {
    if (tab.dataset.page === page) {
      tab.setAttribute("aria-current", "page");
      tab.scrollIntoView({ block: "nearest", inline: "nearest" });
    } else tab.removeAttribute("aria-current");
  }
  draw();
  byId("apps").hidden = page !== "apps";
  byId("app-page").hidden = true;
  byId("cards").hidden = false;
  if (page === "apps" && !apps) loadApps();
  scrollTo(0, 0);
}

function drawTabs() {
  const tabs = pages.map((page) => {
    const tab = make("button", {}, icon(page.id), make("span", { textContent: page.title }));
    tab.dataset.page = page.id;
    tab.addEventListener("click", () => open(page.id));
    return tab;
  });
  const links = [["help", "Help", WEBSITE], ["about", "About", `${WEBSITE}about/`]].map(([name, title, href]) =>
    make("a", { href, target: "_blank", rel: "noopener noreferrer" }, icon(name), make("span", { textContent: title })));
  byId("tabs").replaceChildren(...tabs, ...links);
}

function schedule(millis = REFRESH_MILLIS) {
  clearTimeout(timer);
  if (!document.hidden && !byId("app").hidden) timer = setTimeout(refresh, millis);
}

async function refresh() {
  const before = orders;
  try {
    const answer = await request("controls");
    byId("offline").hidden = true;
    // Something was changed while this was on its way, so it may be old.
    if (before === orders) {
      const isSame = answer.controls.length === controls.length && answer.controls.every((each, index) => each.id === controls[index].id);
      if (isSame) answer.controls.forEach(show);
      else {
        controls = answer.controls;
        draw();
      }
    }
  } catch (error) {
    if (error instanceof WrongToken) return logIn(error.message);
    byId("offline").hidden = false;
  }
  schedule();
}

/** Asks for the token and forgets the one that was there. */
function logIn(message = "") {
  starts++;
  openings++;
  sessionStorage.removeItem(TOKEN);
  localStorage.removeItem(TOKEN);
  showLogin(message);
}

function showLogin(message) {
  clearTimeout(timer);
  controls = [];
  apps = null;
  shownApp = null;
  icons.clear();
  byId("app-cards").replaceChildren();
  byId("app-page").hidden = true;
  byId("apps-rows").replaceChildren();
  byId("cards").replaceChildren();
  byId("app").hidden = true;
  byId("login").hidden = false;
  byId("login-error").textContent = message;
  byId("token").focus();
}

async function start() {
  const mine = ++starts;
  try {
    const overview = await request("");
    const answer = await request("controls");
    if (mine !== starts) return;
    controls = answer.controls;
    pages = overview.pages;
    byId("device").textContent = `${overview.device.name} · ${overview.version}`;
    document.title = `${overview.device.name} · Device Tweaks`;
    byId("login").hidden = true;
    byId("app").hidden = false;
    drawTabs();
    const [wanted, app] = location.hash.slice(1).split("/");
    open(pages.some((page) => page.id === wanted) ? wanted : pages[0].id);
    if (wanted === "apps" && app) openApp(app);
    schedule();
  } catch (error) {
    if (mine !== starts) return;
    if (error instanceof WrongToken) return logIn(error.message);
    // It may only be asleep or busy, which is no reason to forget the token.
    showLogin(`${error instanceof TypeError ? "The device doesn’t answer." : error.message} Trying again…`);
    timer = setTimeout(start, REFRESH_MILLIS);
  }
}

const day = (text) => (text ? new Date(text).toLocaleDateString() : "");
const yes = (value) => (value ? "Yes" : "");

/** The columns: key, title, how it is shown, and whether it is a number. */
const COLUMNS = [
  ["name", "Name"], ["package", "Package"], ["kind", "Kind"], ["frozen", "Frozen", yes], ["offline", "No network", yes], ["version", "Version"],
  ["installed", "Installed", day], ["updated", "Updated", day], ["installer", "Installed by"],
  ["bytes", "Size", (bytes) => (bytes === undefined ? "" : `${(bytes / 1e6).toFixed(1)} MB`), true],
  ["targetSdk", "Target SDK", undefined, true], ["minSdk", "Min SDK", undefined, true], ["versionCode", "Version code", undefined, true], ["uid", "UID", undefined, true],
];
let apps = null;
let shownApp = null;
/** Pictures by package. An empty text means that there is none. */
const icons = new Map();
let wantedIcons = new Set();
let iconTimer = 0;
let sorting = { key: "name", isDown: false };

async function loadApps() {
  byId("apps-count").textContent = "Reading the apps…";
  try {
    apps = (await request("apps")).apps;
    drawApps();
  } catch (error) {
    if (error instanceof WrongToken) return logIn(error.message);
    byId("apps-count").textContent = error instanceof TypeError ? "The device doesn’t answer." : error.message;
  }
}

/** Only pictures of rows that come into view are fetched, many at once. */
const sight = new IntersectionObserver((entries) => {
  for (const { target, isIntersecting } of entries) {
    if (!isIntersecting) continue;
    sight.unobserve(target);
    wantedIcons.add(target.dataset.package);
  }
  clearTimeout(iconTimer);
  iconTimer = setTimeout(fetchIcons, 100);
}, { rootMargin: "300px" });

async function fetchIcons() {
  const names = [...wantedIcons].slice(0, 60);
  if (!names.length) return;
  names.forEach((name) => wantedIcons.delete(name));
  try {
    const answer = (await request("apps/icons", { packages: names })).icons;
    for (const name of names) icons.set(name, answer[name] ?? "");
    for (const image of document.querySelectorAll("#apps img[data-package]")) {
      if (icons.get(image.dataset.package)) image.src = icons.get(image.dataset.package);
    }
  } catch {
    // The list also works without them, and the next row that comes into view tries all of them again.
    names.forEach((name) => wantedIcons.add(name));
    return;
  }
  if (wantedIcons.size) fetchIcons();
}

function iconOf(name) {
  const image = make("img", { alt: "" });
  image.dataset.package = name;
  if (icons.get(name)) image.src = icons.get(name);
  else if (!icons.has(name)) sight.observe(image);
  return image;
}

/** What the search leaves, in the chosen order. The export takes the same. */
function wantedApps() {
  const search = byId("apps-search").value.trim().toLowerCase();
  const { key, isDown } = sorting;
  const compare = (a, b) => (typeof a === "string" || typeof b === "string" ? String(a ?? "").localeCompare(String(b ?? "")) : Number(a ?? -1) - Number(b ?? -1));
  return (apps ?? []).filter((app) => `${app.name} ${app.package}`.toLowerCase().includes(search))
    .sort((a, b) => (isDown ? -1 : 1) * compare(a[key], b[key]));
}

function drawApps() {
  const shown = wantedApps();
  byId("apps-count").textContent = `${shown.length} of ${apps.length} apps`;
  byId("apps-head").replaceChildren(make("th"), ...COLUMNS.map(([key, title]) => {
    const isSorted = sorting.key === key;
    const button = make("button", { type: "button", textContent: title + (isSorted ? (sorting.isDown ? " ▼" : " ▲") : "") });
    button.addEventListener("click", () => {
      sorting = { key, isDown: isSorted && !sorting.isDown };
      drawApps();
    });
    const head = make("th", { scope: "col" }, button);
    if (isSorted) head.setAttribute("aria-sort", sorting.isDown ? "descending" : "ascending");
    return head;
  }));
  byId("apps-rows").replaceChildren(...shown.map((app) => {
    const row = make("tr", { className: app.frozen ? "frozen" : "" }, make("td", { className: "icon" }, iconOf(app.package)),
      ...COLUMNS.map(([key, , text, isNumber]) => {
        const shownText = text ? text(app[key]) : app[key] ?? "";
        // A button, so that the keyboard gets there too.
        return key === "name" ? make("td", {}, make("button", { type: "button", textContent: shownText })) : make("td", { className: isNumber ? "number" : "", textContent: shownText });
      }));
    row.addEventListener("click", () => openApp(app.package));
    return row;
  }));
}

async function openApp(name) {
  const mine = ++openings;
  const path = `apps/${encodeURIComponent(name)}`;
  try {
    const [app, { targets }] = await Promise.all([request(path), request(`${path}/targets`)]);
    if (!icons.has(name)) icons.set(name, (await request("apps/icons", { packages: [name] })).icons[name] ?? "");
    if (mine !== openings) return;
    shownApp = { app, targets };
    // The search for the app before.
    byId("app-cards").replaceChildren();
    history.replaceState(null, "", `#apps/${name}`);
    drawApp();
    scrollTo(0, 0);
  } catch (error) {
    if (error instanceof WrongToken) return logIn(error.message);
    if (mine !== openings) return;
    say(error instanceof TypeError ? "The device doesn’t answer." : error.message);
  }
}

/** Sends an order for the open app. It answers with the details as they are then. */
async function orderApp(order, done) {
  // Another app may be open by the time the answer comes.
  const shown = shownApp;
  try {
    const app = await request(`apps/${shown.app.package}`, order);
    shown.app = app;
    const index = (apps ?? []).findIndex((each) => each.package === app.package);
    if (index >= 0) apps[index] = app;
    if (apps && !byId("apps").hidden) drawApps();
    if (done) say(done);
  } catch (error) {
    if (error instanceof WrongToken) return logIn(error.message);
    say(error instanceof TypeError ? "The device doesn’t answer." : error.message);
  }
  if (shownApp === shown && !byId("app-page").hidden) drawApp();
}

function freezeApp(app) {
  const isRisky = !app.frozen && app.kind !== "user";
  if (isRisky && !confirm(`Freeze ${app.name}? It came with the device. Other apps or the device itself may stop working without it. If the device no longer starts properly, only a computer with adb can undo it.`)) return;
  orderApp({ action: "freeze", value: !app.frozen });
}

/** A switch that only appears where the device has it. */
function appSwitch(title, value, action) {
  if (value === null || value === undefined) return null;
  const input = make("input", { type: "checkbox", checked: value });
  input.setAttribute("role", "switch");
  input.addEventListener("change", () => orderApp({ action, value: input.checked }));
  return make("label", { className: "switch" }, make("span", { textContent: title }), input);
}

function appChoice(title, values, chosen, action, text) {
  const chips = [null, ...values].map((value) => {
    const chip = make("button", { type: "button", className: "chip", textContent: value === null ? "Game decides" : text(value) });
    chip.setAttribute("aria-pressed", String(value === chosen));
    chip.addEventListener("click", () => orderApp({ action, value }));
    return chip;
  });
  return [make("div", { textContent: title }), make("div", { className: "row" }, ...chips)];
}

function act(title, className, action) {
  const button = make("button", { type: "button", className, textContent: title });
  button.addEventListener("click", action);
  return button;
}

const card = (title, ...content) => make("section", { className: "card" }, make("h2", { textContent: title }), ...content.filter(Boolean));

function targetRow(target, app) {
  const isOn = app.onButton.includes(target.link);
  const onButton = app.hasButton && act("On the button", "chip", () => orderApp({ action: "button", link: target.link, value: !isOn }));
  if (onButton) onButton.setAttribute("aria-pressed", String(isOn));
  return make("div", { className: "target" },
    make("div", {}, make("div", { textContent: target.label }), make("div", { className: "small", textContent: target.detail })),
    act("Launch", "filled", () => orderApp({ action: "launch", link: target.link }, `Opened on the device: ${target.label}`)),
    ...[app.hasShortcut && act("Shortcut", "outlined", () => orderApp({ action: "shortcut", link: target.link }, "The device asks where to put it.")), onButton].filter(Boolean));
}

function drawApp() {
  const { app, targets } = shownApp;
  byId("apps").hidden = true;
  byId("cards").hidden = true;
  byId("app-page").hidden = false;
  byId("app-name").textContent = app.name;
  byId("app-package").textContent = app.package;
  byId("app-icon").hidden = !icons.get(app.package);
  if (icons.get(app.package)) byId("app-icon").src = icons.get(app.package);
  const search = make("input", { id: "target-search", type: "search", placeholder: "Search", value: byId("target-search")?.value ?? "" });
  search.setAttribute("aria-label", "Search what it can open");
  const list = make("div");
  const drawTargets = () => list.replaceChildren(...targets.filter(({ label, detail }) => `${label} ${detail}`.toLowerCase().includes(search.value.trim().toLowerCase())).map((target) => targetRow(target, app)));
  search.addEventListener("input", drawTargets);
  drawTargets();
  const facts = COLUMNS.filter(([key]) => !["name", "package"].includes(key)).flatMap(([key, title, text]) => {
    const shown = text ? text(app[key]) : app[key] ?? "";
    return shown === "" ? [] : [make("dt", { textContent: title }), make("dd", { textContent: shown })];
  });
  const settings = [appSwitch("May pause other sound", app.mayPauseOthers, "pauseOthers"), appSwitch("Mute this app", app.muted, "mute"),
    appSwitch("Show its notifications in the headset", app.notifications, "notifications"),
    ...(app.game ? [...appChoice("Render resolution", app.scales, app.game.scale, "scale", (value) => `${Math.round(value * 100)}%`),
      ...appChoice("Frames per second, at most", app.frameRates, app.game.fps, "fps", String)] : [])].filter(Boolean);
  const actions = [app.canFreeze && act(app.frozen ? "Unfreeze" : "Freeze", "filled", () => freezeApp(app)),
    app.hasFirewall && act("Open Shizuku’s firewall", "outlined", () => orderApp({ action: "firewall" }, "Opened on the device."))].filter(Boolean);
  byId("app-cards").replaceChildren(...[
    actions.length && card("Actions", make("div", { className: "row" }, ...actions)),
    settings.length && card("Settings for this app", ...settings),
    card("Open on the device", targets.length > 12 && search, list),
    card("About", make("dl", {}, ...facts)),
  ].filter(Boolean));
}

function closeApp() {
  shownApp = null;
  open("apps");
  if (apps) drawApps();
}

/** A cell that starts like a formula would be run by a spreadsheet, and apps choose their own names. */
function csvCell(value) {
  const text = String(value ?? "");
  const safe = typeof value === "string" && /^[=+\-@\t\r]/.test(text) ? `'${text}` : text;
  return /[",\n\r]/.test(safe) ? `"${safe.replaceAll('"', '""')}"` : safe;
}

function save(type, ending, text) {
  const link = make("a", { href: URL.createObjectURL(new Blob([text], { type })), download: `apps-${new Date().toISOString().slice(0, 10)}.${ending}` });
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), MESSAGE_MILLIS);
}

byId("apps-search").addEventListener("input", () => { if (apps) drawApps(); });
byId("apps-reload").addEventListener("click", loadApps);
byId("app-back").addEventListener("click", closeApp);
byId("apps-json").addEventListener("click", () => { if (apps) save("application/json", "json", JSON.stringify(wantedApps(), null, 2)); });
byId("apps-csv").addEventListener("click", () => {
  if (!apps) return;
  const rows = [COLUMNS.map(([key]) => key), ...wantedApps().map((app) => COLUMNS.map(([key]) => app[key]))];
  // The mark at the start tells Excel that it is UTF-8.
  save("text/csv", "csv", `\uFEFF${rows.map((row) => row.map(csvCell).join(",")).join("\r\n")}\r\n`);
});

const systemDark = matchMedia("(prefers-color-scheme: dark)");

/** Not remembered: every visit starts with what the browser is set to. */
function drawTheme() {
  const chosen = document.documentElement.dataset.theme;
  const other = (chosen ? chosen === "dark" : systemDark.matches) ? "light" : "dark";
  const button = byId("theme");
  button.replaceChildren(icon(other));
  button.title = other === "light" ? "Light colours" : "Dark colours";
  button.setAttribute("aria-label", button.title);
  button.onclick = () => {
    document.documentElement.dataset.theme = other;
    drawTheme();
  };
}

systemDark.addEventListener("change", drawTheme);
drawTheme();

byId("login").addEventListener("submit", (event) => {
  event.preventDefault();
  clearTimeout(timer);
  sessionStorage.removeItem(TOKEN);
  localStorage.removeItem(TOKEN);
  (byId("remember").checked ? localStorage : sessionStorage).setItem(TOKEN, byId("token").value.trim());
  byId("token").value = "";
  start();
});
byId("leave").addEventListener("click", () => logIn());
document.addEventListener("visibilitychange", () => { if (!byId("app").hidden) schedule(0); });
if (readToken()) start();
else logIn();
