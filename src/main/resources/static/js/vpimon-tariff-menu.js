(() => {
    const dataEl = document.getElementById("vpimon-tariff-catalog");
    if (!dataEl) {
        return;
    }

    let catalog = [];
    try {
        catalog = JSON.parse(dataEl.textContent || "[]");
    } catch {
        return;
    }
    if (!Array.isArray(catalog) || catalog.length === 0) {
        return;
    }

    const tableInput = document.getElementById("tariffTableIdInput");
    const entryInput = document.getElementById("tariffEntryIdInput");
    const stepInput = document.getElementById("tariffStepInput");

    const tableLabel = document.getElementById("tariffTableLabel");
    const entryLabel = document.getElementById("tariffEntryLabel");
    const stepLabel = document.getElementById("tariffStepLabel");

    const entryMenu = document.getElementById("tariffEntryMenu");
    const stepMenu = document.getElementById("tariffStepMenu");

    if (!tableInput || !entryInput || !stepInput || !entryMenu || !stepMenu) {
        return;
    }

    const isGerman = (document.documentElement.lang || "de").toLowerCase().startsWith("de");
    const eurFmt = new Intl.NumberFormat(isGerman ? "de-DE" : "en-US", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
    const stepPrefix = stepMenu.dataset.stepPrefix || (isGerman ? "Stufe " : "Step ");

    function findTable(id) {
        return catalog.find((t) => t.id === id) || catalog[0];
    }

    function findEntry(table, id) {
        if (!table || !Array.isArray(table.entries) || table.entries.length === 0) {
            return null;
        }
        return table.entries.find((e) => e.id === id) || table.entries[0];
    }

    function findStep(entry, step) {
        if (!entry || !Array.isArray(entry.steps) || entry.steps.length === 0) {
            return null;
        }
        return entry.steps.find((s) => s.step === step) || entry.steps[0];
    }

    function renderSteps(entry, preferredStep) {
        stepMenu.innerHTML = "";
        const selected = findStep(entry, preferredStep);
        if (!entry || !selected) {
            stepInput.value = "";
            if (stepLabel) {
                stepLabel.textContent = "—";
            }
            return;
        }
        stepInput.value = selected.step;
        if (stepLabel) {
            stepLabel.textContent = `${stepPrefix}${selected.step}`;
        }
        entry.steps.forEach((s) => {
            const btn = document.createElement("button");
            btn.type = "button";
            btn.className = "menu-item d-flex justify-content-between gap-2";
            btn.dataset.tariffRole = "step";
            btn.dataset.value = s.step;
            if (s.step === selected.step) {
                btn.setAttribute("aria-current", "true");
            }
            const left = document.createElement("span");
            left.textContent = `${stepPrefix}${s.step}`;
            const right = document.createElement("span");
            right.className = "small text-body-secondary vpimon-tabular";
            right.textContent = `${eurFmt.format(s.amount)} €`;
            btn.appendChild(left);
            btn.appendChild(right);
            stepMenu.appendChild(btn);
        });
    }

    function renderEntries(table, preferredEntryId, preferredStep) {
        entryMenu.innerHTML = "";
        const selected = findEntry(table, preferredEntryId);
        if (!table || !selected) {
            entryInput.value = "";
            if (entryLabel) {
                entryLabel.textContent = "—";
            }
            renderSteps(null, null);
            return;
        }
        entryInput.value = selected.id;
        if (entryLabel) {
            entryLabel.textContent = selected.payGroup;
        }
        table.entries.forEach((e) => {
            const btn = document.createElement("button");
            btn.type = "button";
            btn.className = "menu-item";
            btn.dataset.tariffRole = "entry";
            btn.dataset.value = e.id;
            btn.textContent = e.payGroup;
            if (e.id === selected.id) {
                btn.setAttribute("aria-current", "true");
            }
            entryMenu.appendChild(btn);
        });
        renderSteps(selected, preferredStep);
    }

    document.addEventListener("click", (event) => {
        const item = event.target.closest(".menu-item[data-tariff-role]");
        if (!item) {
            return;
        }
        const role = item.dataset.tariffRole;
        const value = item.dataset.value || "";

        if (role === "table") {
            const table = findTable(value);
            if (!table) {
                return;
            }
            tableInput.value = table.id;
            if (tableLabel) {
                tableLabel.textContent = table.name;
            }
            const menu = item.closest(".menu");
            if (menu) {
                menu.querySelectorAll(".menu-item[aria-current]").forEach((el) => el.removeAttribute("aria-current"));
                item.setAttribute("aria-current", "true");
            }
            renderEntries(table, null, null);
        } else if (role === "entry") {
            const table = findTable(tableInput.value);
            const entry = findEntry(table, value);
            if (!entry) {
                return;
            }
            entryInput.value = entry.id;
            if (entryLabel) {
                entryLabel.textContent = entry.payGroup;
            }
            entryMenu.querySelectorAll(".menu-item[aria-current]").forEach((el) => el.removeAttribute("aria-current"));
            item.setAttribute("aria-current", "true");
            renderSteps(entry, stepInput.value);
        } else if (role === "step") {
            stepInput.value = value;
            if (stepLabel) {
                stepLabel.textContent = `${stepPrefix}${value}`;
            }
            stepMenu.querySelectorAll(".menu-item[aria-current]").forEach((el) => el.removeAttribute("aria-current"));
            item.setAttribute("aria-current", "true");
        }
    });
})();
