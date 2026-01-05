// static/js/price.js
(function () {
    let inited = false;
    window.initPricePage = function () {
        if (inited) return;
        inited = true;

        let CURRENT_VEHICLE = null;

        async function getJson(url){
            const res = await fetch(url, { method:"GET" });
            const json = await res.json().catch(() => null);
            if (!res.ok || !json) throw new Error((json && (json.error || json.message)) || ("HTTP_" + res.status));
            if (json.ok === true) return json.data;
            return json;
        }

        async function postJsonLoose(url, body){
            const res = await fetch(url, {
                method:"POST",
                headers: {"Content-Type":"application/json"},
                body: JSON.stringify(body || {})
            });
            const json = await res.json().catch(() => null);
            if (!res.ok || !json) throw new Error((json && (json.error || json.message)) || ("HTTP_" + res.status));
            if (json.ok === true) return json.data;
            return json;
        }

        function renderVehicleInfo(v){
            const basicEl = document.getElementById("vehicleInfoBasic");
            const priceEl = document.getElementById("vehicleInfoPrice");
            const hintEl = document.getElementById("vehicleInfoHint");
            const btn = document.getElementById("btnUpdatePrice");

            if (!v) {
                basicEl.textContent = "—";
                priceEl.textContent = "—";
                hintEl.textContent = "未加载";
                btn.disabled = true;
                return;
            }

            const basic = {
                id: v.id ?? v.vehicle_id ?? "—",
                title: v.title ?? v.name ?? "—",
                brand: v.brand ?? v.brandCn ?? "—",
                model: v.model ?? v.modelCn ?? "—",
                year: v.year ?? "—",
                mileage_km: v.mileage_km ?? v.mileageKm ?? "—",
            };

            const price = {
                price_kzt: v.price_kzt ?? v.priceKzt ?? "—",
                price_usd: v.price_usd ?? v.priceUsd ?? "—",
                price_cny: v.price_cny ?? v.priceCny ?? "—",
                updated_at: v.updated_at ?? v.updatedAt ?? "—",
            };

            basicEl.textContent = JSON.stringify(basic, null, 2);
            priceEl.textContent = JSON.stringify(price, null, 2);
            hintEl.textContent = "已加载：" + (basic.id || "—");
            btn.disabled = false;
        }

        document.getElementById("btnFetchVehicle").addEventListener("click", async () => {
            const id = (document.getElementById("vehicleIdInput").value || "").trim();
            const msg = document.getElementById("vehicleMsg");
            msg.textContent = "查询中...";

            try {
                if (!id) throw new Error("请输入车辆编号");
                const v = await getJson("/api/vehicle/get?id=" + encodeURIComponent(id));
                CURRENT_VEHICLE = v;
                renderVehicleInfo(v);
                msg.textContent = "查询成功";
                document.getElementById("updatePriceMsg").textContent = "";
            } catch (e) {
                CURRENT_VEHICLE = null;
                renderVehicleInfo(null);
                msg.textContent = "";
                alert("查询失败：" + e.message);
            }
        });

        document.getElementById("btnUpdatePrice").addEventListener("click", async () => {
            const msg = document.getElementById("updatePriceMsg");
            msg.textContent = "更新中...";

            try {
                if (!CURRENT_VEHICLE) throw new Error("请先获取车辆信息");
                const newPrice = (document.getElementById("newPriceInput").value || "").trim();
                const currency = (document.getElementById("newPriceCurrency").value || "").trim();
                if (!newPrice) throw new Error("请输入新价格");
                if (!currency) throw new Error("请输入币种");

                const id = CURRENT_VEHICLE.id ?? CURRENT_VEHICLE.vehicle_id;
                await postJsonLoose("/api/vehicle/update-price", { id, price: newPrice, currency });

                msg.textContent = "更新成功";

                // 可选刷新
                try {
                    const v2 = await getJson("/api/vehicle/get?id=" + encodeURIComponent(id));
                    CURRENT_VEHICLE = v2;
                    renderVehicleInfo(v2);
                } catch {}
            } catch (e) {
                msg.textContent = "";
                alert("更新失败：" + e.message);
            }
        });

        renderVehicleInfo(null);
    };
})();
