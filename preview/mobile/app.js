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
  const uiGlyph = (name) => {
    const icons = {
      device: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="6" y="6" width="12" height="12" rx="2" /><path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" /></svg>',
      check: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="m8.5 12.2 2.2 2.2 4.8-5.1" /></svg>',
      pending: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /></svg>',
      refresh: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 6v5h-5" /><path d="M20 11a8 8 0 1 0 2 5.3" /></svg>',
      chevron: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5" /></svg>',
      send: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 3 10 14" /><path d="m21 3-7 18-4-7-7-4Z" /></svg>',
      endpoint: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12h6" /><path d="m7 8-4 4 4 4" /><path d="M21 12h-6" /><path d="m17 8 4 4-4 4" /></svg>',
      folder: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h6l2 2h10v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z" /></svg>',
      clear: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16" /><path d="M10 11v6M14 11v6" /><path d="M6 7l1 12h10l1-12" /><path d="M9 4h6l1 3H8Z" /></svg>'
    };
    return icons[name] || "";
  };

  const navItems = ["monitor", "tunnel", "flash", "settings"];

  const normalizeSerialState = (state) => {
    if (!state || !Array.isArray(state.devices)) return state;
    const selectedDevice = state.devices.find((device) => device.selected) || state.devices[0];
    return {
      ...state,
      selectedDeviceLabel: state.devices?.length ? state.selectedDeviceLabel || selectedDevice.label : "",
      devices: state.devices.map((device) => ({
        ...device,
        selected: Boolean(selectedDevice && device.label === selectedDevice.label && device.detail === selectedDevice.detail)
      }))
    };
  };

  const renderDeviceOptions = (state) => {
    if (!state.dropdownExpanded || !state.devices?.length) return "";
    return `
      <div class="device-dropdown">
        ${state.devices.map((device) => `
          <button class="device-option ${device.selected ? "device-option-selected" : ""}">
            <span class="device-option-title">${device.label}</span>
            <span class="device-option-meta">${device.detail}</span>
          </button>
        `).join("")}
      </div>
    `;
  };

  const renderNav = () => `
    <nav class="bottom-nav">
      ${navItems.map((item) => `<a class="nav-item ${item === screen ? "nav-item-active" : ""}" href="?screen=${item}${screen === item && params.get("state") ? `&state=${params.get("state")}` : ""}">${navIcon(item)}<span>${item.toUpperCase()}</span></a>`).join("")}
    </nav>
  `;

  const renderSerialCard = (state) => `
    <section class="card serial-card serial-card-monitor">
      <div class="serial-top-row">
        <div class="monitor-device-glyph">${uiGlyph("device")}</div>
        <div class="panel-field panel-field-primary"><span class="panel-field-text">${state.selectedDeviceLabel || ""}</span><span class="field-chevron">${uiGlyph("chevron")}</span></div>
        <div class="panel-field panel-field-secondary"><span class="panel-field-text">${state.baudLabel}</span><span class="field-chevron">${uiGlyph("chevron")}</span></div>
      </div>
      ${renderDeviceOptions(state)}
      <div class="serial-meta-row">
        <p class="monitor-permission ${state.statusTone === "granted" ? "monitor-permission-granted" : ""}">${uiGlyph(state.statusTone === "granted" ? "check" : "pending")}<span>${state.statusMessage}</span></p>
        <div class="serial-meta-actions">
          <button class="ghost-action" aria-label="Refresh devices">${uiGlyph("refresh")}</button>
        </div>
      </div>
    </section>
  `;

  const renderEndpointCard = (state) => `
    <section class="card endpoint-card">
      <div class="endpoint-row">
        <div class="feature-glyph">${uiGlyph("endpoint")}</div>
        <div class="endpoint-copy">
          <p class="endpoint-value">${state.endpointLabel}</p>
        </div>
        <button class="ghost-action" aria-label="Edit endpoint">${navIcon("settings")}</button>
      </div>
    </section>
  `;

  const renderTunnelScreen = (state) => `
    <main class="phone-shell phone-shell-task phone-shell-tunnel">
      ${renderSerialCard(state)}
      ${renderEndpointCard(state)}
      <section class="card task-status-card">
        <div class="metric-pill-row metric-pill-row-compact">${state.statusMetrics.map((item, index) => `<span class="metric-pill ${index === 0 ? "metric-pill-active" : ""}">${item}</span>`).join("")}</div>
        <div class="status-stack">${state.statusLines.map((line) => `<p class="status-line">${line}</p>`).join("")}</div>
      </section>
      <button class="primary-action ${state.primaryDisabled ? "primary-action-disabled" : ""}">${state.primaryAction.toUpperCase()}</button>
      ${renderNav()}
    </main>
  `;

  const renderFlashScreen = (state) => `
    <main class="phone-shell phone-shell-task phone-shell-flash">
      ${renderSerialCard(state)}
      ${renderEndpointCard(state)}
      <section class="card flash-project-card">
        <div class="flash-header-row">
          <div class="feature-glyph">${uiGlyph("folder")}</div>
          <div class="panel-field"><span class="panel-field-text">${state.projectLabel}</span><span class="field-chevron">${uiGlyph("chevron")}</span></div>
          <button class="ghost-action flash-refresh" aria-label="Refresh projects">${uiGlyph("refresh")}</button>
        </div>
        ${state.projectSummary ? `<p class="support-copy project-summary-copy">${state.projectSummary}</p>` : ""}
        ${state.progressLine ? `<p class="status-line status-line-strong">${state.progressLine}</p>` : ""}
        ${state.projectError ? `<p class="error-copy">${state.projectError}</p>` : ""}
        ${state.artifactLines ? `<div class="artifact-stack artifact-stack-flat">${state.artifactLines.map((line) => `<p class="artifact-line artifact-line-flat">${line}</p>`).join("")}</div>` : ""}
      </section>
      <button class="primary-action ${state.primaryDisabled ? "primary-action-disabled" : ""}">${state.primaryAction.toUpperCase()}</button>
      ${renderNav()}
    </main>
  `;

  const renderSettingsScreen = (state) => `
    <main class="phone-shell phone-shell-settings">
      <p class="route-title">${state.title}</p>
      <section class="card settings-form-card">
        <p class="settings-card-title">${state.cardTitle}</p>
        <div class="settings-input-shell">
          <p class="settings-input-label">${state.fieldLabel}</p>
          <p class="settings-input-value">${state.fieldValue}</p>
        </div>
        <p class="settings-supporting-text">${state.supportingText}</p>
        <p class="settings-copy">${state.fallbackText}</p>
        <p class="settings-copy settings-copy-secondary">${state.reachabilityText}</p>
        <button class="primary-action primary-action-inline">${state.primaryAction.toUpperCase()}</button>
      </section>
      ${renderNav()}
    </main>
  `;

  if (screen === "monitor") {
    const serialState = normalizeSerialState(state);
    app.innerHTML = `
      <main class="phone-shell phone-shell-monitor">
        ${renderSerialCard(serialState)}
        <section class="card task-card monitor-terminal monitor-workbench">
          <div class="body-list monitor-console monitor-console-scroll">${serialState.contentBody.map((line) => `<p>${line}</p>`).join("")}</div>
          <div class="monitor-footer">
            <span class="prompt">&gt;</span>
            <span class="monitor-placeholder">${serialState.placeholder}</span>
            <div class="monitor-footer-actions">
              <button class="terminal-chip">${serialState.lineEnding}</button>
              ${serialState.clearActionLabel ? `<button class="terminal-chip terminal-chip-clear">${uiGlyph("clear")}<span>${serialState.clearActionLabel}</span></button>` : ""}
              <button class="terminal-action" aria-label="Send command">${uiGlyph("send")}</button>
            </div>
          </div>
        </section>
        ${serialState.hidePrimaryAction ? "" : `<button class="primary-action ${serialState.primaryDisabled ? "primary-action-disabled" : ""}">${serialState.primaryAction.toUpperCase()}</button>`}
        ${renderNav()}
      </main>
    `;
    return;
  }
  if (screen === "tunnel") {
    app.innerHTML = renderTunnelScreen(normalizeSerialState(state));
    return;
  }
  if (screen === "flash") {
    app.innerHTML = renderFlashScreen(normalizeSerialState(state));
    return;
  }
  if (screen === "settings") {
    app.innerHTML = renderSettingsScreen(state);
  }
})();
