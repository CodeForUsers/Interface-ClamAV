const sections = ["home", "scan", "quarantine", "ports", "protection", "settings"];
const sectionIcons = {
  home: "home",
  scan: "scan",
  quarantine: "archive",
  ports: "ports",
  protection: "shield",
  settings: "settings"
};
let state = null;
let selectedThreat = -1;
let selectedQuarantine = "";
let selectedPort = -1;
let historyOpen = false;
let renderedLanguage = "";
let renderedSection = "";
let railCollapsed = localStorage.getItem("clamav.railCollapsed") === "1";
let threatMapRequested = false;
let threatMapTimer = 0;
let globeAngle = -0.6;
let globePinned = false;
let globeHover = false;
let globeFrame = 0;
let globeStamp = "";

const ICONS = {
  home: '<path d="M4 11.5 12 4l8 7.5"/><path d="M6.5 10.5V20h11V10.5"/>',
  scan: '<circle cx="11" cy="11" r="6.5"/><path d="m16 16 4 4"/>',
  archive: '<path d="M4 8h16v11H4z"/><path d="M3 5h18v3H3z"/><path d="M10 12h4"/>',
  ports: '<rect x="4" y="5" width="16" height="14" rx="2"/><path d="M8 9h8M8 12h8M8 15h5"/>',
  shield: '<path d="M12 3 5 6v6c0 4.2 2.8 7.2 7 8.5 4.2-1.3 7-4.3 7-8.5V6z"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M12 3.5v2.2M12 18.3V20.5M4.8 7.2l1.9 1.1M17.3 15.7l1.9 1.1M4.8 16.8l1.9-1.1M17.3 8.3l1.9-1.1"/>',
  play: '<path d="M8 6.5v11l9-5.5z"/>',
  stop: '<rect x="7" y="7" width="10" height="10" rx="1.5"/>',
  folder: '<path d="M3.5 7.5h6l1.5 2H20.5v9H3.5z"/>',
  file: '<path d="M7 3.5h7l4 4V20.5H7z"/><path d="M14 3.5V8h4.5"/>',
  drive: '<rect x="4" y="6" width="16" height="12" rx="2"/><path d="M8 15h.01M12 15h4"/>',
  update: '<path d="M20 12a8 8 0 1 1-2.2-5.5"/><path d="M20 5v5h-5"/>',
  restore: '<path d="M4 12a8 8 0 1 0 2.3-5.6"/><path d="M4 5v5h5"/>',
  trash: '<path d="M5 7h14"/><path d="M9 7V5h6v2"/><path d="M7 7l1 13h8l1-13"/>',
  log: '<path d="M6 4.5h9l3 3V19.5H6z"/><path d="M9 10h6M9 13h6M9 16h4"/>',
  history: '<circle cx="12" cy="12" r="8"/><path d="M12 8v4.5l3 1.5"/>',
  eye: '<path d="M2.5 12S6 6.5 12 6.5 21.5 12 21.5 12 18 17.5 12 17.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.5"/>',
  clock: '<circle cx="12" cy="12" r="8"/><path d="M12 8v4l2.5 1.5"/>',
  engine: '<rect x="5" y="7" width="14" height="10" rx="2"/><path d="M9 7V5h6v2M9 17v2h6v-2"/>',
  check: '<path d="m5 12 4.5 4.5L19 7"/>',
  alert: '<path d="M12 4 3.5 19h17z"/><path d="M12 10v4M12 16.5h.01"/>',
  lock: '<rect x="6" y="11" width="12" height="9" rx="1.5"/><path d="M9 11V8a3 3 0 0 1 6 0v3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  info: '<circle cx="12" cy="12" r="8"/><path d="M12 11v5M12 8h.01"/>',
  collapse: '<path d="M15 6 9 12l6 6"/><path d="M19 5v14"/>'
};

function icon(name) {
  return `<span class="icon" aria-hidden="true"><svg viewBox="0 0 24 24">${ICONS[name] || ""}</svg></span>`;
}

function t(key) {
  return (state && state.messages && state.messages[key]) || key;
}

function call(method, params) {
  return new Promise((resolve, reject) => {
    if (typeof window.clamavQuery !== "function") {
      reject(new Error("bridge"));
      return;
    }
    window.clamavQuery({
      request: JSON.stringify({ method, params: params || {} }),
      persistent: false,
      onSuccess: (response) => {
        try {
          resolve(response ? JSON.parse(response) : {});
        } catch (error) {
          resolve({ raw: response });
        }
      },
      onFailure: (code, message) => reject(new Error(message || String(code)))
    });
  });
}

window.clamavReceive = (next) => {
  state = next;
  render();
};

window.clamavShowSection = (section) => {
  if (!state) {
    return;
  }
  state.section = section;
  render();
};

function scanForm() {
  const mode = document.querySelector("input[name=mode]:checked");
  const drive = document.getElementById("drive");
  const target = document.getElementById("target");
  const currentMode = mode ? mode.value : (state.mode || "folder");
  return {
    mode: currentMode,
    target: currentMode === "drive" && drive ? drive.value : (target ? target.value : state.target),
    extraTargets: state.extraTargets || [],
    maxFileSizeMb: Number(document.getElementById("limit") ? document.getElementById("limit").value : state.maxFileSizeMb || 0),
    action: document.getElementById("action") ? document.getElementById("action").value : state.action,
    exclusions: document.getElementById("exclusions") ? document.getElementById("exclusions").value : state.exclusions,
    useClamd: document.getElementById("clamd") ? document.getElementById("clamd").checked : !!state.useClamd
  };
}

function applyRailState() {
  document.getElementById("app").classList.toggle("rail-collapsed", railCollapsed);
}

function render() {
  if (!state) {
    return;
  }
  document.documentElement.lang = state.language || "es";
  document.documentElement.dataset.theme = state.theme === "light" ? "light" : "dark";
  document.getElementById("brand-sub").textContent = t("window.subtitle");
  document.getElementById("engine-status").textContent = state.engineStatus || "";
  document.getElementById("run-status").textContent = state.runStatus || "";
  document.getElementById("yara-status").textContent = state.yaraText || "";
  document.getElementById("busy-bar").hidden = !state.busy;
  const install = document.getElementById("install-clamav");
  install.hidden = !!state.engineFound;
  install.innerHTML = `${icon("alert")} ${t("button.installClamAv")}`;
  applyRailState();
  renderRail();
  const section = state.section || "home";
  sections.forEach((id) => {
    document.getElementById(id).hidden = id !== section;
  });
  const languageChanged = renderedLanguage !== state.language;
  const sectionChanged = renderedSection !== section;
  renderedLanguage = state.language;
  renderedSection = section;
  if (section === "home") {
    renderHome();
  } else {
    threatMapRequested = false;
    clearInterval(threatMapTimer);
    threatMapTimer = 0;
    stopGlobe();
  }
  if (section === "scan") renderScan(languageChanged || sectionChanged);
  if (section === "quarantine") renderQuarantine();
  if (section === "ports") renderPorts(languageChanged || sectionChanged);
  if (section === "protection") renderProtection(languageChanged || sectionChanged);
  if (section === "settings") renderSettings(languageChanged || sectionChanged);
  renderEngineWizard();
  if (sectionChanged) {
    const panel = document.getElementById(section);
    panel.classList.remove("enter");
    void panel.offsetWidth;
    panel.classList.add("enter");
  }
}

function renderRail() {
  const rail = document.getElementById("rail");
  const nav = document.getElementById("rail-nav");
  const toggle = document.getElementById("rail-toggle");
  rail.setAttribute("aria-label", t("ui.sections"));
  if (!nav.dataset.ready) {
    sections.forEach((id) => {
      const button = document.createElement("button");
      button.type = "button";
      button.dataset.section = id;
      button.addEventListener("click", () => call("setSection", { section: id }));
      nav.append(button);
    });
    toggle.addEventListener("click", () => {
      railCollapsed = !railCollapsed;
      localStorage.setItem("clamav.railCollapsed", railCollapsed ? "1" : "0");
      applyRailState();
      renderRail();
    });
    nav.dataset.ready = "1";
  }
  nav.querySelectorAll("button").forEach((button) => {
    const id = button.dataset.section;
    const label = t("section." + id);
    button.innerHTML = `${icon(sectionIcons[id])}<span>${label}</span>`;
    button.title = label;
    button.setAttribute("aria-label", label);
    if ((state.section || "home") === id) {
      button.setAttribute("aria-current", "page");
    } else {
      button.removeAttribute("aria-current");
    }
  });
  const toggleLabel = railCollapsed ? t("ui.expandMenu") : t("ui.collapseMenu");
  toggle.innerHTML = `${icon("collapse")}<span>${toggleLabel}</span>`;
  toggle.title = toggleLabel;
  toggle.setAttribute("aria-label", toggleLabel);
  toggle.setAttribute("aria-expanded", railCollapsed ? "false" : "true");
}

function pageHead(title, subtitle) {
  return `<div class="page-head"><h1>${title}</h1>${subtitle ? `<p>${subtitle}</p>` : ""}</div>`;
}

function tableOrEmpty(headers, rows, emptyText) {
  if (!rows) {
    return `<div class="card"><p class="empty">${escapeHtml(emptyText)}</p></div>`;
  }
  return `<div class="card table-wrap"><table><thead><tr>${headers.map((h) => `<th>${h}</th>`).join("")}</tr></thead><tbody>${rows}</tbody></table></div>`;
}

function bindRows(panel, onSelect) {
  panel.querySelectorAll("tbody tr").forEach((row) => {
    row.tabIndex = 0;
    row.onclick = () => onSelect(row);
    row.onkeydown = (event) => {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        onSelect(row);
      }
    };
  });
}

function renderHome() {
  const home = state.home || {};
  const panel = document.getElementById("home");
  const engineOk = !!home.engineFound;
  const sigMissing = !!home.signaturesMissing;
  const firewall = home.firewall || "";
  panel.innerHTML = `
    ${pageHead(t("section.home"))}
    <div class="board">
      <div class="status-grid">
        <div class="stat ${engineOk ? "ok" : "bad"}">
          <div class="icon-wrap">${icon("engine")}</div>
          <div><strong>${engineOk ? t("home.engineFound") : t("home.engineMissing")}</strong><span>${escapeHtml(state.engineStatus || "")}</span></div>
        </div>
        <button type="button" class="stat ${sigMissing ? "bad" : "ok"}" data-go="settings">
          <div class="icon-wrap">${icon("update")}</div>
          <div><strong>${escapeHtml(home.signatures || "")}</strong><span>${t("button.update")}</span></div>
        </button>
        <button type="button" class="stat" data-go="scan">
          <div class="icon-wrap">${icon("history")}</div>
          <div>${lastScanMarkup(home.lastScan)}</div>
        </button>
        <button type="button" class="stat ${(home.quarantine || 0) > 0 ? "warn" : "ok"}" data-go="quarantine">
          <div class="icon-wrap">${icon("archive")}</div>
          <div><strong>${escapeHtml(format(t("home.quarantine"), home.quarantine || 0))}</strong><span>${t("section.quarantine")}</span></div>
        </button>
        <button type="button" class="stat ${home.watch ? "ok" : ""}" data-go="protection">
          <div class="icon-wrap">${icon("eye")}</div>
          <div><strong>${home.watch ? t("home.watchOn") : t("home.watchOff")}</strong><span>${t("section.protection")}</span></div>
        </button>
        <button type="button" class="stat ${firewall === "READY" ? "ok" : firewall === "NEEDS_ADMIN" || firewall === "DISABLED" ? "warn" : "bad"}" data-go="ports">
          <div class="icon-wrap">${icon("lock")}</div>
          <div><strong>${escapeHtml(home.firewallText || "")}</strong><span>${t("section.ports")}</span></div>
        </button>
      </div>
    </div>
    <div class="actions">
      <button class="btn primary" id="quick" ${!state.engineFound || state.busy ? "disabled" : ""}>${icon("play")} ${t("home.quick")}</button>
      <button class="btn" id="full" ${!state.engineFound || state.busy ? "disabled" : ""}>${icon("scan")} ${t("home.full")}</button>
      <button class="btn" id="custom">${icon("folder")} ${t("home.custom")}</button>
      ${engineOk ? "" : `<button class="btn" id="home-install">${t("button.installClamAv")}</button>`}
    </div>
    ${threatMapMarkup()}`;
  panel.querySelector("#quick").onclick = () => call("quickScan");
  panel.querySelector("#full").onclick = () => call("fullScan");
  panel.querySelector("#custom").onclick = () => call("setSection", { section: "scan" });
  const homeInstall = panel.querySelector("#home-install");
  if (homeInstall) homeInstall.onclick = () => call("installClamAv");
  panel.querySelectorAll("[data-go]").forEach((item) => {
    item.onclick = () => call("setSection", { section: item.dataset.go });
  });
  mountThreatMap(panel);
}

function threatRows() {
  return (state.threats || []).map((row) =>
    `<tr data-index="${row.index}" class="${row.index === selectedThreat ? "selected" : ""}">
      <td>${escapeHtml(row.file)}</td><td>${escapeHtml(row.signature)}</td><td>${escapeHtml(row.context || "")}</td>
    </tr>`
  ).join("");
}

function renderScan(rebuild) {
  const panel = document.getElementById("scan");
  const hasThreats = (state.threats || []).length > 0;
  if (!rebuild && panel.dataset.ready === "1") {
    if (hasThreats !== !!panel.querySelector("tbody")) {
      renderScan(true);
      return;
    }
    refreshScanLive(panel);
    return;
  }
  const drives = (state.drives || []).map((drive) =>
    `<option value="${escapeAttr(drive)}" ${drive === state.target ? "selected" : ""}>${escapeHtml(drive)}</option>`
  ).join("");
  const warnings = (state.wildcardWarnings || []).join(", ");
  panel.innerHTML = `
    ${pageHead(t("section.scan"))}
    <div class="card grid-2">
      <div class="field">
        <label>${t("label.destination")}</label>
        <div class="modes">
          <label>${icon("folder")}<input type="radio" name="mode" value="folder" ${state.mode === "folder" ? "checked" : ""}> ${t("mode.folder")}</label>
          <label>${icon("file")}<input type="radio" name="mode" value="file" ${state.mode === "file" ? "checked" : ""}> ${t("mode.file")}</label>
          <label>${icon("drive")}<input type="radio" name="mode" value="drive" ${state.mode === "drive" ? "checked" : ""}> ${t("mode.drive")}</label>
        </div>
      </div>
      <div class="field">
        <label for="target">${t("label.path")}</label>
        <div class="row">
          <input id="target" type="text" value="${escapeAttr(state.target || "")}" ${state.mode === "drive" ? "hidden" : ""}>
          <select id="drive" ${state.mode === "drive" ? "" : "hidden"}>${drives}</select>
          <button class="btn" id="browse">${icon("folder")} ${t("action.browse")}</button>
        </div>
      </div>
      <div class="field">
        <label for="limit">${t("label.fileLimit")} (${t("unit.mb")})</label>
        <input id="limit" type="number" min="0" max="2048" value="${state.maxFileSizeMb || 0}">
        <span class="muted">${t("hint.defaultLimit")}. ${t("hint.sizeLimit")}</span>
      </div>
      <div class="field">
        <label for="action">${t("label.action")}</label>
        <select id="action">
          <option value="REPORT" ${state.action === "REPORT" ? "selected" : ""}>${t("action.report")}</option>
          <option value="QUARANTINE" ${state.action === "QUARANTINE" ? "selected" : ""}>${t("action.quarantine")}</option>
          <option value="DELETE" ${state.action === "DELETE" ? "selected" : ""}>${t("action.delete")}</option>
        </select>
      </div>
    </div>
    <div class="card field">
      <label for="exclusions">${t("label.exclusions")}</label>
      <textarea id="exclusions">${escapeHtml(state.exclusions || "")}</textarea>
      <span class="muted">${t("exclusion.hint")}</span>
      ${warnings ? `<span class="warn-text">${escapeHtml(format(t("exclusion.wildcard"), warnings))}</span>` : ""}
      <label ${state.clamdAvailable ? "" : "hidden"}><input id="clamd" type="checkbox" ${state.useClamd ? "checked" : ""}> ${t("clamd.use")}</label>
      <span class="muted" ${state.clamdAvailable && state.useClamd ? "" : "hidden"}>${t("clamd.limitHint")}</span>
    </div>
    <div class="actions">
      <button class="btn primary" id="start" ${state.busy || !state.engineFound || !state.signaturesReady ? "disabled" : ""}>${icon("play")} ${t("scan.start")}</button>
      <button class="btn" id="stop" ${state.busy ? "" : "disabled"}>${icon("stop")} ${t("scan.stop")}</button>
      <button class="btn" id="open-log">${icon("log")} ${t("button.log")}</button>
      <button class="btn" id="open-threat" ${selectedThreat < 0 ? "disabled" : ""} ${hasThreats ? "" : "hidden"}>${icon("folder")} ${t("button.openFolder")}</button>
      <button class="btn" id="restore-threat" ${threatHasQuarantine() ? "" : "disabled"} ${hasThreats ? "" : "hidden"}>${icon("restore")} ${t("button.restore")}</button>
      <button class="btn danger" id="delete-threat" ${threatHasQuarantine() ? "" : "disabled"} ${hasThreats ? "" : "hidden"}>${icon("trash")} ${t("button.deleteQuarantine")}</button>
    </div>
    ${tableOrEmpty([t("table.file"), t("table.detection"), t("table.context")], threatRows(), t("scan.emptyThreats"))}
    <pre class="log">${escapeHtml((state.log || []).join("\n") || t("log.placeholder"))}</pre>`;
  panel.querySelectorAll("input[name=mode]").forEach((input) => {
    input.onchange = () => call("saveScanForm", scanForm());
  });
  panel.querySelector("#browse").onclick = () => call("saveScanForm", scanForm()).then(() => call("browse"));
  panel.querySelector("#start").onclick = () => call("startScan", scanForm());
  panel.querySelector("#stop").onclick = () => call("stop");
  panel.querySelector("#open-log").onclick = () => call("openLog");
  panel.querySelector("#open-threat").onclick = () => call("openThreat", { index: selectedThreat });
  panel.querySelector("#restore-threat").onclick = () => call("restoreThreat", { index: selectedThreat });
  panel.querySelector("#delete-threat").onclick = () => call("deleteThreat", { index: selectedThreat });
  bindThreatRows(panel);
  panel.dataset.ready = "1";
}

function refreshScanLive(panel) {
  const start = panel.querySelector("#start");
  const stop = panel.querySelector("#stop");
  if (start) start.disabled = state.busy || !state.engineFound || !state.signaturesReady;
  if (stop) stop.disabled = !state.busy;
  const body = panel.querySelector("tbody");
  if (body) {
    body.innerHTML = threatRows();
    bindThreatRows(panel);
  }
  const log = panel.querySelector(".log");
  if (log) log.textContent = (state.log || []).join("\n") || t("log.placeholder");
  const openThreat = panel.querySelector("#open-threat");
  const restoreThreat = panel.querySelector("#restore-threat");
  const deleteThreat = panel.querySelector("#delete-threat");
  if (openThreat) openThreat.disabled = selectedThreat < 0;
  if (restoreThreat) restoreThreat.disabled = !threatHasQuarantine();
  if (deleteThreat) deleteThreat.disabled = !threatHasQuarantine();
}

function bindThreatRows(panel) {
  bindRows(panel, (row) => {
    selectedThreat = Number(row.dataset.index);
    refreshScanLive(panel);
  });
}

function threatHasQuarantine() {
  const row = (state.threats || []).find((item) => item.index === selectedThreat);
  return !!(row && row.quarantineId);
}

function renderQuarantine() {
  const panel = document.getElementById("quarantine");
  const items = state.quarantine || [];
  const rows = items.map((item) =>
    `<tr data-id="${escapeAttr(item.id)}" class="${item.id === selectedQuarantine ? "selected" : ""}">
      <td>${escapeHtml(item.original)}</td><td>${escapeHtml(item.stored)}</td><td>${escapeHtml(item.signature)}</td>
    </tr>`
  ).join("");
  panel.innerHTML = `
    ${pageHead(t("section.quarantine"), format(t("home.quarantine"), items.length))}
    <div class="actions">
      <button class="btn" id="restore" ${selectedQuarantine ? "" : "disabled"}>${icon("restore")} ${t("button.restore")}</button>
      <button class="btn danger" id="delete" ${selectedQuarantine ? "" : "disabled"}>${icon("trash")} ${t("action.delete")}</button>
      <button class="btn" id="open">${icon("folder")} ${t("button.openFolder")}</button>
    </div>
    ${tableOrEmpty([t("table.original"), t("table.stored"), t("table.detection")], rows, t("quarantine.empty"))}`;
  bindRows(panel, (row) => {
    selectedQuarantine = row.dataset.id;
    renderQuarantine();
  });
  panel.querySelector("#restore").onclick = () => call("quarantineRestore", { id: selectedQuarantine });
  panel.querySelector("#delete").onclick = () => call("quarantineDelete", { id: selectedQuarantine });
  panel.querySelector("#open").onclick = () => call("openQuarantine");
}

function portFormValues(panel) {
  return {
    name: panel.querySelector("#port-name") ? panel.querySelector("#port-name").value : "",
    portFrom: panel.querySelector("#port-from") ? panel.querySelector("#port-from").value : "",
    portTo: panel.querySelector("#port-to") ? panel.querySelector("#port-to").value : "",
    protocol: panel.querySelector("#port-protocol") ? panel.querySelector("#port-protocol").value : "TCP",
    action: panel.querySelector("#port-action") ? panel.querySelector("#port-action").value : "ALLOW"
  };
}

function renderPorts(rebuild) {
  const panel = document.getElementById("ports");
  if (!rebuild && panel.dataset.ready === "1" && panel.contains(document.activeElement)) {
    return;
  }
  const saved = panel.dataset.ready === "1" ? portFormValues(panel) : null;
  const items = state.ports || [];
  const rows = items.map((item) =>
    `<tr data-index="${item.index}" data-removable="${item.removable}" class="${item.index === selectedPort ? "selected" : ""}">
      <td>${escapeHtml(item.name)}</td><td>${escapeHtml(item.port)}</td><td>${escapeHtml(item.protocol)}</td><td>${escapeHtml(item.action)}</td>
    </tr>`
  ).join("");
  const ready = state.portsStatus === "READY";
  const emptyText = ready ? t("ports.empty") : t("ports.pending");
  panel.innerHTML = `
    ${pageHead(t("section.ports"), state.portsMessage || "")}
    ${tableOrEmpty([t("ports.column.name"), t("ports.column.port"), t("ports.column.protocol"), t("ports.column.action")], rows, emptyText)}
    <div class="card grid-2">
      <div class="field"><label for="port-name">${t("ports.form.name")}</label><input id="port-name" type="text" value="${escapeAttr(saved ? saved.name : "")}"></div>
      <div class="field"><label for="port-from">${t("ports.form.portFrom")}</label><input id="port-from" type="text" inputmode="numeric" value="${escapeAttr(saved ? saved.portFrom : "")}"></div>
      <div class="field"><label for="port-to">${t("ports.form.portTo")}</label><input id="port-to" type="text" inputmode="numeric" value="${escapeAttr(saved ? saved.portTo : "")}"></div>
      <div class="field"><label for="port-protocol">${t("ports.form.protocol")}</label>
        <select id="port-protocol">
          <option value="TCP" ${!saved || saved.protocol === "TCP" ? "selected" : ""}>${t("ports.protocol.tcp")}</option>
          <option value="UDP" ${saved && saved.protocol === "UDP" ? "selected" : ""}>${t("ports.protocol.udp")}</option>
          <option value="BOTH" ${saved && saved.protocol === "BOTH" ? "selected" : ""}>${t("ports.protocol.both")}</option>
        </select>
      </div>
      <div class="field"><label for="port-action">${t("ports.form.action")}</label>
        <select id="port-action">
          <option value="ALLOW" ${!saved || saved.action === "ALLOW" ? "selected" : ""}>${t("ports.allow")}</option>
          <option value="BLOCK" ${saved && saved.action === "BLOCK" ? "selected" : ""}>${t("ports.block")}</option>
        </select>
      </div>
    </div>
    <div class="actions">
      <button class="btn primary" id="add" ${ready ? "" : "disabled"}>${icon("plus")} ${t("ports.add")}</button>
      <button class="btn" id="remove" ${ready && selectedPort >= 0 && selectedPortRemovable() ? "" : "disabled"}>${icon("trash")} ${t("ports.remove")}</button>
      <button class="btn" id="retry" ${state.portsStatus === "NEEDS_ADMIN" ? "" : "hidden"}>${icon("lock")} ${t("ports.retryAdmin")}</button>
    </div>`;
  bindRows(panel, (row) => {
    selectedPort = Number(row.dataset.index);
    renderPorts(true);
  });
  panel.querySelector("#add").onclick = () => call("portsAdd", portFormValues(panel));
  panel.querySelector("#remove").onclick = () => call("portsRemove", { index: selectedPort });
  panel.querySelector("#retry").onclick = () => call("portsRetryAdmin");
  panel.dataset.ready = "1";
}

function selectedPortRemovable() {
  const row = (state.ports || []).find((item) => item.index === selectedPort);
  return !!(row && row.removable);
}

function renderProtection(rebuild) {
  const panel = document.getElementById("protection");
  if (!rebuild && panel.dataset.ready === "1") {
    const status = panel.querySelector("[data-watch]");
    if (status) {
      status.textContent = state.watchStatus || "";
      status.hidden = !state.watchStatus;
    }
    const watch = panel.querySelector("#watch");
    const stopWatch = panel.querySelector("#stop-watch");
    if (watch) watch.disabled = state.watching || state.busy;
    if (stopWatch) stopWatch.disabled = !state.watching;
    return;
  }
  const schedule = state.schedule || { enabled: false, target: "", dailyTime: "09:00" };
  panel.innerHTML = `
    ${pageHead(t("section.protection"), state.onAccess || "")}
    <p class="muted" data-watch ${state.watchStatus ? "" : "hidden"}>${escapeHtml(state.watchStatus || "")}</p>
    <div class="actions">
      <button class="btn primary" id="watch" ${state.watching || state.busy ? "disabled" : ""}>${icon("eye")} ${t("button.watch")}</button>
      <button class="btn" id="stop-watch" ${state.watching ? "" : "disabled"}>${icon("stop")} ${t("button.stopWatch")}</button>
      <button class="btn" id="rootkits" ${state.rkhunter && !state.busy ? "" : "hidden"}>${icon("alert")} ${t("button.rootkits")}</button>
      <button class="btn" id="audit" ${state.lynis && !state.busy ? "" : "hidden"}>${icon("check")} ${t("button.audit")}</button>
    </div>
    <div class="card stack">
      <h2>${icon("clock")} ${t("schedule.title")}</h2>
      <div class="field"><label for="schedule-target">${t("label.destination")}</label>
        <div class="row">
          <input id="schedule-target" type="text" value="${escapeAttr(schedule.target || "")}">
          <button class="btn" id="schedule-browse">${icon("folder")} ${t("action.browseEllipsis")}</button>
        </div>
      </div>
      <div class="field"><label for="schedule-time">${t("label.time")}</label><input id="schedule-time" type="text" value="${escapeAttr(schedule.dailyTime || "09:00")}"></div>
      <label class="choice"><input id="schedule-enabled" type="checkbox" ${schedule.enabled ? "checked" : ""}> ${t("schedule.daily")}</label>
      <div class="actions"><button class="btn primary" id="save-schedule">${icon("clock")} ${t("button.schedule")}</button></div>
    </div>`;
  panel.querySelector("#watch").onclick = () => call("saveScanForm", scanForm()).then(() => call("watchStart"));
  panel.querySelector("#stop-watch").onclick = () => call("watchStop");
  panel.querySelector("#rootkits").onclick = () => call("rootkitCheck");
  panel.querySelector("#audit").onclick = () => call("auditCheck");
  panel.querySelector("#schedule-browse").onclick = async () => {
    const result = await call("chooseTarget");
    if (result.path) {
      panel.querySelector("#schedule-target").value = result.path;
    }
  };
  panel.querySelector("#save-schedule").onclick = () => call("saveSchedule", {
    enabled: panel.querySelector("#schedule-enabled").checked,
    target: panel.querySelector("#schedule-target").value,
    dailyTime: panel.querySelector("#schedule-time").value
  });
  panel.dataset.ready = "1";
}

function renderSettings(rebuild) {
  const panel = document.getElementById("settings");
  if (!rebuild && panel.dataset.ready === "1") {
    const update = panel.querySelector("#update");
    const stop = panel.querySelector("#stop");
    if (update) update.disabled = !state.canUpdate || state.busy;
    if (stop) {
      stop.hidden = !state.busy;
      stop.disabled = !state.busy;
    }
    const radarStatus = panel.querySelector("#radar-status");
    const radarClear = panel.querySelector("#radar-clear");
    if (radarStatus) radarStatus.textContent = radarStatusText();
    if (radarClear) radarClear.hidden = !threatMap().tokenSaved;
    const abuseStatus = panel.querySelector("#abuse-status");
    const abuseClear = panel.querySelector("#abuse-clear");
    if (abuseStatus) abuseStatus.textContent = abuseStatusText();
    if (abuseClear) abuseClear.hidden = !abuseCh().keySaved;
    return;
  }
  const languages = (state.languages || []).map((item) =>
    `<option value="${escapeAttr(item.tag)}" ${item.tag === state.language ? "selected" : ""}>${escapeHtml(item.name)}</option>`
  ).join("");
  panel.innerHTML = `
    ${pageHead(t("section.settings"))}
    <div class="card grid-2">
      <div class="field"><label for="language">${t("settings.language")}</label><select id="language">${languages}</select></div>
      <div class="field"><label for="theme">${t("settings.theme")}</label>
        <select id="theme">
          <option value="light" ${state.themeChoice === "light" ? "selected" : ""}>${t("theme.light")}</option>
          <option value="dark" ${state.themeChoice === "dark" ? "selected" : ""}>${t("theme.dark")}</option>
          <option value="system" ${state.themeChoice === "system" ? "selected" : ""}>${t("theme.system")}</option>
        </select>
      </div>
    </div>
    <label class="choice"><input id="autoupdate" type="checkbox" ${state.autoUpdate ? "checked" : ""}> ${t("settings.autoUpdate")}</label>
    <div class="card radar-card">
      <div class="field">
        <label for="radar-token">${t("settings.radarToken")}</label>
        <input id="radar-token" type="password" autocomplete="off" spellcheck="false">
      </div>
      <p class="muted" id="radar-status">${radarStatusText()}</p>
      <p class="muted">${t("settings.radarHint")}</p>
      <div class="actions">
        <button class="btn primary" id="radar-save" type="button">${t("settings.radarSave")}</button>
        <button class="btn" id="radar-clear" type="button" ${threatMap().tokenSaved ? "" : "hidden"}>${t("settings.radarClear")}</button>
        <button class="btn ghost" id="radar-help" type="button">${t("settings.radarCreate")}</button>
      </div>
    </div>
    <div class="card radar-card">
      <div class="field">
        <label for="abuse-key">${t("settings.abuseKey")}</label>
        <input id="abuse-key" type="password" autocomplete="off" spellcheck="false">
      </div>
      <p class="muted" id="abuse-status">${abuseStatusText()}</p>
      <p class="muted">${t("settings.abuseHint")}</p>
      <div class="actions">
        <button class="btn primary" id="abuse-save" type="button">${t("settings.abuseSave")}</button>
        <button class="btn" id="abuse-clear" type="button" ${abuseCh().keySaved ? "" : "hidden"}>${t("settings.abuseClear")}</button>
        <button class="btn ghost" id="abuse-help" type="button">${t("settings.abuseCreate")}</button>
      </div>
    </div>
    <div class="actions">
      ${state.engineFound ? "" : `<button class="btn primary" id="settings-install">${t("button.installClamAv")}</button>`}
      ${engineWizard().updateAvailable ? `<button class="btn" id="settings-engine-update">${t("button.updateEngine")}</button>` : ""}
      <button class="btn primary" id="update" ${state.canUpdate && !state.busy ? "" : "disabled"}>${icon("update")} ${t("button.update")}</button>
      <button class="btn" id="extra" ${state.fangfrisch && !state.busy ? "" : "hidden"}>${icon("update")} ${t("button.extraUpdate")}</button>
      <button class="btn" id="rules">${icon("file")} ${t("button.rules")}</button>
      <button class="btn" id="data">${icon("folder")} ${t("button.data")}</button>
      <button class="btn" id="history">${icon("history")} ${t("button.history")}</button>
      <button class="btn" id="about">${icon("info")} ${t("button.about")}</button>
      <button class="btn" id="stop" ${state.busy ? "" : "hidden"}>${icon("stop")} ${t("scan.stop")}</button>
    </div>
    <div class="history-list" id="history-list" ${historyOpen ? "" : "hidden"}></div>`;
  const settingsInstall = panel.querySelector("#settings-install");
  if (settingsInstall) settingsInstall.onclick = () => call("installClamAv");
  const settingsEngineUpdate = panel.querySelector("#settings-engine-update");
  if (settingsEngineUpdate) settingsEngineUpdate.onclick = () => call("updateEngine");
  panel.querySelector("#language").onchange = (event) => call("setLanguage", { language: event.target.value });
  panel.querySelector("#theme").onchange = (event) => call("setTheme", { theme: event.target.value });
  panel.querySelector("#autoupdate").onchange = (event) => call("setAutoUpdate", { enabled: event.target.checked });
  panel.querySelector("#radar-save").onclick = () => {
    const token = panel.querySelector("#radar-token").value;
    call("setRadarToken", { token }).then(() => {
      const field = document.getElementById("radar-token");
      if (field) field.value = "";
    });
  };
  panel.querySelector("#radar-clear").onclick = () => call("clearRadarToken");
  panel.querySelector("#radar-help").onclick = () => call("openThreatSource", { source: "token" });
  panel.querySelector("#abuse-save").onclick = () => {
    const key = panel.querySelector("#abuse-key").value;
    call("setAbuseChKey", { key }).then(() => {
      const field = document.getElementById("abuse-key");
      if (field) field.value = "";
    });
  };
  panel.querySelector("#abuse-clear").onclick = () => call("clearAbuseChKey");
  panel.querySelector("#abuse-help").onclick = () => call("openThreatSource", { source: "abusech" });
  panel.querySelector("#update").onclick = () => call("updateSignatures");
  panel.querySelector("#extra").onclick = () => call("extraUpdate");
  panel.querySelector("#rules").onclick = () => call("openRules");
  panel.querySelector("#data").onclick = () => call("openData");
  panel.querySelector("#about").onclick = () => call("about");
  panel.querySelector("#stop").onclick = () => call("stop");
  panel.querySelector("#history").onclick = async () => {
    const result = await call("history");
    const list = panel.querySelector("#history-list");
    list.hidden = false;
    historyOpen = true;
    list.replaceChildren();
    (result.records || []).forEach((record) => {
      const button = document.createElement("button");
      button.className = "btn";
      button.type = "button";
      button.innerHTML = `${icon("log")} ${escapeHtml(record.label)}`;
      button.onclick = () => call("loadHistory", { logFile: record.logFile });
      list.append(button);
    });
  };
  panel.dataset.ready = "1";
}

function threatMap() {
  return (state && state.threatMap) || {};
}

function radarStatusText() {
  const map = threatMap();
  if (map.notice === "token") return t("settings.radarRejected");
  return map.tokenSaved ? t("settings.radarSaved") : t("settings.radarMissing");
}

function abuseCh() {
  return (state && state.abuseCh) || {};
}

function abuseStatusText() {
  const abuse = abuseCh();
  if (abuse.keyRejected) return t("settings.abuseRejected");
  return abuse.keySaved ? t("settings.abuseSaved") : t("settings.abuseMissing");
}

function threatMapMarkup() {
  const map = threatMap();
  const radar = map.source === "cloudflare";
  const source = map.source === "mirage" ? "mirage" : map.source === "cloudflare" ? "cloudflare" : "";
  const notice = map.notice === "token" ? t("settings.radarRejected")
    : map.notice === "stale" ? t("home.activityStale")
    : map.notice === "offline" ? t("home.activityOffline")
    : "";
  const summary = !(map.arcs || []).length
    ? `<p>${t("home.activityEmpty")}</p>`
    : radar
      ? `<p class="activity-total">${escapeHtml(format(t("home.activityUpdated"), formatWhen(map.updated)))}</p>`
      : `<p class="activity-total">${escapeHtml(format(t("home.activityEvents"), formatCount(map.events)))}</p>
         <p>${escapeHtml(format(t("home.activityUpdated"), formatWhen(map.updated)))}</p>`;
  return `
    <section class="card activity" aria-label="${escapeAttr(t("home.activity"))}">
      <div class="globe-wrap">
        <canvas id="globe" class="globe" width="360" height="360"></canvas>
      </div>
      <div class="activity-copy">
        <h2>${t("home.activity")}</h2>
        ${summary}
        ${notice ? `<p class="warn-text">${escapeHtml(notice)}</p>` : ""}
        ${(map.origins || []).length ? `<p class="activity-places"><span>${t("home.activityOrigins")}</span> ${escapeHtml(compactPlaces(map.origins, radar))}</p>` : ""}
        ${radar && (map.targets || []).length ? `<p class="activity-places"><span>${t("home.activityTargets")}</span> ${escapeHtml(compactPlaces(map.targets, true))}</p>` : ""}
        <p class="muted activity-note">${t("home.activityLead")}</p>
        <p class="activity-credit">
          ${source ? `<button type="button" class="linkish" id="threat-source">${source === "mirage" ? t("home.activityMirage") : t("home.activityRadar")}</button>` : ""}
          <span>${t("home.activityEarth")}</span>
        </p>
      </div>
    </section>`;
}

function placeBlock(titleKey, items, radar) {
  if (!items || !items.length) return "";
  const rows = items.map((item) => {
    const value = radar
      ? format(t("home.activityShare"), Number(item.value || 0).toFixed(1))
      : formatCount(item.value);
    return `<li><span>${escapeHtml(regionName(item.code, item.name))}</span><strong>${escapeHtml(value)}</strong></li>`;
  }).join("");
  return `<div class="activity-list"><h3>${t(titleKey)}</h3><ul>${rows}</ul></div>`;
}

function compactPlaces(items, radar) {
  return (items || []).slice(0, 3).map((item) => {
    const value = radar
      ? format(t("home.activityShare"), Number(item.value || 0).toFixed(1))
      : formatCount(item.value);
    return `${regionName(item.code, item.name)} ${value}`;
  }).join(" · ");
}

function mountThreatMap(panel) {
  const source = panel.querySelector("#threat-source");
  if (source) {
    source.onclick = () => call("openThreatSource", { source: threatMap().source });
  }
  startGlobe();
  if (!threatMapRequested) {
    threatMapRequested = true;
    call("refreshThreatMap", { force: false }).catch(() => {});
    clearInterval(threatMapTimer);
    threatMapTimer = setInterval(() => {
      if ((state.section || "home") === "home") {
        call("refreshThreatMap", { force: false }).catch(() => {});
      }
    }, 5 * 60 * 1000);
  }
}

function regionName(code, fallback) {
  if (!code) return fallback || "";
  try {
    return new Intl.DisplayNames([state.language || "es"], { type: "region" }).of(code) || fallback || code;
  } catch (error) {
    return fallback || code;
  }
}

function formatCount(value) {
  const number = Number(value || 0);
  try {
    return new Intl.NumberFormat(state.language || "es").format(number);
  } catch (error) {
    return String(number);
  }
}

function formatWhen(value) {
  if (!value) return "";
  const normalized = String(value).replace(/(\.\d{3})\d+/, "$1");
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) return value;
  try {
    return new Intl.DateTimeFormat(state.language || "es", { dateStyle: "medium", timeStyle: "short" }).format(date);
  } catch (error) {
    return value;
  }
}

function lastScanMarkup(scan) {
  if (!scan) {
    return `<strong>${t("home.lastScanNone")}</strong><span>${t("section.scan")}</span>`;
  }
  if (typeof scan === "string") {
    return `<strong>${escapeHtml(format(t("home.lastScan"), scan))}</strong><span>${t("section.scan")}</span>`;
  }
  const when = formatWhen(scan.at);
  const threats = format(t("home.lastScanThreats"), scan.threats || 0);
  const places = shortTargets(scan.targets);
  return `<strong>${escapeHtml(when || t("home.lastScanNone"))}</strong><span>${escapeHtml(places ? threats + " · " + places : threats)}</span>`;
}

function shortTargets(targets) {
  return String(targets || "").split(/\s*,\s*/).filter(Boolean).map((path) => {
    const parts = path.split(/[\\/]/).filter(Boolean);
    return parts.length ? parts[parts.length - 1] : path;
  }).join(", ");
}

function format(template, value) {
  return String(template).replace("{0}", String(value));
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (ch) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  }[ch]));
}

function escapeAttr(value) {
  return escapeHtml(value);
}

const GLOBE_TILT = 0.41;
let earthPixels = null;
let earthWidth = 0;
let earthHeight = 0;
let earthFailed = false;

function stopGlobe() {
  if (globeFrame) {
    cancelAnimationFrame(globeFrame);
    globeFrame = 0;
  }
}

function startGlobe() {
  stopGlobe();
  const canvas = document.getElementById("globe");
  if (!canvas) return;
  const wrap = canvas.parentElement;
  wrap.onpointerenter = () => { globeHover = true; };
  wrap.onpointerleave = () => { globeHover = false; };
  canvas.onclick = () => { globePinned = !globePinned; };
  loadEarth();
  const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  let last = performance.now();
  const tick = (now) => {
    const canvasNow = document.getElementById("globe");
    if (!canvasNow || (state && state.section && state.section !== "home")) {
      globeFrame = 0;
      return;
    }
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    if (!reduce && !globeHover && !globePinned) {
      globeAngle += dt * 0.18;
    }
    drawGlobe(canvasNow, now);
    globeFrame = requestAnimationFrame(tick);
  };
  globeFrame = requestAnimationFrame(tick);
}

function loadEarth() {
  if (earthPixels || earthFailed || loadEarth.pending) return;
  loadEarth.pending = true;
  const image = new Image();
  image.onload = () => {
    try {
      const sheet = document.createElement("canvas");
      sheet.width = image.width;
      sheet.height = image.height;
      const sheetCtx = sheet.getContext("2d");
      sheetCtx.drawImage(image, 0, 0);
      const pixels = sheetCtx.getImageData(0, 0, sheet.width, sheet.height);
      earthPixels = pixels.data;
      earthWidth = sheet.width;
      earthHeight = sheet.height;
    } catch (error) {
      earthFailed = true;
    }
    loadEarth.pending = false;
  };
  image.onerror = () => {
    earthFailed = true;
    loadEarth.pending = false;
  };
  image.src = window.CLAMAV_EARTH || "earth.jpg";
}

function drawGlobe(canvas, now) {
  const ctx = canvas.getContext("2d");
  const size = canvas.width;
  const cx = size / 2;
  const cy = size / 2;
  const radius = size * 0.40;
  ctx.clearRect(0, 0, size, size);

  const halo = ctx.createRadialGradient(cx, cy, radius * 0.72, cx, cy, radius * 1.22);
  halo.addColorStop(0, "rgba(90, 170, 255, 0)");
  halo.addColorStop(0.72, "rgba(110, 186, 255, 0.10)");
  halo.addColorStop(0.86, "rgba(150, 210, 255, 0.42)");
  halo.addColorStop(1, "rgba(150, 210, 255, 0)");
  ctx.fillStyle = halo;
  ctx.beginPath();
  ctx.arc(cx, cy, radius * 1.22, 0, Math.PI * 2);
  ctx.fill();

  if (earthPixels) {
    paintEarth(ctx, cx, cy, radius);
  } else {
    const ocean = ctx.createRadialGradient(cx - radius * 0.35, cy - radius * 0.4, radius * 0.1, cx, cy, radius);
    ocean.addColorStop(0, "#4d86b5");
    ocean.addColorStop(1, "#071526");
    ctx.fillStyle = ocean;
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.fill();
  }

  ctx.save();
  ctx.beginPath();
  ctx.arc(cx, cy, radius, 0, Math.PI * 2);
  ctx.clip();
  drawArcs(ctx, cx, cy, radius, now);
  ctx.restore();

  const rim = ctx.createRadialGradient(cx, cy, radius * 0.78, cx, cy, radius);
  rim.addColorStop(0, "rgba(180, 220, 255, 0)");
  rim.addColorStop(1, "rgba(170, 214, 255, 0.28)");
  ctx.fillStyle = rim;
  ctx.beginPath();
  ctx.arc(cx, cy, radius, 0, Math.PI * 2);
  ctx.fill();
}

function paintEarth(ctx, cx, cy, radius) {
  const size = ctx.canvas.width;
  const frame = ctx.createImageData(size, size);
  const out = frame.data;
  const lightX = -0.42;
  const lightY = 0.28;
  const lightZ = 0.86;
  const minX = Math.max(0, Math.floor(cx - radius - 1));
  const maxX = Math.min(size - 1, Math.ceil(cx + radius + 1));
  const minY = Math.max(0, Math.floor(cy - radius - 1));
  const maxY = Math.min(size - 1, Math.ceil(cy + radius + 1));
  for (let y = minY; y <= maxY; y += 1) {
    for (let x = minX; x <= maxX; x += 1) {
      const nx = (x + 0.5 - cx) / radius;
      const ny = (cy - (y + 0.5)) / radius;
      const rr = nx * nx + ny * ny;
      if (rr > 1) continue;
      const nz = Math.sqrt(1 - rr);
      const sample = sampleEarth(nx, ny, nz);
      const diffuse = Math.max(0, nx * lightX + ny * lightY + nz * lightZ);
      const day = 0.16 + diffuse * 0.92;
      const ocean = sample.b > sample.r + 12 && sample.b > sample.g;
      const specular = ocean ? Math.pow(diffuse, 18) * 0.55 : Math.pow(diffuse, 28) * 0.12;
      const night = diffuse < 0.08 ? (0.08 - diffuse) * 1.4 : 0;
      const index = (y * size + x) * 4;
      out[index] = Math.min(255, sample.r * day + specular * 255 + night * 18);
      out[index + 1] = Math.min(255, sample.g * day + specular * 230 + night * 28);
      out[index + 2] = Math.min(255, sample.b * day + specular * 210 + night * 48);
      out[index + 3] = 255;
    }
  }
  ctx.putImageData(frame, 0, 0);
}

function sampleEarth(nx, ny, nz) {
  const unhit = untilt(nx, ny, nz);
  const lat = Math.asin(Math.max(-1, Math.min(1, unhit.y)));
  const lon = Math.atan2(unhit.x, unhit.z) - globeAngle;
  let u = lon / (Math.PI * 2) + 0.5;
  u -= Math.floor(u);
  const v = 0.5 - lat / Math.PI;
  const px = Math.min(earthWidth - 1, Math.max(0, Math.floor(u * earthWidth)));
  const py = Math.min(earthHeight - 1, Math.max(0, Math.floor(v * earthHeight)));
  const index = (py * earthWidth + px) * 4;
  return { r: earthPixels[index], g: earthPixels[index + 1], b: earthPixels[index + 2] };
}

function untilt(x, y, z) {
  const cos = Math.cos(-GLOBE_TILT);
  const sin = Math.sin(-GLOBE_TILT);
  return { x, y: y * cos - z * sin, z: y * sin + z * cos };
}

function drawArcs(ctx, cx, cy, radius, now) {
  const arcs = threatMap().arcs || [];
  arcs.forEach((arc, index) => {
    const points = [];
    for (let step = 0; step <= 28; step += 1) {
      const t = step / 28;
      const lat = arc.originLat + (arc.targetLat - arc.originLat) * t;
      const lon = arc.originLon + shortestLon(arc.originLon, arc.targetLon) * t;
      const lift = 1 + Math.sin(Math.PI * t) * 0.18;
      const projected = project(lat, lon, cx, cy, radius, lift);
      if (projected) points.push(projected);
    }
    if (points.length < 2) return;
    ctx.strokeStyle = "rgba(225, 46, 57, 0.82)";
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.moveTo(points[0].x, points[0].y);
    for (let i = 1; i < points.length; i += 1) ctx.lineTo(points[i].x, points[i].y);
    ctx.stroke();
    const travel = ((now / 1400) + index * 0.17) % 1;
    const pulse = points[Math.min(points.length - 1, Math.floor(travel * (points.length - 1)))];
    ctx.fillStyle = "#ff6b73";
    ctx.beginPath();
    ctx.arc(pulse.x, pulse.y, 3.2, 0, Math.PI * 2);
    ctx.fill();
    const start = project(arc.originLat, arc.originLon, cx, cy, radius);
    const end = project(arc.targetLat, arc.targetLon, cx, cy, radius);
    if (start) dot(ctx, start, "#ffd0d3");
    if (end) dot(ctx, end, "#e12e39");
  });
}

function dot(ctx, point, color) {
  ctx.fillStyle = color;
  ctx.beginPath();
  ctx.arc(point.x, point.y, 3, 0, Math.PI * 2);
  ctx.fill();
}

function samplesForLat(lat) {
  const line = [];
  for (let lon = -180; lon <= 180; lon += 6) line.push([lon, lat]);
  return line;
}

function strokeProjected(ctx, cx, cy, radius, line) {
  ctx.beginPath();
  let drawing = false;
  for (const point of line) {
    const projected = project(point[1], point[0], cx, cy, radius);
    if (!projected) {
      drawing = false;
      continue;
    }
    if (!drawing) {
      ctx.moveTo(projected.x, projected.y);
      drawing = true;
    } else {
      ctx.lineTo(projected.x, projected.y);
    }
  }
  ctx.stroke();
}

function project(lat, lon, cx, cy, radius, lift) {
  const scale = lift || 1;
  const phi = lat * Math.PI / 180;
  const lambda = lon * Math.PI / 180 + globeAngle;
  const x = Math.cos(phi) * Math.sin(lambda);
  const y0 = Math.sin(phi);
  const z0 = Math.cos(phi) * Math.cos(lambda);
  const cos = Math.cos(GLOBE_TILT);
  const sin = Math.sin(GLOBE_TILT);
  const y = y0 * cos - z0 * sin;
  const z = y0 * sin + z0 * cos;
  if (z < -0.02) return null;
  return { x: cx + x * radius * scale, y: cy - y * radius * scale };
}

function shortestLon(from, to) {
  let delta = to - from;
  while (delta > 180) delta -= 360;
  while (delta < -180) delta += 360;
  return delta;
}

document.getElementById("install-clamav").onclick = () => call("installClamAv");
applyRailState();

function engineWizard() {
  return state.engineWizard || {};
}

function renderEngineWizard() {
  const wizard = document.getElementById("engine-wizard");
  const info = engineWizard();
  if (!info.open) {
    wizard.hidden = true;
    wizard.innerHTML = "";
    return;
  }
  const step = info.step || "confirm";
  let body = "";
  if (step === "found") {
    body = `<p>${t("wizard.found")}</p>`;
  } else if (step === "progress") {
    body = `<p>${t("wizard.progress")}</p><div class="wizard-bar"><span style="width:${Number(info.progress) || 0}%"></span></div>`;
  } else if (step === "done") {
    body = `<p>${t("wizard.done")}</p>`;
  } else if (step === "error") {
    body = `<p>${escapeHtml(info.error || t("wizard.errorDownload"))}</p>`;
  } else if (step === "update") {
    const version = info.latestVersion ? ` ${escapeHtml(info.latestVersion)}` : "";
    body = `<p>${t("wizard.updateConfirm")}${version}</p>`;
    if (info.error) body += `<p>${escapeHtml(info.error)}</p>`;
  } else {
    const version = info.latestVersion ? ` ${escapeHtml(info.latestVersion)}` : "";
    body = `<p>${t("wizard.missing")}</p><p>${t("wizard.confirm")}${version}</p>`;
    if (info.error) body += `<p>${escapeHtml(info.error)}</p>`;
  }
  const actions = step === "progress"
    ? `<button class="btn" id="wizard-cancel">${t("wizard.cancel")}</button>`
    : step === "found" || step === "done"
      ? `<button class="btn primary" id="wizard-close">${t("wizard.continue")}</button>${step === "done" ? `<button class="btn" id="wizard-signatures">${t("button.update")}</button>` : ""}`
      : `<button class="btn primary" id="wizard-install">${step === "update" || (step === "error" && info.privateCopy) ? t("button.updateEngine") : t("wizard.install")}</button><button class="btn" id="wizard-close">${t("wizard.close")}</button>`;
  wizard.hidden = false;
  wizard.innerHTML = `<div class="wizard-card"><h2>${t("wizard.title")}</h2>${body}<div class="actions">${actions}</div></div>`;
  const close = wizard.querySelector("#wizard-close");
  if (close) close.onclick = () => call("closeEngineWizard");
  const install = wizard.querySelector("#wizard-install");
  if (install) install.onclick = () => call("confirmEngineInstall");
  const cancel = wizard.querySelector("#wizard-cancel");
  if (cancel) cancel.onclick = () => call("cancelEngineInstall");
  const signatures = wizard.querySelector("#wizard-signatures");
  if (signatures) signatures.onclick = () => call("updateSignatures");
}

function boot() {
  call("bootstrap").then((next) => {
    state = next;
    render();
  }).catch(() => {
    setTimeout(boot, 250);
  });
}

boot();
