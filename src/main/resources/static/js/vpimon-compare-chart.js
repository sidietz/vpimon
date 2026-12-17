(() => {
    const container = document.getElementById("vpimon-compare-chart");
    const dataEl = document.getElementById("vpimon-compare-chart-data");
    if (!container || !dataEl || typeof window.d3 === "undefined") {
        return;
    }

    let data = [];
    try {
        data = JSON.parse(dataEl.textContent || "[]");
    } catch {
        return;
    }
    if (!Array.isArray(data) || data.length === 0) {
        return;
    }

    const d3 = window.d3;
    const isGerman = (document.documentElement.lang || "de").toLowerCase().startsWith("de");
    const locale = isGerman ? "de-DE" : "en-US";
    const eurFormat = new Intl.NumberFormat(locale, {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
    const axisFormat = new Intl.NumberFormat(locale, {
        maximumFractionDigits: 0
    });
    const lblUser = container.dataset.labelUser || "Your Salary";
    const lblProfile = container.dataset.labelProfile || "Profile";
    const lblDiff = container.dataset.labelDiff || "Diff";

    const tooltip = document.createElement("div");
    tooltip.className = "vpimon-chart-tooltip";
    tooltip.hidden = true;
    container.appendChild(tooltip);

    function showTooltip(d) {
        const parts = [
            `${d.year}`,
            `${lblUser}: ${eurFormat.format(d.userNominal)} €`
        ];
        if (d.profile !== null) {
            parts.push(`${lblProfile}: ${eurFormat.format(d.profile)} €`);
            const sign = d.delta > 0 ? "+" : "";
            const pctPart = d.deltaPct !== null
                ? ` (${sign}${eurFormat.format(d.deltaPct)}${isGerman ? " %" : "%"})`
                : "";
            parts.push(`${lblDiff}: ${sign}${eurFormat.format(d.delta)} €${pctPart}`);
        } else {
            parts.push(`${lblProfile}: —`);
        }
        tooltip.textContent = parts.join(" | ");
        tooltip.hidden = false;
    }

    function render() {
        container.querySelectorAll("svg").forEach((el) => el.remove());

        const width = Math.max(container.clientWidth || 640, 320);
        const height = 340;
        const margin = { top: 18, right: 24, bottom: 36, left: 78 };
        const innerW = width - margin.left - margin.right;
        const innerH = height - margin.top - margin.bottom;

        const svg = d3.select(container)
            .insert("svg", ":first-child")
            .attr("viewBox", `0 0 ${width} ${height}`)
            .attr("width", "100%")
            .attr("height", height);

        const g = svg.append("g")
            .attr("transform", `translate(${margin.left},${margin.top})`);

        const years = data.map((d) => d.year);
        const x = data.length === 1
            ? d3.scaleLinear().domain([years[0] - 1, years[0] + 1]).range([0, innerW])
            : d3.scaleLinear().domain(d3.extent(years)).range([0, innerW]);

        const values = [];
        data.forEach((d) => {
            values.push(d.userNominal, d.userRequired);
            if (d.profile !== null) {
                values.push(d.profile);
            }
        });
        const minVal = d3.min(values);
        const maxVal = d3.max(values);
        const pad = Math.max((maxVal - minVal) * 0.15, maxVal * 0.08, 1000);
        const y = d3.scaleLinear()
            .domain([Math.max(0, minVal - pad), maxVal + pad])
            .nice()
            .range([innerH, 0]);

        g.append("g")
            .attr("class", "vpimon-chart-grid")
            .call(d3.axisLeft(y).ticks(5).tickSize(-innerW).tickFormat(""));

        g.append("g")
            .attr("transform", `translate(0,${innerH})`)
            .call(d3.axisBottom(x).ticks(Math.min(data.length, 8)).tickFormat(d3.format("d")));

        g.append("g")
            .call(d3.axisLeft(y).ticks(5).tickFormat((v) => `${axisFormat.format(v)} €`));

        const requiredLine = d3.line()
            .x((d) => x(d.year))
            .y((d) => y(d.userRequired));

        const profileLine = d3.line()
            .defined((d) => d.profile !== null)
            .x((d) => x(d.year))
            .y((d) => y(d.profile));

        const nominalLine = d3.line()
            .x((d) => x(d.year))
            .y((d) => y(d.userNominal))
            .curve(d3.curveStepAfter);

        g.append("path")
            .datum(data)
            .attr("class", "vpimon-line-required")
            .attr("d", requiredLine);

        g.append("path")
            .datum(data)
            .attr("class", "vpimon-line-profile")
            .attr("d", profileLine);

        g.append("path")
            .datum(data)
            .attr("class", "vpimon-line-nominal")
            .attr("d", nominalLine);

        g.selectAll(".vpimon-dot-profile")
            .data(data.filter((d) => d.profile !== null))
            .enter()
            .append("circle")
            .attr("class", "vpimon-dot-profile")
            .attr("cx", (d) => x(d.year))
            .attr("cy", (d) => y(d.profile))
            .attr("r", 3.5)
            .on("mouseenter focus", (event, d) => showTooltip(d))
            .on("mouseleave blur", () => {
                tooltip.hidden = true;
            });

        g.selectAll(".vpimon-dot-nominal")
            .data(data)
            .enter()
            .append("circle")
            .attr("class", (d) => d.milestone ? "vpimon-dot-milestone" : "vpimon-dot-nominal")
            .attr("cx", (d) => x(d.year))
            .attr("cy", (d) => y(d.userNominal))
            .attr("r", (d) => d.milestone ? 5 : 3)
            .on("mouseenter focus", (event, d) => showTooltip(d))
            .on("mouseleave blur", () => {
                tooltip.hidden = true;
            });
    }

    render();
    if (typeof ResizeObserver !== "undefined") {
        new ResizeObserver(() => render()).observe(container);
    }
})();
