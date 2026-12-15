document.addEventListener("click", (event) => {
    const item = event.target.closest(".menu-item[data-target-input]");
    if (!item) {
        return;
    }

    const inputId = item.dataset.targetInput;
    const labelId = item.dataset.targetLabel;
    const value = item.dataset.value ?? "";
    const label = item.dataset.label ?? item.textContent.trim();

    const hiddenInput = document.getElementById(inputId);
    if (hiddenInput) {
        hiddenInput.value = value;
        if (hiddenInput.dataset.optional === "true") {
            hiddenInput.disabled = value === "";
        }
    }

    const labelEl = document.getElementById(labelId);
    if (labelEl) {
        labelEl.textContent = label;
    }

    const menu = item.closest(".menu");
    if (menu) {
        menu.querySelectorAll(".menu-item[aria-current]").forEach((el) => {
            el.removeAttribute("aria-current");
        });
        item.setAttribute("aria-current", "true");
    }
});
