/* 箱包 MES 生产执行工作台：排产 / 派工 / 质检入库 / 薪资 / 报表 */
(() => {
  'use strict';

  const SCHED = '/api/sched';
  const PROD = '/api/production';
  const $ = (id) => document.getElementById(id);

  const state = {
    page: 'sched',
    strategy: 'RULE_HEURISTIC',
    tasks: [],
    dispatch: [],
    chainOrders: [],
    equipments: [],
    currentTaskId: null,
    allItems: [],
  };

  const STATUS_TEXT = { 0: '待报工', 1: '部分报工', 2: '已完工' };
  const PALETTE = ['#2563eb', '#0891b2', '#7c3aed', '#db2777', '#ea580c', '#059669', '#4f46e5', '#b45309'];
  const AUTH = '/api/auth';
  let TOKEN = localStorage.getItem('mes_token') || '';
  let USER = JSON.parse(localStorage.getItem('mes_user') || 'null');

  /* ---------------- 基础 ---------------- */
  async function req(base, path, options = {}) {
    const headers = { 'Content-Type': 'application/json', ...(TOKEN ? { Authorization: 'Bearer ' + TOKEN } : {}) };
    const res = await fetch(base + path, { headers, ...options });
    if (res.status === 401) {
      clearAuth();
      showLogin('登录已过期，请重新登录');
      throw new Error('未登录');
    }
    const body = await res.json();
    if (!res.ok) throw new Error('HTTP ' + res.status);
    return body;
  }

  function showLogin(msg) {
    $('loginMask').classList.remove('hidden');
    $('userBox').style.display = 'none';
    $('btnLogout').style.display = 'none';
    if (msg) toast(msg, true);
  }

  function clearAuth() {
    TOKEN = ''; USER = null;
    localStorage.removeItem('mes_token');
    localStorage.removeItem('mes_user');
  }

  const ROLE_TEXT = { ADMIN: '管理员', PLANNER: '排产员', WORKER: '工人' };

  function setUser(u) {
    USER = u;
    localStorage.setItem('mes_user', JSON.stringify(u));
    const roleLabel = ROLE_TEXT[u.role] || u.role;
    const who = (u.displayName || u.username) + (u.employeeNo ? `（${u.employeeNo}）` : '');
    $('userBox').textContent = `${who} · ${roleLabel}`;
    $('userBox').style.display = '';
    $('btnLogout').style.display = '';
    applyRoleUI();
  }

  function allowedPages() {
    const role = (USER && USER.role) || 'WORKER';
    if (role === 'WORKER') return ['dispatch', 'payroll'];
    return ['sched', 'dispatch', 'qc', 'equipment', 'payroll', 'report'];
  }

  function applyRoleUI() {
    const role = (USER && USER.role) || 'WORKER';
    const allowed = allowedPages();
    document.querySelectorAll('.tab').forEach((t) => {
      t.style.display = allowed.includes(t.dataset.page) ? '' : 'none';
    });
    const rateCard = $('rateCard');
    if (rateCard) rateCard.style.display = role === 'ADMIN' ? '' : 'none';
    const btnDispatch = $('btnDispatch');
    if (btnDispatch) btnDispatch.style.display = role === 'WORKER' ? 'none' : '';
    const pEmp = $('pEmp');
    if (pEmp) pEmp.style.display = role === 'WORKER' ? 'none' : '';
    const rEmp = $('rEmp');
    if (rEmp) rEmp.style.display = role === 'WORKER' ? 'none' : '';
  }

  function toast(msg, isError = false, ms = 3800) {
    const el = $('toast');
    el.textContent = msg;
    el.classList.toggle('toast-err', isError);
    el.classList.remove('hidden');
    clearTimeout(toast._t);
    toast._t = setTimeout(() => el.classList.add('hidden'), ms);
  }

  const fmtTime = (s) => (s ? String(s).replace('T', ' ').slice(0, 16) : '—');
  const nvl = (v) => (v == null ? 0 : Number(v));

  /* ---------------- 弹窗 ---------------- */
  let modalSubmit = null;

  function openModal(title, fields, tip, onSubmit) {
    $('modalTitle').textContent = title;
    $('modalBody').innerHTML = fields.map((f) => {
      let ctrl;
      if (f.type === 'select') {
        ctrl = `<select id="mf_${f.name}">` + f.options.map((o) =>
          `<option value="${o.value}" ${String(o.value) === String(f.value) ? 'selected' : ''}>${o.label}</option>`).join('') + '</select>';
      } else {
        ctrl = `<input id="mf_${f.name}" type="${f.type || 'number'}" value="${f.value ?? ''}"
          ${f.min != null ? `min="${f.min}"` : ''} ${f.readonly ? 'readonly' : ''}>`;
      }
      return `<div class="field"><label>${f.label}</label>${ctrl}</div>`;
    }).join('') + (tip ? `<p class="modal-tip">${tip}</p>` : '');
    modalSubmit = () => {
      const data = {};
      fields.forEach((f) => {
        const raw = $('mf_' + f.name).value;
        data[f.name] = f.type === 'text' ? raw : Number(raw);
      });
      onSubmit(data);
    };
    $('modal').classList.remove('hidden');
  }

  function closeModal() {
    $('modal').classList.add('hidden');
    modalSubmit = null;
  }

  /* ---------------- 页面切换 ---------------- */
  async function switchPage(page) {
    state.page = page;
    document.querySelectorAll('.page').forEach((p) => p.classList.toggle('active', p.id === 'page-' + page));
    document.querySelectorAll('.tab').forEach((t) => t.classList.toggle('active', t.dataset.page === page));
    try {
      if (page === 'dispatch') await loadDispatch();
      if (page === 'qc') await loadQc();
      if (page === 'equipment') await loadEquipments();
      if (page === 'payroll') await loadPayroll();
      if (page === 'report') await loadReport();
    } catch (e) {
      toast('加载失败：' + e.message, true);
    }
  }

  /* ================= 排产 ================= */
  async function loadOrders() {
    const r = await req(SCHED, '/work-orders');
    const list = r.data || [];
    $('orderHint').textContent = `共 ${list.length} 张可排工单`;
    $('orderBody').innerHTML = list.map((o) => `
      <tr>
        <td><input type="checkbox" class="order-check" value="${o.workOrderNo}" checked></td>
        <td>${o.workOrderNo}</td>
        <td><span class="tag tag-p${o.priorityLevel}">P${o.priorityLevel}</span></td>
        <td>${fmtTime(o.dueDate)}</td>
        <td>${o.colorCode || '—'}</td>
      </tr>`).join('');
    state.chainOrders = list.map((o) => o.workOrderNo);
    $('chainOrder').innerHTML = '<option value="">选择工单</option>'
      + state.chainOrders.map((n) => `<option value="${n}">${n}</option>`).join('');
  }

  function selectedOrders() {
    return [...document.querySelectorAll('.order-check:checked')].map((x) => x.value);
  }

  async function loadTasks() {
    const r = await req(SCHED, '/tasks');
    state.tasks = r.data || [];
    const options = state.tasks.map((t) => {
      const flag = t.status === 2 ? '已完成' : '待执行';
      return `<option value="${t.taskId}">${t.taskNo} · ${t.strategyType} · ${flag}</option>`;
    }).join('');
    const keep = $('taskSelect').value;
    $('taskSelect').innerHTML = '<option value="">— 选择 —</option>' + options;
    if (keep) $('taskSelect').value = keep;
    $('dispatchTask').innerHTML = '<option value="">— 选择 —</option>' + options;
  }

  function params(granularity) {
    return {
      priorityWeight: 1.0,
      eddWeight: 1.0,
      crThreshold: Number($('crThreshold').value || 0.8),
      timeGranularityMin: Number(granularity),
      setupSameColorMin: Number($('setupSame').value || 12),
      setupChangeColorMin: Number($('setupChange').value || 48),
      softWeights: { sameMaterial: 0.35, urgent24h: 0.25, lineBalance: 0.20, wipCompact: 0.10, overtimeCost: 0.10, bottleneckUtil: 0.05 },
    };
  }

  async function run(withInvalidGranularity = false) {
    const orders = selectedOrders();
    if (!orders.length) return toast('至少勾选一张工单', true);
    const btn = $('btnRun');
    btn.disabled = true;
    btn.textContent = '排产中…';
    try {
      const payload = {
        taskName: $('taskName').value.trim() || `看板排产 ${new Date().toLocaleString('zh-CN', { hour12: false })}`,
        strategyType: state.strategy,
        orderIds: orders,
        params: params(withInvalidGranularity ? 25 : $('granularity').value),
        lockBaseTime: $('lockBaseTime').value ? $('lockBaseTime').value + ':00' : null,
        operator: 'planner01',
      };
      const created = await req(SCHED, '/task', { method: 'POST', body: JSON.stringify(payload) });
      if (created.code !== 0) {
        return toast(`创建失败 [${created.code}] ${created.message} · traceId ${created.traceId || '-'}`, true, 6500);
      }
      const task = created.data;
      const exec = await req(SCHED, `/task/${task.taskId}/execute`, { method: 'POST' });
      if (exec.code !== 0) return toast(`执行失败 [${exec.code}] ${exec.message}`, true, 6500);

      const d = exec.data;
      const items = (await req(SCHED, `/result/${task.taskId}/items`)).data || [];
      renderSchedule({
        taskId: task.taskId,
        taskNo: d.taskNo, strategyType: d.strategyType, makespanHours: d.makespanHours,
        avgUtilization: d.avgUtilization, onTimeCount: d.onTimeCount, delayedCount: d.delayedCount,
        setupCount: d.setupCount, conflictCount: d.conflictCount, costMillis: d.costMillis,
        itemCount: d.itemCount, orderCount: task.schedulableOrders + task.suspendedOrders,
        createTime: null, suspended: task.suspendedDetail || [],
      }, items);
      toast(`排产完成：${d.itemCount} 条明细，工期 ${d.makespanHours} h，耗时 ${d.costMillis} ms`);
      await loadTasks();
      $('taskSelect').value = task.taskId;
      $('dispatchTask').value = task.taskId;
    } catch (e) {
      toast('请求失败：' + e.message, true);
    } finally {
      btn.disabled = false;
      btn.textContent = '创建并执行排产';
    }
  }

  function renderSchedule(meta, items) {
    $('resTaskNo').textContent = meta.taskNo;
    $('resMeta').textContent = `${meta.orderCount || '—'} 张工单 · ${meta.itemCount} 条明细`
      + (meta.createTime ? ` · ${fmtTime(meta.createTime)}` : '');
    const pill = $('resStrategy');
    pill.textContent = meta.strategyType === 'EDD_PURE' ? '纯 EDD 对照' : '规则＋启发式';
    pill.className = 'pill ' + (meta.strategyType === 'EDD_PURE' ? 'pill-edd' : 'pill-ok');

    $('kpiMakespan').textContent = meta.makespanHours ?? '—';
    $('kpiUtil').textContent = meta.avgUtilization != null ? (meta.avgUtilization * 100).toFixed(1) : '—';
    $('kpiOnTime').textContent = `${meta.onTimeCount ?? '—'} / ${meta.delayedCount ?? '—'}`;
    $('kpiSetup').textContent = meta.setupCount ?? '—';
    $('kpiConflict').textContent = meta.conflictCount ?? '—';
    $('kpiCost').textContent = meta.costMillis ?? '—';

    state.currentTaskId = meta.taskId;
    state.allItems = items;
    fillFilters();
    renderItems(items);

    const susp = meta.suspended || [];
    $('suspendCard').classList.toggle('hidden', susp.length === 0);
    $('suspendList').innerHTML = susp.map((s) => `<li>${s.workOrderNo}：${s.reason}</li>`).join('');
    drawGantt(items);
    loadConflicts(meta.taskId);
  }

  async function loadConflicts(taskId) {
    if (!taskId) return;
    const r = await req(SCHED, `/result/${taskId}/conflicts`);
    const rows = r.data || [];
    $('conflictCard').classList.toggle('hidden', rows.length === 0);
    $('conflictCount').textContent = rows.length ? `共 ${rows.length} 条` : '';
    $('conflictBody').innerHTML = rows.map((x) => `
      <tr><td>${x.workOrderNo}</td><td>${x.processName}</td>
      <td style="color:#b91c1c">${x.conflictDesc}</td></tr>`).join('');
  }

  function renderItems(items) {
    $('itemCount').textContent = `共 ${items.length} 条`;
    $('itemBody').innerHTML = items.length ? items.map((i) => `
      <tr>
        <td>${i.workOrderNo}</td><td>${i.seqNo}. ${i.processName}</td><td>${i.equipCode}</td>
        <td>${i.employeeNo || '—'}</td><td>${fmtTime(i.planStart)}</td><td>${fmtTime(i.planEnd)}</td>
        <td>${i.ruleApplied || '—'}</td><td class="mono">${i.sortKey || '—'}</td>
        <td class="${i.conflictDesc ? 'conflict' : ''}">${i.conflictDesc || '—'}</td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="9">没有符合条件的明细</td></tr>';
  }

  function fillFilters() {
    const all = state.allItems || [];
    const wos = [...new Set(all.map((i) => i.workOrderNo))].sort();
    const eqs = [...new Set(all.map((i) => i.equipCode))].sort();
    const kw = $('filterWo').value;
    const ke = $('filterEquip').value;
    $('filterWo').innerHTML = '<option value="">全部工单</option>'
      + wos.map((w) => `<option value="${w}">${w}</option>`).join('');
    $('filterEquip').innerHTML = '<option value="">全部设备</option>'
      + eqs.map((e) => `<option value="${e}">${e}</option>`).join('');
    if (wos.includes(kw)) $('filterWo').value = kw;
    if (eqs.includes(ke)) $('filterEquip').value = ke;
  }

  async function reloadItems() {
    if (!state.currentTaskId) return;
    const q = new URLSearchParams();
    if ($('filterWo').value) q.set('workOrderNo', $('filterWo').value);
    if ($('filterEquip').value) q.set('equipCode', $('filterEquip').value);
    if ($('filterDate').value) q.set('date', $('filterDate').value);
    const r = await req(SCHED, `/result/${state.currentTaskId}/items?${q.toString()}`);
    renderItems(r.data || []);
  }

  async function loadEquipments() {
    const r = await req(SCHED, '/equipments');
    state.equipments = r.data || [];
    const label = { 0: '可用', 1: '维护中', 2: '停用' };
    $('equipBody').innerHTML = state.equipments.map((e) => `
      <tr>
        <td class="mono">${e.equipCode}</td><td>${e.equipType}</td><td>${e.equipSpec || '—'}</td>
        <td>${e.workshopCode}</td><td>${e.isBottleneck === 1 ? '是' : '—'}</td>
        <td><span class="badge badge-eq${e.status}">${label[e.status] || '未知'}</span></td>
        <td>
          ${e.status === 0
            ? `<button class="mini-btn" onclick="MES.equip(${e.id}, 1)">维护</button>
               <button class="mini-btn" onclick="MES.equip(${e.id}, 2)">停用</button>`
            : `<button class="mini-btn" onclick="MES.equip(${e.id}, 0)">恢复</button>`}
        </td>
      </tr>`).join('');
    const eqs = state.equipments.map((e) => e.equipCode).sort();
    const ke = $('filterEquip').value;
    $('filterEquip').innerHTML = '<option value="">全部设备</option>'
      + eqs.map((e) => `<option value="${e}">${e}</option>`).join('');
    if (eqs.includes(ke)) $('filterEquip').value = ke;
  }

  async function setEquipStatus(id, status) {
    const r = await req(SCHED, `/equipment/${id}/status?status=${status}`, { method: 'POST' });
    if (r.code !== 0) return toast(`操作失败 [${r.code}] ${r.message}`, true);
    toast(status === 0 ? '设备已恢复可用' : '设备已置为' + (status === 1 ? '维护中' : '停用'));
    await loadEquipments();
  }

  function drawGantt(items) {
    const box = $('gantt');
    if (!items.length) { box.innerHTML = '<p class="hint" style="padding:20px">没有明细</p>'; return; }

    const t = (s) => new Date(s).getTime();
    const min = Math.min(...items.map((i) => t(i.planStart)));
    const max = Math.max(...items.map((i) => t(i.planEnd)));
    const pxPerMin = 0.62;
    const trackW = Math.max(940, Math.round(((max - min) / 60000) * pxPerMin));
    const eqs = [...new Set(items.map((i) => i.equipCode))].sort();
    const orders = [...new Set(items.map((i) => i.workOrderNo))];
    const colorOf = (no) => PALETTE[orders.indexOf(no) % PALETTE.length];
    const pos = (ms) => ((ms - min) / 60000) * pxPerMin;

    const dayStart = new Date(min); dayStart.setHours(0, 0, 0, 0);
    const days = [];
    for (let d = new Date(dayStart); d.getTime() <= max; d.setDate(d.getDate() + 1)) days.push(new Date(d));

    const bands = [], ticks = [];
    days.forEach((d) => {
      const base = d.getTime();
      const day0 = base + 8 * 3600e3, day1 = base + 16 * 3600e3;
      const night0 = base + 17 * 3600e3, night1 = base + 24 * 3600e3 + 0.5 * 3600e3;
      const dayW = pos(day1) - pos(day0), nightW = pos(night1) - pos(night0);
      bands.push(`<div class="band band-day" style="left:${pos(day0)}px;width:${dayW}px">`
        + (dayW > 70 ? '<span class="band-tag">白班</span>' : '') + '</div>');
      bands.push(`<div class="band band-night" style="left:${pos(night0)}px;width:${nightW}px">`
        + (nightW > 70 ? '<span class="band-tag">晚班</span>' : '') + '</div>');
      const left = pos(base);
      if (left >= -80 && left <= trackW) {
        ticks.push(`<div class="tick" style="left:${Math.max(0, left)}px"><span>${d.getMonth() + 1}/${d.getDate()}</span></div>`);
      }
    });

    const bandsPlain = bands.join('').replace(/<span class="band-tag">[^<]*<\/span>/g, '');
    const axis = `<div class="gantt-row gantt-axis"><div class="gantt-label">时间</div>
      <div class="gantt-track" style="width:${trackW}px">${ticks.join('')}</div></div>`;

    const body = eqs.map((eq, idx) => {
      const bars = items.filter((i) => i.equipCode === eq).map((i) => {
        const left = pos(t(i.planStart));
        const width = Math.max(6, pos(t(i.planEnd)) - left);
        const tip = `${i.workOrderNo} ${i.seqNo}.${i.processName}\n${fmtTime(i.planStart)} → ${fmtTime(i.planEnd)}\n规则：${i.ruleApplied}`;
        const label = width < 92 ? i.processName : `${i.workOrderNo.slice(-4)} ${i.processName}`;
        return `<div class="bar" title="${tip}" style="left:${left}px;width:${width}px;background:${colorOf(i.workOrderNo)}">${label}</div>`;
      }).join('');
      return `<div class="gantt-row"><div class="gantt-label">${eq}</div>
        <div class="gantt-track" style="width:${trackW}px">${idx === 0 ? bands.join('') : bandsPlain}${bars}</div></div>`;
    }).join('');

    box.innerHTML = `<div class="gantt-inner" style="width:${96 + trackW}px">${axis}${body}</div>`;
  }

  async function showTask(taskId) {
    if (!taskId) return;
    const tsk = state.tasks.find((x) => String(x.taskId) === String(taskId));
    if (!tsk) return;
    if (tsk.status !== 2) return toast(`任务 ${tsk.taskNo} 当前状态为“待执行”，还没有明细`, true);
    const items = (await req(SCHED, `/result/${taskId}/items`)).data || [];
    renderSchedule({
      taskId: tsk.taskId,
      taskNo: tsk.taskNo, strategyType: tsk.strategyType, makespanHours: tsk.makespanHours,
      avgUtilization: tsk.avgUtilization, onTimeCount: tsk.onTimeCount, delayedCount: tsk.delayedCount,
      setupCount: tsk.setupCount, conflictCount: tsk.conflictCount, costMillis: null,
      itemCount: tsk.itemCount, orderCount: tsk.orderCount, createTime: tsk.createTime, suspended: [],
    }, items);
  }

  /* ================= 派工 ================= */
  async function loadDispatch() {
    const taskId = $('dispatchTask').value || null;
    const r = await req(PROD, '/dispatch' + (taskId ? `?taskId=${taskId}` : ''));
    state.dispatch = r.data || [];
    renderDispatch();
    await loadReports();
  }

  function renderDispatch() {
    const list = state.dispatch;
    const wait = list.filter((d) => d.status === 0).length;
    const part = list.filter((d) => d.status === 1).length;
    const done = list.filter((d) => d.status === 2).length;
    const totalQty = list.reduce((s, d) => s + nvl(d.qty), 0);
    const reported = list.reduce((s, d) => s + nvl(d.reportedQty), 0);
    $('dispatchStats').innerHTML = [
      ['派工单', list.length, '条'], ['待报工', wait, '条'], ['部分报工', part, '条'],
      ['已完工', done, '条'], ['派工总量', totalQty, '件'], ['已报工', reported, '件'],
    ].map(([n, v, u]) => `<div class="stat"><span>${n}</span><b>${v}</b><em>${u}</em></div>`).join('');

    $('dispatchBody').innerHTML = list.length ? list.map((d) => {
      const remain = nvl(d.qty) - nvl(d.reportedQty);
      return `<tr>
        <td class="mono">${d.dispatchNo}</td><td>${d.orderNo || '—'}</td><td>${d.workOrderNo}</td>
        <td>${d.processSeq}. ${d.processName}</td><td>${d.equipCode}</td><td>${d.employeeNo || '—'}</td>
        <td>${fmtTime(d.planStart)}</td><td>${d.qty}</td><td>${d.reportedQty}</td>
        <td><span class="badge badge-${d.status}">${STATUS_TEXT[d.status]}</span></td>
        <td><button class="mini-btn" ${remain <= 0 ? 'disabled' : ''} onclick="MES.report(${d.id}, ${remain}, '${d.dispatchNo}')">报工</button></td>
      </tr>`;
    }).join('') : '<tr class="empty-row"><td colspan="11">暂无派工单；同工单 + 同工序只生成一次，新任务若工单未变会复用已有派工</td></tr>';
  }

  function reportModal(dispatchId, remain, dispatchNo) {
    openModal(`报工 · ${dispatchNo}`, [
      { name: 'goodQty', label: '合格数', value: remain },
      { name: 'defectQty', label: '不良数', value: 0 },
      { name: 'scrapQty', label: '报废数', value: 0 },
      { name: 'workHours', label: '本批工时（小时）', value: 8, min: 0.1 },
      { name: 'exceptionFlag', label: '是否异常', type: 'select', value: 0,
        options: [{ value: 0, label: '正常' }, { value: 1, label: '异常（需说明）' }] },
      { name: 'exceptionNote', label: '异常说明', type: 'text', value: '' },
      { name: 'reporter', label: '报工人',
        type: 'text',
        value: (USER && USER.employeeNo) || 'E003',
        readonly: USER && USER.role === 'WORKER' },
    ], `本单还可报 ${remain} 件；合格 + 不良 + 报废不得超过该数量；工时按本批实际投入填写。`, async (data) => {
      if (data.exceptionFlag === 1 && !data.exceptionNote.trim()) {
        return toast('标记异常时必须填写异常说明', true);
      }
      const r = await req(PROD, '/report', { method: 'POST', body: JSON.stringify({ dispatchId, ...data }) });
      if (r.code !== 0) return toast(`报工失败 [${r.code}] ${r.message}`, true, 6000);
      closeModal();
      toast(`报工成功：${r.data}`);
      await loadDispatch();
    });
  }

  async function loadReports() {
    const q = new URLSearchParams();
    if ($('rWo').value.trim()) q.set('workOrderNo', $('rWo').value.trim());
    if ($('rEmp').value.trim()) q.set('employeeNo', $('rEmp').value.trim());
    if ($('rShift').value) q.set('shiftCode', $('rShift').value);
    if ($('rFrom').value) q.set('from', $('rFrom').value);
    if ($('rTo').value) q.set('to', $('rTo').value);
    if ($('rExc').checked) q.set('exceptionOnly', '1');
    const r = await req(PROD, '/reports?' + q.toString());
    const rows = r.data || [];
    $('reportCount').textContent = `共 ${rows.length} 条`;
    $('reportBody').innerHTML = rows.length ? rows.map((x) => `
      <tr>
        <td class="mono">${x.reportNo}</td><td>${x.workOrderNo}</td><td>${x.processName}</td>
        <td>${x.employeeNo || '—'}</td><td>${x.shiftCode === 'NIGHT' ? '晚班' : '白班'}</td>
        <td>${x.goodQty}</td><td>${x.defectQty}</td><td>${x.scrapQty}</td>
        <td>${x.workHours ?? '—'}</td><td>${x.amount ?? 0}</td><td>${fmtTime(x.reportTime)}</td>
        <td>${x.exceptionFlag === 1
          ? `<span class="badge badge-eq2" title="${x.exceptionNote || ''}">异常</span>`
          : '<span class="badge badge-2">正常</span>'}</td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="12">没有符合条件的报工记录</td></tr>';
  }

  /* ================= 质检 / 入库 ================= */
  async function loadQc() {
    const [checks, inbounds, checked, records] = await Promise.all([
      req(PROD, '/pending-check'), req(PROD, '/pending-inbound'),
      req(PROD, '/checked'), req(PROD, '/inbound-list'),
    ]);
    const cs = checks.data || [];
    $('checkBody').innerHTML = cs.length ? cs.map((c) => `
      <tr>
        <td class="mono">${c.reportNo}</td><td>${c.workOrderNo}</td><td>${c.processName}</td>
        <td>${nvl(c.goodQty) + nvl(c.defectQty) + nvl(c.scrapQty)}</td>
        <td>${c.goodQty} / ${c.defectQty}</td>
        <td><button class="mini-btn" onclick="MES.check(${c.reportId}, ${c.goodQty}, ${c.defectQty})">质检</button></td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="6">没有待质检批次</td></tr>';

    const ins = inbounds.data || [];
    $('inboundBody').innerHTML = ins.length ? ins.map((q) => `
      <tr>
        <td class="mono">${q.checkNo}</td><td>${q.workOrderNo}</td><td>${q.processName}</td>
        <td>${q.checkQty}</td><td>${q.passQty}</td>
        <td><button class="mini-btn" onclick="MES.inbound(${q.checkId}, ${q.passQty})">入库</button></td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="6">没有待入库批次</td></tr>';

    const ck = checked.data || [];
    $('checkedBody').innerHTML = ck.length ? ck.map((c) => `
      <tr>
        <td class="mono">${c.checkNo}</td><td>${c.workOrderNo}</td><td>${c.processName}</td>
        <td>${c.checkQty}</td><td>${c.passQty} / ${c.failQty}</td>
        <td>${c.inbound === 1
          ? '<span class="badge badge-2">已入库</span>'
          : '<span class="badge badge-0">待入库</span>'}</td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="6">还没有质检记录</td></tr>';

    const rec = records.data || [];
    $('inboundListBody').innerHTML = rec.length ? rec.map((r) => `
      <tr>
        <td class="mono">${r.inNo}</td><td>${r.orderNo || '—'}</td><td>${r.workOrderNo}</td>
        <td>${r.processName}</td><td>${r.qty}</td><td>${fmtTime(r.inTime)}</td>
      </tr>`).join('') : '<tr class="empty-row"><td colspan="6">还没有入库记录</td></tr>';
  }

  function checkModal(reportId, good, defect) {
    openModal('质检开单', [
      { name: 'passQty', label: '合格数', value: good },
      { name: 'failQty', label: '不合格数', value: defect },
      { name: 'defectReason', label: '缺陷原因', type: 'text', value: defect > 0 ? '车缝跳线' : '' },
      { name: 'checker', label: '质检员', type: 'text', value: 'QC01' },
    ], `全检：合格 + 不合格必须等于 ${good + defect}（报工合格 + 报工不良）。`, async (data) => {
      const r = await req(PROD, '/check', { method: 'POST', body: JSON.stringify({ reportId, ...data }) });
      if (r.code !== 0) return toast(`质检失败 [${r.code}] ${r.message}`, true, 6000);
      closeModal();
      toast(`质检完成：${r.data}`);
      await loadQc();
    });
  }

  async function inboundAction(checkId, qty) {
    if (!confirm(`确认入库 ${qty} 件？入库数量必须等于质检合格数。`)) return;
    const r = await req(PROD, '/inbound', { method: 'POST', body: JSON.stringify({ checkId, qty }) });
    if (r.code !== 0) return toast(`入库失败 [${r.code}] ${r.message}`, true, 6000);
    toast(`入库完成：${r.data}`);
    await loadQc();
  }

  /* ================= 薪资 ================= */
  async function loadPayroll() {
    const q = new URLSearchParams();
    if ($('pEmp').value.trim()) q.set('employeeNo', $('pEmp').value.trim());
    if ($('pShift').value) q.set('shiftCode', $('pShift').value);
    if ($('pFrom').value) q.set('from', $('pFrom').value);
    if ($('pTo').value) q.set('to', $('pTo').value);
    const [sum, det, rates] = await Promise.all([
      req(PROD, '/payroll?' + q.toString()),
      req(PROD, '/payroll/details?' + q.toString()),
      req(PROD, '/piece-rates'),
    ]);
    const rows = sum.data || [];
    const total = rows.reduce((a, x) => a + Number(x.amount || 0), 0);
    const good = rows.reduce((a, x) => a + nvl(x.goodQty), 0);
    const hours = rows.reduce((a, x) => a + Number(x.workHours || 0), 0);
    $('payrollStats').innerHTML = [
      ['员工数', rows.length, '人'], ['合格计件', good, '件'],
      ['合计工时', hours.toFixed(1), '小时'], ['工资总额', total.toFixed(2), '元'],
    ].map(([n, v, u]) => `<div class="stat"><span>${n}</span><b>${v}</b><em>${u}</em></div>`).join('');
    $('payrollBody').innerHTML = rows.length ? rows.map((x) => `
      <tr><td class="mono">${x.employeeNo}</td><td>${x.employeeName || '—'}</td>
      <td>${x.goodQty}</td><td>${x.defectQty}</td><td>${x.scrapQty}</td>
      <td>${x.workHours ?? 0}</td><td>${Number(x.amount).toFixed(2)}</td></tr>`).join('')
      : '<tr class="empty-row"><td colspan="7">暂无计件工资</td></tr>';

    const d = det.data || [];
    $('payrollDetailCount').textContent = `共 ${d.length} 条`;
    $('payrollDetailBody').innerHTML = d.length ? d.map((x) => `
      <tr><td class="mono">${x.reportNo}</td><td>${x.employeeName || x.employeeNo}</td>
      <td>${x.workOrderNo}</td><td>${x.processName}</td><td>${x.goodQty}</td>
      <td>${x.workHours ?? '—'}</td><td>${x.shiftCode === 'NIGHT' ? '晚班' : '白班'}</td>
      <td>${x.unitPrice}</td><td>${Number(x.amount).toFixed(2)}</td><td>${fmtTime(x.reportTime)}</td></tr>`).join('')
      : '<tr class="empty-row"><td colspan="10">没有符合条件的薪资明细</td></tr>';

    const rs = rates.data || [];
    $('rateBody').innerHTML = rs.map((x) => `
      <tr><td class="mono">${x.process_code}</td><td>${x.process_name}</td>
      <td><input id="rate_${x.process_code}" type="number" step="0.01" min="0.01" value="${x.unit_price}"
        style="width:100px;padding:4px 6px;border:1px solid #cbd5e1;border-radius:5px"></td>
      <td><button class="mini-btn" onclick="MES.saveRate('${x.process_code}')">保存</button></td></tr>`).join('');
  }

  async function saveRate(code) {
    const v = Number($('rate_' + code).value);
    if (!(v > 0)) return toast('单价必须大于 0', true);
    const r = await req(PROD, '/piece-rates/' + encodeURIComponent(code), {
      method: 'PUT', body: JSON.stringify({ unitPrice: v }),
    });
    if (r.code !== 0) return toast(`保存失败 [${r.code}] ${r.message}`, true, 6000);
    toast(`${code} 工价已更新为 ${v.toFixed(2)}`);
    await loadPayroll();
  }

  /* ================= 报表 ================= */
  async function loadReport() {
    const [sum, dis, audit] = await Promise.all([
      req(PROD, '/summary'), req(PROD, '/dispatch'), req(PROD, '/audit-logs'),
    ]);
    const s = sum.data;
    const d = dis.data || [];
    const orderRate = nvl(s.order.total) ? (nvl(s.order.delivered) / nvl(s.order.total) * 100) : 0;
    const passRate = (nvl(s.check.pass) + nvl(s.check.fail))
      ? (nvl(s.check.pass) / (nvl(s.check.pass) + nvl(s.check.fail)) * 100) : 0;
    $('reportKpis').innerHTML = [
      ['订单交付', `${s.order.delivered} / ${s.order.total}`, '件', `${orderRate.toFixed(1)}%`],
      ['派工单', s.dispatch.cnt, '条', `完工 ${nvl(s.dispatch.done)}`],
      ['报工合格', s.report.good, '件', `不良 ${s.report.defect} / 报废 ${s.report.scrap}`],
      ['质检合格率', passRate.toFixed(1), '%', `送检 ${nvl(s.check.pass) + nvl(s.check.fail)}`],
      ['入库数量', s.inventory.qty, '件', `${s.inventory.cnt} 单`],
      ['工资总额', Number(s.payrollTotal).toFixed(2), '元', '只计合格'],
      ['工单数', s.workOrder.cnt, '张', `总量 ${s.workOrder.total}`],
      ['报工单', s.report.cnt, '张', `质检 ${s.check.cnt} 张`],
    ].map(([n, v, u, sub]) => `<div class="stat"><span>${n}</span><b>${v}</b><em>${u} · ${sub}</em></div>`).join('');

    const orders = s.orders || [];
    $('orderBars').innerHTML = orders.length ? orders.map((o) => {
      const rate = o.total ? (o.delivered / o.total * 100) : 0;
      return `<div class="bar-row"><span class="name">${o.orderNo}</span>
        <div class="bar-track"><div class="bar-fill" style="width:${Math.min(rate, 100).toFixed(1)}%;background:${o.status === 1 ? '#16a34a' : '#1E4FA8'}"></div></div>
        <span class="num">${o.delivered}/${o.total}</span></div>`;
    }).join('') : '<p class="hint">暂无订单</p>';

    if (!$('chainList').dataset.done && state.chainOrders.length) {
      $('chainOrder').value = state.chainOrders[0];
      await loadChain();
    }

    const logs = audit.data || [];
    $('auditCount').textContent = `最近 ${logs.length} 条`;
    $('auditBody').innerHTML = logs.length ? logs.map((x) => `
      <tr><td>${fmtTime(x.create_time)}</td><td>${x.oper_type}</td>
      <td>${x.detail}</td><td>${x.operator || '—'}</td></tr>`).join('')
      : '<tr class="empty-row"><td colspan="4">暂无审计记录</td></tr>';

    const counts = [0, 0, 0];
    d.forEach((x) => { counts[x.status] = (counts[x.status] || 0) + 1; });
    const maxC = Math.max(...counts, 1);
    $('dispatchBars').innerHTML = ['待报工', '部分报工', '已完工'].map((label, i) => `
      <div class="bar-row"><span class="name">${label}</span>
        <div class="bar-track"><div class="bar-fill" style="width:${(counts[i] / maxC * 100).toFixed(1)}%;background:${['#94a3b8', '#f59e0b', '#16a34a'][i]}"></div></div>
        <span class="num">${counts[i]} 条</span></div>`).join('');
  }

  async function loadChain() {
    const no = $('chainOrder').value;
    if (!no) return toast('先选择工单', true);
    const r = await req(PROD, '/chain?workOrderNo=' + encodeURIComponent(no));
    const rows = r.data || [];
    const color = { '订单': '#0E3F8C', '工单': '#1E4FA8', '派工': '#0891b2', '报工': '#7c3aed', '质检': '#d97706', '入库': '#16a34a' };
    $('chainList').innerHTML = rows.length ? rows.map((x) => `
      <div class="chain-item" style="border-left-color:${color[x.node] || '#dbeafe'}">
        <span class="node" style="color:${color[x.node] || '#1E4FA8'}">${x.node}</span>
        <div><div class="doc">${x.docNo}</div><div class="meta">${x.status}</div></div>
        <div class="meta">${x.qty ?? ''} 件<br>${fmtTime(x.time)}</div>
      </div>`).join('') : '<p class="hint">没有链路记录</p>';
    $('chainList').dataset.done = '1';
  }

  /* ================= 事件 ================= */
  function bind() {
    document.querySelectorAll('.tab').forEach((t) => t.addEventListener('click', () => switchPage(t.dataset.page)));
    document.querySelectorAll('.seg-btn').forEach((b) => b.addEventListener('click', () => {
      document.querySelectorAll('.seg-btn').forEach((x) => x.classList.remove('active'));
      b.classList.add('active');
      state.strategy = b.dataset.value;
    }));
    $('checkAll').addEventListener('change', (e) => document.querySelectorAll('.order-check').forEach((c) => { c.checked = e.target.checked; }));
    $('btnRun').addEventListener('click', () => run(false));
    $('btnDemoError').addEventListener('click', () => run(true));
    $('taskSelect').addEventListener('change', (e) => showTask(e.target.value));

    $('btnDispatch').addEventListener('click', async () => {
      const taskId = $('dispatchTask').value;
      if (!taskId) return toast('先选择一个排产任务', true);
      const r = await req(PROD, `/dispatch/${taskId}`, { method: 'POST' });
      if (r.code !== 0) return toast(`生成失败 [${r.code}] ${r.message}`, true);
      if (r.data === 0) {
        const all = (await req(PROD, '/dispatch')).data || [];
        toast(`该批工单已有 ${all.length} 条派工单，不会重复生成；已切换为查看现有派工`, false, 6000);
        $('dispatchTask').value = '';
        await loadDispatch();
        return;
      }
      toast(`本次新增 ${r.data} 条派工单（已存在的不会重复生成）`);
      await loadDispatch();
    });
    $('btnRefreshDispatch').addEventListener('click', loadDispatch);
    $('dispatchTask').addEventListener('change', loadDispatch);
    $('btnRefreshQc').addEventListener('click', loadQc);
    $('btnRefreshPayroll').addEventListener('click', loadPayroll);
    $('btnPayrollQuery').addEventListener('click', loadPayroll);
    $('btnPayrollReset').addEventListener('click', () => {
      $('pEmp').value = ''; $('pShift').value = ''; $('pFrom').value = ''; $('pTo').value = '';
      loadPayroll();
    });
    $('btnReportQuery').addEventListener('click', loadReports);
    $('btnRefreshReport').addEventListener('click', loadReport);
    $('btnChain').addEventListener('click', loadChain);
    $('filterWo').addEventListener('change', reloadItems);
    $('filterEquip').addEventListener('change', reloadItems);
    $('filterDate').addEventListener('change', reloadItems);
    $('btnFilterReset').addEventListener('click', () => {
      $('filterWo').value = '';
      $('filterEquip').value = '';
      $('filterDate').value = '';
      reloadItems();
    });
    $('btnRefreshEq').addEventListener('click', loadEquipments);
    $('chainOrder').addEventListener('change', loadChain);

    $('modalClose').addEventListener('click', closeModal);
    $('modalCancel').addEventListener('click', closeModal);
    $('modalOk').addEventListener('click', () => { if (modalSubmit) modalSubmit(); });
    $('modal').addEventListener('click', (e) => { if (e.target.id === 'modal') closeModal(); });
  }

  let bound = false;

  async function startApp() {
    try {
      await loadOrders();
      await loadTasks();
      if (!bound) { bind(); bound = true; }
      $('health').textContent = '服务在线';
      $('health').className = 'pill pill-ok';
      const qp = new URLSearchParams(location.search);
      const picked = qp.get('task');
      const fallback = (state.tasks.find((t) => t.status === 2) || {}).taskId;
      const target = picked || fallback;
      if (target) {
        $('taskSelect').value = target;
        await showTask(target);
      }
      const allowed = allowedPages();
      let page = qp.get('page');
      if (!page || !allowed.includes(page)) page = (USER && USER.role === 'WORKER') ? 'dispatch' : 'sched';
      if (page !== 'sched') await switchPage(page);
      const chainNo = qp.get('chain');
      if (chainNo) {
        $('chainOrder').value = chainNo;
        await loadChain();
      }
    } catch (e) {
      $('health').textContent = '服务不可用';
      $('health').className = 'pill pill-bad';
      toast('无法连接后端：' + e.message, true);
    }
  }

  async function doLogin() {
    const username = $('loginUser').value.trim();
    const password = $('loginPwd').value;
    if (!username || !password) return toast('请输入用户名和密码', true);
    try {
      const res = await fetch(AUTH + '/login', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });
      const body = await res.json();
      if (body.code !== 0) return toast(`登录失败：${body.message}`, true);
      TOKEN = body.data.token;
      localStorage.setItem('mes_token', TOKEN);
      setUser(body.data);
      $('loginMask').classList.add('hidden');
      $('loginPwd').value = '';
      await startApp();
    } catch (e) {
      toast('登录请求失败：' + e.message, true);
    }
  }

  function bindAuth() {
    $('btnLogin').addEventListener('click', doLogin);
    $('loginPwd').addEventListener('keydown', (e) => { if (e.key === 'Enter') doLogin(); });
    $('btnLogout').addEventListener('click', () => {
      clearAuth();
      location.reload();
    });
  }

  window.MES = { report: reportModal, check: checkModal, inbound: inboundAction, equip: setEquipStatus, saveRate };

  (async function bootstrapAuth() {
    bindAuth();
    if (!TOKEN) { showLogin(); return; }
    try {
      const me = await req(AUTH, '/me');
      setUser(me.data);
      $('loginMask').classList.add('hidden');
      await startApp();
    } catch (e) {
      showLogin();
    }
  })();
})();
