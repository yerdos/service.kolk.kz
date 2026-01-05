(function () {
    const ROUTES = ["crawl", "price", "tasks"];
    const LS_ROUTE = "kolk_route_v2";

    function setNavActive(route) {
        document.querySelectorAll(".navBtn").forEach(btn => {
            const active = btn.getAttribute("data-route") === route;
            btn.classList.toggle("bg-slate-900", active);
            btn.classList.toggle("text-white", active);
            btn.classList.toggle("border-slate-900", active);

            btn.classList.toggle("bg-white", !active);
            btn.classList.toggle("text-slate-900", !active);
            btn.classList.toggle("border-slate-200", !active);
        });

        // pills 只在 crawl 显示
        const pills = document.getElementById("topPills");
        if (pills) pills.style.display = (route === "crawl") ? "" : "none";
    }

    async function loadPage(route) {
        const r = ROUTES.includes(route) ? route : "crawl";
        localStorage.setItem(LS_ROUTE, r);
        setNavActive(r);

        const host = document.getElementById("pageHost");
        if (!host) return;

        host.innerHTML = `<div class="text-sm text-slate-500">Loading...</div>`;

        const res = await fetch(`/pages/${r}.html`, { cache: "no-store" });
        if (!res.ok) throw new Error("LOAD_PAGE_HTTP_" + res.status);
        const html = await res.text();

        host.innerHTML = html;

        // 页面加载完成后调用对应 init
        if (r === "crawl" && window.initCrawlPage) window.initCrawlPage();
        if (r === "price" && window.initPricePage) window.initPricePage();
        if (r === "tasks" && window.initTasksPage) window.initTasksPage();
    }

    // 点击菜单切换
    document.addEventListener("click", (e) => {
        const btn = e.target.closest(".navBtn");
        if (!btn) return;
        const route = btn.getAttribute("data-route");
        loadPage(route).catch(err => alert("加载页面失败：" + err.message));
    });

    // 首次进入
    window.addEventListener("DOMContentLoaded", () => {
        const initial = localStorage.getItem(LS_ROUTE) || "crawl";
        loadPage(initial).catch(err => alert("加载页面失败：" + err.message));
    });

    // 暴露给调试
    window.__loadRoute = loadPage;
})();
