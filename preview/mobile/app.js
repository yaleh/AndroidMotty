(() => {
  const catalog = JSON.parse(document.getElementById("preview-states").textContent);
  const params = new URLSearchParams(window.location.search);
  const screen = params.get("screen") || "monitor";
  const app = document.getElementById("app");
  const state = (() => {
    if (screen === "monitor") {
      const monitorCatalog = catalog.monitor;
      const requestedState = params.get("state") || monitorCatalog.defaultState || "runtime";
      return monitorCatalog.states[requestedState] || monitorCatalog.states[monitorCatalog.defaultState];
    }
    const screenCatalog = catalog[screen];
    if (screenCatalog?.states) {
      const requestedState = params.get("state") || screenCatalog.defaultState || "runtime";
      return screenCatalog.states[requestedState] || screenCatalog.states[screenCatalog.defaultState];
    }
    return screenCatalog || catalog.monitor;
  })();
  const navIcon = (item) => {
    const icons = {
      monitor: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 14h3l2-5 4 10 2-5h5" /></svg>',
      tunnel: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 14a4 4 0 1 1 0-8c1.7 0 3.1 1 3.7 2.4M17 10a4 4 0 1 1 0 8c-1.7 0-3.1-1-3.7-2.4M9 12h6" /></svg>',
      flash: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M13 2 6 13h5l-1 9 8-12h-5z" /></svg>',
      settings: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 8.2A3.8 3.8 0 1 0 12 15.8 3.8 3.8 0 1 0 12 8.2zM19.4 13.5l1.2-1.5-1.2-1.5-1.8.2a6.7 6.7 0 0 0-.7-1.7l1.1-1.5-1.6-1.6-1.5 1.1a6.7 6.7 0 0 0-1.7-.7l-.2-1.8h-2l-.2 1.8a6.7 6.7 0 0 0-1.7.7L7.1 5.9 5.5 7.5l1.1 1.5a6.7 6.7 0 0 0-.7 1.7l-1.8-.2L2.9 12l1.2 1.5 1.8-.2c.2.6.4 1.2.7 1.7l-1.1 1.5 1.6 1.6 1.5-1.1c.5.3 1.1.5 1.7.7l.2 1.8h2l.2-1.8c.6-.2 1.2-.4 1.7-.7l1.5 1.1 1.6-1.6-1.1-1.5c.3-.5.5-1.1.7-1.7z" /></svg>'
    };
    return icons[item] || "";
  };
  const monitorGlyph = (name) => {
    const icons = {
      device: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="6" y="6" width="12" height="12" rx="2" /><path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" /></svg>',
      check: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="m8.5 12.2 2.2 2.2 4.8-5.1" /></svg>',
      pending: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /></svg>',
      refresh: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 6v5h-5" /><path d="M20 11a8 8 0 1 0 2 5.3" /></svg>',
      chevron: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5" /></svg>',
      send: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 3 10 14" /><path d="m21 3-7 18-4-7-7-4Z" /></svg>'
    };
    return icons[name] || "";
  };

  const navItems = ["monitor", "tunnel", "flash", "settings"];
  if (screen === "monitor") {
    app.innerHTML = `
      <main class="phone-shell phone-shell-monitor">
        <section class="card serial-card serial-card-monitor">
          <div class="monitor-panel-row">
            <div class="monitor-device-glyph">${monitorGlyph("device")}</div>
            <div class="panel-field"><span class="panel-field-text">${state.deviceLabel}</span><span class="field-chevron">${monitorGlyph("chevron")}</span></div>
            <div class="panel-field panel-field-compact"><span class="panel-field-text">${state.baudLabel}</span><span class="field-chevron">${monitorGlyph("chevron")}</span></div>
          </div>
          <div class="monitor-status-row">
            <p class="monitor-permission">${monitorGlyph(state.permissionLabel.includes("GRANTED") ? "check" : "pending")}<span>${state.permissionLabel}</span></p>
            <button class="ghost-action" aria-label="Refresh devices">${monitorGlyph("refresh")}</button>
          </div>
        </section>
        <section class="card task-card monitor-terminal">
          ${state.clearActionLabel ? `<div class="monitor-status-row"><button class="terminal-chip">${state.clearActionLabel}</button></div>` : ""}
          <div class="body-list monitor-console">${state.contentBody.map((line) => `<p>${line}</p>`).join("")}</div>
          <div class="monitor-footer">
            <span class="prompt">&gt;</span>
            <span class="monitor-placeholder">${state.placeholder}</span>
            <button class="terminal-chip">${state.lineEnding}</button>
            <button class="terminal-action" aria-label="Send command">${monitorGlyph("send")}</button>
          </div>
        </section>
        ${state.hidePrimaryAction ? "" : `<button class="primary-action">${state.primaryAction.toUpperCase()}</button>`}
        <nav class="bottom-nav">
          ${navItems.map((item) => `<a class="nav-item ${item === screen ? "nav-item-active" : ""}" href="?screen=${item}${screen === item && params.get("state") ? `&state=${params.get("state")}` : ""}">${navIcon(item)}<span>${item.toUpperCase()}</span></a>`).join("")}
        </nav>
      </main>
    `;
    return;
  }
  app.innerHTML = `
    <main class="phone-shell">
      <section class="card serial-card">
        <p class="card-title">${state.topCardTitle || "Serial target"}</p>
        <p class="card-subtitle">${state.subtitle}</p>
        <div class="chip-row">${state.summary.map((item, index) => `<span class="chip ${index === 0 ? "chip-primary" : ""}">${item}</span>`).join("")}</div>
      </section>
      ${state.endpointLabel ? `<section class="card task-card"><p class="card-title">Service endpoint</p><div class="body-list"><p>${state.compactEndpointLabel || state.endpointLabel}</p>${state.compactEndpointLabel && state.compactEndpointLabel !== state.endpointLabel ? `<p>${state.endpointLabel}</p>` : ""}<p>Edit in settings</p></div></section>` : ""}
      <section class="card task-card">
        <p class="card-title">${state.contentTitle}</p>
        <div class="body-list">${state.contentBody.map((line) => `<p>${line}</p>`).join("")}</div>
      </section>
      ${state.secondaryTitle ? `<section class="card task-card"><p class="card-title">${state.secondaryTitle}</p><div class="body-list">${state.secondaryBody.map((line) => `<p>${line}</p>`).join("")}</div></section>` : ""}
      ${state.tertiaryTitle ? `<section class="card task-card"><p class="card-title">${state.tertiaryTitle}</p><div class="body-list">${state.tertiaryBody.map((line) => `<p>${line}</p>`).join("")}</div></section>` : ""}
      <button class="primary-action">${state.primaryAction.toUpperCase()}</button>
      <nav class="bottom-nav">
        ${navItems.map((item) => `<a class="nav-item ${item === screen ? "nav-item-active" : ""}" href="?screen=${item}${screen === item && params.get("state") ? `&state=${params.get("state")}` : ""}">${navIcon(item)}<span>${item.toUpperCase()}</span></a>`).join("")}
      </nav>
    </main>
  `;
})();
