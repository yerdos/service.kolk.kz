// static/js/crawl.js
(function () {
    let inited = false;

    window.initCrawlPage = function () {
        // 防止重复绑定（从 crawl 切走再切回来会再次 init）
        if (inited) {
            // 你也可以选择每次进来都 render 一次
            if (window.__crawl && window.__crawl.render) window.__crawl.render();
            return;
        }
        inited = true;

        // ====== 下面开始放你原来的 JS（抓取页那一大段） ======
        // 建议：用一个对象挂到 window.__crawl，方便调试/复用
        const state = {
            ITEMS: [],
            // 你原来的常量也放这
            SUPABASE_API_URL: "https://udaszyrwxbmjsvsteswr.supabase.co/functions/v1/calculate-cost",
            SUPABASE_ANON_KEY: "你的anonKey不变",
            KZT_TO_USD_RATE: 500
        };
        window.__crawl = state;

        // 1) 把你原来：ceilTo10 / usdFromKzt / LS_KEY / ENGINE_CC_OPTIONS / validateItem / render / postJson...
        // 2) 把你原来：imgModal / priceModal / initModals / openImageModal / openPriceModal...
        // 3) 把你原来：btnCrawl / btnPrice / btnImport / engineSel change / click handlers...
        //
        // ✅ 唯一要改的是：引用 ITEMS 时改成 state.ITEMS（或者继续用局部 ITEMS 也行）
        //
        // ---- 例：绑定按钮（你原来的代码原封不动搬过来即可） ----

        // 重要：在 init 里拿元素，确保元素已存在（因为是 fetch 进来的）
        const btnCrawl = document.getElementById("btnCrawl");
        const btnPrice = document.getElementById("btnPrice");
        const btnImport = document.getElementById("btnImport");
        if (!btnCrawl || !btnPrice || !btnImport) {
            console.warn("crawl page dom not ready");
            return;
        }

        // ===== 你原本的 ITEMS = []，这里接 state =====
        let ITEMS = state.ITEMS;

        // ------- 你可以从这里开始粘贴你原来的完整逻辑 -------
        // 为了不让我在这里贴 1000+ 行造成你复制困难，我不重复整段。
        // 你只要把【原 index.html 中抓取页那段 script】从：
        //   // =============================
        //   // 抓取页：你原来的逻辑...
        // 到：
        //   // Boot + setRoute wrapper...
        // 之间，完整复制过来，然后：
        //   - 删除 Router / price页 / tasks页相关代码
        //   - 删除 setRoute 相关代码（现在由 common.js 负责）
        //   - 保留抓取页 + 两个 modal 的所有逻辑
        //
        // ⚠️ 注意：render() 最后要能操作 #tbody/#count/#btnPrice/#btnImport
        // ------- 你粘贴结束 -------

        // 如果你希望：每次进入 crawl 都重置 init
        // 可以把 inited = false 放到切换路由前（不推荐）
    };
})();
