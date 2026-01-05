// static/js/tasks.js
(function () {
    let inited = false;

    window.initTasksPage = function () {
        if (inited) return;
        inited = true;

        let TASKS = [];
        let CURRENT_TASK_ID = null;

        function escAttr(s){
            return String(s ?? "")
                .replaceAll("&","&amp;")
                .replaceAll('"',"&quot;")
                .replaceAll("<","&lt;")
                .replaceAll(">","&gt;");
        }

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

        function taskCardHtml(t){
            const name = t.name ?? t.title ?? ("Task " + (t.id ?? ""));
            const status = t.status ?? t.state ?? "unknown";
            const nextRun = t.next_run ?? t.nextRun ?? "—";
            return `
        <button class="taskItem w-full text-left rounded-2xl border border-slate-200 bg-white p-3 hover:bg-slate-50 transition"
                data-id="${escAttr(t.id ?? '')}">
          <div class="flex items-center justify-between">
            <div class="font-semibold text-sm text-slate-900 truncate">${escAttr(name)}</div>
            <div class="text-xs text-slate-500">${escAttr(status)}</div>
          </div>
          <div class="text-xs text-slate-500 mt-1">Next: ${escAttr(nextRun)}</div>
        </button>
      `;
        }

        async function refreshTasks(){
            const msg = document.getElementById("tasksMsg");
            const listEl = document.getElementById("taskList");
            msg.textContent = "加载任务列表中...";
            listEl.innerHTML = "";

            const data = await getJson("/api/tasks/list");
            TASKS = Array.isArray(data) ? data : (data.tasks || []);
            if (!Array.isArray(TASKS)) TASKS = [];

            if (TASKS.length === 0) {
                msg.textContent = "暂无任务";
                listEl.innerHTML = `<div class="text-xs text-slate-500">—</div>`;
                return;
            }

            msg.textContent = `共 ${TASKS.length} 个任务`;
            listEl.innerHTML = TASKS.map(taskCardHtml).join("");
        }

        async function refreshTaskLogs(){
            if (!CURRENT_TASK_ID) return;
            try {
                const d = await getJson("/api/tasks/logs?id=" + encodeURIComponent(CURRENT_TASK_ID));
                document.getElementById("taskLogs").textContent =
                    (typeof d === "string") ? d : JSON.stringify(d, null, 2);
            } catch (e) {
                document.getElementById("taskLogs").textContent = "日志加载失败：" + e.message;
            }
        }

        async function loadTaskDetail(id){
            CURRENT_TASK_ID = id;
            document.getElementById("taskDetailHint").textContent = "加载中...";
            document.getElementById("taskDetailConfig").textContent = "加载中...";
            document.getElementById("taskDetailStatus").textContent = "加载中...";
            document.getElementById("taskLogs").textContent = "加载中...";
            document.getElementById("btnRunTaskNow").disabled = false;
            document.getElementById("btnRefreshLogs").disabled = false;

            const d = await getJson("/api/tasks/detail?id=" + encodeURIComponent(id));
            const config = d.config ?? d.definition ?? d.job ?? d;
            const status = d.status ?? d.state ?? d.runtime ?? d;

            document.getElementById("taskDetailHint").textContent = "已选择任务：" + id;
            document.getElementById("taskDetailConfig").textContent = JSON.stringify(config, null, 2);
            document.getElementById("taskDetailStatus").textContent = JSON.stringify(status, null, 2);

            if (d.logs) {
                document.getElementById("taskLogs").textContent =
                    (typeof d.logs === "string") ? d.logs : JSON.stringify(d.logs, null, 2);
            } else {
                await refreshTaskLogs();
            }
        }

        document.getElementById("btnRefreshTasks").addEventListener("click", () => {
            refreshTasks().catch(e => alert("加载任务失败：" + e.message));
        });

        document.getElementById("btnRefreshLogs").addEventListener("click", refreshTaskLogs);

        document.getElementById("btnRunTaskNow").addEventListener("click", async () => {
            if (!CURRENT_TASK_ID) return alert("请先选择任务");
            try {
                await postJsonLoose("/api/tasks/run", { id: CURRENT_TASK_ID });
                alert("已触发执行");
                await refreshTaskLogs();
                await refreshTasks();
            } catch (e) {
                alert("执行失败：" + e.message);
            }
        });

        document.addEventListener("click", (e) => {
            const btn = e.target.closest(".taskItem");
            if (!btn) return;
            loadTaskDetail(btn.getAttribute("data-id")).catch(err => alert("任务详情失败：" + err.message));
        });

        // 进入 tasks 页自动刷新一次
        refreshTasks().catch(e => alert("加载任务失败：" + e.message));
    };
})();
