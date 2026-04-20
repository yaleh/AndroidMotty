(() => {
  const catalog = JSON.parse(document.getElementById("preview-states").textContent);
  const params = new URLSearchParams(window.location.search);
  const screen = params.get("screen") || "monitor";
  const state = catalog[screen] || catalog.monitor;
  const app = document.getElementById("app");

  const navItems = ["monitor", "tunnel", "flash"];
  app.innerHTML = `
    <main class="phone-shell">
      <header class="shell-header">
        <p class="eyebrow">Field Console</p>
        <h1>${state.eyebrow}</h1>
        <p class="service-label">Configured service</p>
        <p class="service-url">http://192.168.3.246:8765</p>
      </header>
      <section class="card serial-card">
        <p class="card-title">${state.topCardTitle || "Serial target"}</p>
        <p class="card-subtitle">${state.subtitle}</p>
        <div class="chip-row">${state.summary.map((item, index) => `<span class="chip ${index === 0 ? "chip-primary" : ""}">${item}</span>`).join("")}</div>
      </section>
      <section class="card task-card">
        <p class="card-title">${state.contentTitle}</p>
        <div class="body-list">${state.contentBody.map((line) => `<p>${line}</p>`).join("")}</div>
        <button class="primary-action">${state.primaryAction}</button>
      </section>
      <nav class="bottom-nav">
        ${navItems.map((item) => `<a class="nav-item ${item === screen ? "nav-item-active" : ""}" href="?screen=${item}">${item}</a>`).join("")}
      </nav>
    </main>
  `;
})();
