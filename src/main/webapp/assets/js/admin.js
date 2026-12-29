/**
 * Admin Command Center controller connecting all UI modules to Java Servlets.
 */
const AdminApp = (() => {
  const state = {
    dashboard: null,
    customers: [],
    meters: [],
    readings: [],
    alerts: [],
    bills: [],
    tariffs: [],
    reports: null,
    notifications: [],
    searchQuery: '',
    customerPage: 1,
    pageSize: 8,
    trendMode: 'weekly',
    simTimer: null,
    charts: {}
  };

  async function init() {
    AppCommon.initThemeToggle();
    const monthInput = document.getElementById('billMonthInput');
    if (monthInput) monthInput.value = new Date().toISOString().slice(0, 7);

    document.querySelectorAll('.nav-item[data-view]').forEach(btn => {
      btn.addEventListener('click', () => switchView(btn.dataset.view));
    });

    const sess = await AppCommon.apiFetch('/api/auth/session', {}, true);
    if (!sess || !sess.data || !sess.data.authenticated) {
      window.location.href = AppCommon.url('/login.html');
      return;
    }
    if (sess.data.role !== 'ADMIN') {
      window.location.href = AppCommon.url('/customer/dashboard.html');
      return;
    }
    document.getElementById('adminUserLabel').textContent = sess.data.fullName;
    document.getElementById('dbModeLabel').textContent = 'DB: ' + sess.data.databaseMode;

    await Promise.all([
      loadDashboard(),
      loadCustomers(),
      loadMeters(),
      loadNotifications()
    ]);
    setInterval(loadNotifications, 15000);
  }

  function switchView(viewName) {
    document.querySelectorAll('.nav-item[data-view]').forEach(b => {
      b.classList.toggle('active', b.dataset.view === viewName);
    });
    document.querySelectorAll('.view-section').forEach(sec => {
      sec.classList.toggle('active', sec.id === 'view-' + viewName);
    });
    const titles = {
      overview: 'Grid Operations Overview',
      customers: 'Customer Management',
      meters: 'Smart Meter Registry',
      simulation: 'Smart Meter Telemetry Simulator',
      theft: 'Intelligent Theft Detection Engine',
      billing: 'Electricity Billing & Demonstration Tariffs',
      reports: 'Reports & Analytics',
      notifications: 'Alerts & Admin Activity Logs'
    };
    document.getElementById('viewTitle').textContent = titles[viewName] || 'Admin Command';
    document.getElementById('sidebar').classList.remove('open');

    if (viewName === 'overview') loadDashboard();
    if (viewName === 'customers') loadCustomers();
    if (viewName === 'meters') loadMeters();
    if (viewName === 'simulation') { loadMeters(); loadReadings(); }
    if (viewName === 'theft') loadTheftAlerts();
    if (viewName === 'billing') { loadCustomers(); loadBilling(); }
    if (viewName === 'reports') loadReports();
    if (viewName === 'notifications') { loadNotifications(); loadDashboard(); }
  }

  function onGlobalSearch(val) {
    state.searchQuery = val.trim().toLowerCase();
    state.customerPage = 1;
    renderCustomers();
    renderMeters();
    renderTheftAlerts();
    renderBills();
  }

  async function loadDashboard() {
    try {
      const res = await AppCommon.apiFetch('/api/admin/dashboard');
      state.dashboard = res.data;
      const k = res.data.kpis;
      AppCommon.animateCounter(document.getElementById('kpiCustomers'), k.totalCustomers, 0);
      AppCommon.animateCounter(document.getElementById('kpiTotalKwh'), k.totalConsumptionKwh, 1);
      AppCommon.animateCounter(document.getElementById('kpiMonthKwh'), k.monthlyUnitsKwh, 1);
      AppCommon.animateCounter(document.getElementById('kpiBills'), k.totalBills, 0);
      AppCommon.animateCounter(document.getElementById('kpiActiveMeters'), k.activeMeters, 0);
      AppCommon.animateCounter(document.getElementById('kpiSuspiciousMeters'), k.suspiciousMeters, 0);
      AppCommon.animateCounter(document.getElementById('kpiConfirmedTheft'), k.confirmedTheftCases, 0);
      AppCommon.animateCounter(document.getElementById('kpiRevenue'), k.totalRevenue, 2, 'Rs. ');

      document.getElementById('kpiPredictedMeta').textContent =
        `Estimated next month: ${AppCommon.formatNumber(res.data.predictedNextMonthKwh, 1)} kWh (Rule-based estimate)`;
      document.getElementById('kpiPendingMeta').textContent =
        `Unpaid pending: Rs. ${AppCommon.formatNumber(k.pendingAmount, 2)}`;

      renderOverviewCharts(res.data);
      renderOverviewTables(res.data);
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function renderChart(id, config) {
    const canvas = document.getElementById(id);
    if (!canvas || typeof Chart === 'undefined') return;
    if (state.charts[id]) state.charts[id].destroy();
    Chart.defaults.color = '#94a3b8';
    Chart.defaults.borderColor = 'rgba(255,255,255,0.08)';
    state.charts[id] = new Chart(canvas, config);
  }

  function renderOverviewCharts(data) {
    renderChart('chartDaily', {
      type: 'line',
      data: {
        labels: data.dailyChart.map(d => d.label),
        datasets: [{
          label: 'Simulated Daily Units (kWh)',
          data: data.dailyChart.map(d => d.units),
          borderColor: '#00e5ff',
          backgroundColor: 'rgba(0, 229, 255, 0.16)',
          fill: true,
          tension: 0.36
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });

    renderTrendChart();

    renderChart('chartComparison', {
      type: 'bar',
      data: {
        labels: data.customerComparison.map(c => c.customerName.split(' ')[0]),
        datasets: [{
          label: 'Total Units (kWh)',
          data: data.customerComparison.map(c => c.totalUnits),
          backgroundColor: ['#00e5ff', '#00ff9d', '#3b82f6', '#a855f7', '#fbbf24'],
          borderRadius: 8
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });

    const stats = data.theftStats || [];
    renderChart('chartTheft', {
      type: 'doughnut',
      data: {
        labels: stats.map(s => s.status),
        datasets: [{
          data: stats.map(s => s.count),
          backgroundColor: ['#fbbf24', '#fb7185', '#ef4444', '#00ff9d', '#00e5ff'],
          borderWidth: 0
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });
  }

  function toggleTrendMode(mode) {
    state.trendMode = mode;
    renderTrendChart();
  }

  function renderTrendChart() {
    if (!state.dashboard) return;
    const series = state.trendMode === 'weekly' ? state.dashboard.weeklyChart : state.dashboard.monthlyChart;
    renderChart('chartTrend', {
      type: 'bar',
      data: {
        labels: series.map(x => x.label),
        datasets: [{
          label: state.trendMode === 'weekly' ? 'Weekly Consumption (kWh)' : 'Monthly Consumption (kWh)',
          data: series.map(x => x.units),
          backgroundColor: 'rgba(0, 255, 157, 0.55)',
          borderColor: '#00ff9d',
          borderWidth: 1,
          borderRadius: 8
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });
  }

  function renderOverviewTables(data) {
    const alerts = (data.recentAlerts || []).slice(0, 5);
    document.getElementById('overviewAlertsBody').innerHTML = alerts.length
      ? alerts.map(a => `<tr>
          <td class="mono">${AppCommon.escapeHtml(a.meterCode)}</td>
          <td>${AppCommon.escapeHtml(a.detectionType)}</td>
          <td>${AppCommon.formatNumber(a.differenceKwh, 2)}</td>
          <td><span class="pill ${AppCommon.statusPill(a.severity)}">${AppCommon.escapeHtml(a.severity)}</span></td>
          <td><span class="pill ${AppCommon.statusPill(a.investigationStatus)}">${AppCommon.escapeHtml(a.investigationStatus)}</span></td>
        </tr>`).join('')
      : '<tr><td colspan="5" style="text-align:center;color:var(--text-muted);">No alerts recorded.</td></tr>';

    const logs = data.recentActivities || [];
    const logRows = logs.map(l => `<tr>
      <td><span class="pill pill-cyan">${AppCommon.escapeHtml(l.actionType)}</span></td>
      <td class="mono">${AppCommon.escapeHtml(l.targetEntity)}</td>
      <td>${AppCommon.escapeHtml(l.details)}</td>
      <td>${AppCommon.formatDateTime(l.createdAt)}</td>
    </tr>`).join('');
    document.getElementById('overviewLogsBody').innerHTML = logRows || '<tr><td colspan="4">No logs yet.</td></tr>';
    const auditBody = document.getElementById('auditLogsBody');
    if (auditBody) {
      auditBody.innerHTML = logs.map(l => `<tr>
        <td>${AppCommon.escapeHtml(l.adminName)}</td>
        <td><span class="pill pill-cyan">${AppCommon.escapeHtml(l.actionType)}</span></td>
        <td class="mono">${AppCommon.escapeHtml(l.targetEntity)}</td>
        <td>${AppCommon.escapeHtml(l.details)}</td>
        <td>${AppCommon.formatDateTime(l.createdAt)}</td>
      </tr>`).join('');
    }
  }

  // ---- CUSTOMERS ----
  async function loadCustomers() {
    try {
      const res = await AppCommon.apiFetch('/api/admin/customers', {}, true);
      state.customers = res.data || [];
      populateCustomerDropdowns();
      renderCustomers();
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function populateCustomerDropdowns() {
    const billSel = document.getElementById('billCustomerSelect');
    if (billSel) {
      billSel.innerHTML = '<option value="0">All Active Customers (Bulk)</option>' +
        state.customers.map(c => `<option value="${c.id}">${AppCommon.escapeHtml(c.customerCode)} - ${AppCommon.escapeHtml(c.fullName)}</option>`).join('');
    }
    const meterCustSel = document.getElementById('meterCustomerSelect');
    if (meterCustSel) {
      meterCustSel.innerHTML = '<option value="0">-- Unassigned (Spare Pool) --</option>' +
        state.customers.map(c => `<option value="${c.id}">${AppCommon.escapeHtml(c.customerCode)} - ${AppCommon.escapeHtml(c.fullName)}</option>`).join('');
    }
  }

  function renderCustomers() {
    const typeFilter = document.getElementById('customerTypeFilter')?.value || 'ALL';
    const filtered = state.customers.filter(c => {
      const matchType = typeFilter === 'ALL' || c.connectionType === typeFilter;
      const q = state.searchQuery;
      const matchQ = !q || [c.customerCode, c.fullName, c.email, c.address, c.assignedMeterCode]
        .some(v => (v || '').toLowerCase().includes(q));
      return matchType && matchQ;
    });

    const totalPages = Math.max(1, Math.ceil(filtered.length / state.pageSize));
    if (state.customerPage > totalPages) state.customerPage = totalPages;
    const start = (state.customerPage - 1) * state.pageSize;
    const pageItems = filtered.slice(start, start + state.pageSize);

    document.getElementById('customersTableBody').innerHTML = pageItems.length
      ? pageItems.map(c => `<tr>
          <td class="mono">${AppCommon.escapeHtml(c.customerCode)}</td>
          <td><strong>${AppCommon.escapeHtml(c.fullName)}</strong></td>
          <td><div>${AppCommon.escapeHtml(c.email)}</div><small style="color:var(--text-muted)">${AppCommon.escapeHtml(c.phone || '')}</small></td>
          <td>${AppCommon.escapeHtml(c.address)}, ${AppCommon.escapeHtml(c.city)}</td>
          <td><span class="pill pill-blue">${AppCommon.escapeHtml(c.connectionType)}</span></td>
          <td class="mono">${AppCommon.escapeHtml(c.assignedMeterCode || 'Unassigned')}</td>
          <td>${AppCommon.formatNumber(c.totalConsumptionKwh, 1)}</td>
          <td><span class="pill ${AppCommon.statusPill(c.status)}">${AppCommon.escapeHtml(c.status)}</span></td>
          <td>
            <div class="toolbar">
              <button class="btn btn-sm" onclick="AdminApp.viewCustomerDetails(${c.id})" title="View Consumption & Billing"><i class="fa-solid fa-eye"></i></button>
              <button class="btn btn-sm" onclick="AdminApp.openCustomerModal(${c.id})" title="Edit"><i class="fa-solid fa-pen"></i></button>
              <button class="btn btn-sm btn-danger" onclick="AdminApp.deleteCustomer(${c.id}, '${c.status === 'ACTIVE' ? 'deactivate' : 'delete'}')" title="${c.status === 'ACTIVE' ? 'Deactivate' : 'Delete'}">
                <i class="fa-solid ${c.status === 'ACTIVE' ? 'fa-ban' : 'fa-trash'}"></i>
              </button>
            </div>
          </td>
        </tr>`).join('')
      : '<tr><td colspan="9" style="text-align:center;color:var(--text-muted);">No matching customers found.</td></tr>';

    document.getElementById('customersPagination').innerHTML =
      `<span>Showing ${pageItems.length} of ${filtered.length} customers</span>
       <div class="toolbar">
         <button class="btn btn-sm" ${state.customerPage <= 1 ? 'disabled' : ''} onclick="AdminApp.setCustomerPage(${state.customerPage - 1})">Prev</button>
         <span>Page ${state.customerPage} / ${totalPages}</span>
         <button class="btn btn-sm" ${state.customerPage >= totalPages ? 'disabled' : ''} onclick="AdminApp.setCustomerPage(${state.customerPage + 1})">Next</button>
       </div>`;
  }

  function setCustomerPage(p) { state.customerPage = p; renderCustomers(); }

  function openCustomerModal(id = null) {
    const cust = id ? state.customers.find(c => c.id === id) : null;
    document.getElementById('customerModalTitle').textContent = cust ? 'Edit Customer' : 'Add Customer';
    document.getElementById('custEditId').value = cust ? cust.id : '';
    document.getElementById('custCode').value = cust ? cust.customerCode : '';
    document.getElementById('custName').value = cust ? cust.fullName : '';
    document.getElementById('custEmail').value = cust ? cust.email : '';
    document.getElementById('custPhone').value = cust ? (cust.phone || '') : '';
    document.getElementById('custAddress').value = cust ? cust.address : '';
    document.getElementById('custCity').value = cust ? cust.city : 'Bengaluru';
    document.getElementById('custPincode').value = cust ? cust.pincode : '560001';
    document.getElementById('custType').value = cust ? cust.connectionType : 'RESIDENTIAL';
    document.getElementById('custStatus').value = cust ? cust.status : 'ACTIVE';
    document.getElementById('custPasswordWrap').style.display = cust ? 'none' : 'flex';

    const sel = document.getElementById('custMeterSelect');
    sel.innerHTML = '<option value="0">-- None / Unchanged --</option>' +
      state.meters.map(m => `<option value="${m.id}">${AppCommon.escapeHtml(m.meterCode)} (${AppCommon.escapeHtml(m.meterType)} - ${AppCommon.escapeHtml(m.customerName || 'Spare')})</option>`).join('');
    document.getElementById('customerModal').classList.add('open');
  }

  async function saveCustomer(e) {
    e.preventDefault();
    const id = document.getElementById('custEditId').value;
    const payload = {
      id: id ? Number(id) : undefined,
      customerCode: document.getElementById('custCode').value.trim(),
      fullName: document.getElementById('custName').value.trim(),
      email: document.getElementById('custEmail').value.trim(),
      phone: document.getElementById('custPhone').value.trim(),
      address: document.getElementById('custAddress').value.trim(),
      city: document.getElementById('custCity').value.trim(),
      pincode: document.getElementById('custPincode').value.trim(),
      connectionType: document.getElementById('custType').value,
      status: document.getElementById('custStatus').value,
      meterId: Number(document.getElementById('custMeterSelect').value || 0),
      password: document.getElementById('custPassword').value
    };
    try {
      const res = await AppCommon.apiFetch('/api/admin/customers', {
        method: id ? 'PUT' : 'POST',
        body: JSON.stringify(payload)
      });
      AppCommon.toast(res.message, 'success');
      closeModal('customerModal');
      await Promise.all([loadCustomers(), loadMeters(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function viewCustomerDetails(id) {
    try {
      const res = await AppCommon.apiFetch(`/api/admin/customers?id=${id}`);
      const d = res.data;
      document.getElementById('custDetailTitle').textContent = `${d.customer.fullName} (${d.customer.customerCode})`;
      document.getElementById('custDetailBody').innerHTML = `
        <div class="grid-2">
          <div class="glass-card" style="padding:14px;">
            <div><strong>Address:</strong> ${AppCommon.escapeHtml(d.customer.address)}, ${AppCommon.escapeHtml(d.customer.city)}</div>
            <div><strong>Connection:</strong> ${AppCommon.escapeHtml(d.customer.connectionType)} | <strong>Status:</strong> ${AppCommon.escapeHtml(d.customer.status)}</div>
          </div>
          <div class="glass-card" style="padding:14px;">
            <div><strong>Assigned Meter:</strong> <span class="mono">${AppCommon.escapeHtml(d.meter ? d.meter.meterCode : 'None')}</span></div>
            <div><strong>Current Reading:</strong> ${d.meter ? AppCommon.formatNumber(d.meter.currentReadingKwh, 2) + ' kWh' : '—'}</div>
          </div>
        </div>
        <h4>Individual Consumption History (Simulated)</h4>
        <div class="table-wrap"><table><thead><tr><th>Date</th><th>Month</th><th>Units (kWh)</th><th>Peak Load</th><th>Efficiency</th></tr></thead>
          <tbody>${(d.consumptionHistory || []).map(r => `<tr><td>${r.recordDate}</td><td>${r.billingMonth}</td><td>${r.unitsKwh}</td><td>${r.peakLoadKw} kW</td><td>${r.efficiencyScore}/100</td></tr>`).join('') || '<tr><td colspan="5">No consumption logs.</td></tr>'}</tbody>
        </table></div>
        <h4>Billing History</h4>
        <div class="table-wrap"><table><thead><tr><th>Bill No</th><th>Month</th><th>Units</th><th>Total (INR)</th><th>Status</th></tr></thead>
          <tbody>${(d.billingHistory || []).map(b => `<tr><td class="mono">${b.billNumber}</td><td>${b.billingMonth}</td><td>${b.unitsConsumed}</td><td>Rs. ${AppCommon.formatNumber(b.totalAmount, 2)}</td><td><span class="pill ${AppCommon.statusPill(b.status)}">${b.status}</span></td></tr>`).join('') || '<tr><td colspan="5">No bills generated.</td></tr>'}</tbody>
        </table></div>`;
      document.getElementById('customerDetailModal').classList.add('open');
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function deleteCustomer(id, mode) {
    if (!confirm(`Confirm ${mode} for this customer?`)) return;
    try {
      const res = await AppCommon.apiFetch(`/api/admin/customers?id=${id}&mode=${mode}`, { method: 'DELETE' });
      AppCommon.toast(res.message, 'success');
      await Promise.all([loadCustomers(), loadMeters(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  // ---- METERS ----
  async function loadMeters() {
    try {
      const status = document.getElementById('meterStatusFilter')?.value || 'ALL';
      const res = await AppCommon.apiFetch(`/api/admin/meters?status=${encodeURIComponent(status)}`, {}, true);
      state.meters = res.data || [];
      populateMeterDropdowns();
      renderMeters();
      renderLiveTelemetryCards();
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function populateMeterDropdowns() {
    const simSel = document.getElementById('simMeterSelect');
    const filterSel = document.getElementById('readingMeterFilter');
    if (simSel) {
      simSel.innerHTML = state.meters.map(m =>
        `<option value="${m.id}">${AppCommon.escapeHtml(m.meterCode)} (${AppCommon.escapeHtml(m.customerName || 'Spare')})</option>`).join('');
    }
    if (filterSel) {
      const prev = filterSel.value;
      filterSel.innerHTML = '<option value="0">All Meters</option>' +
        state.meters.map(m => `<option value="${m.id}">${AppCommon.escapeHtml(m.meterCode)}</option>`).join('');
      filterSel.value = prev || '0';
    }
  }

  function renderMeters() {
    const q = state.searchQuery;
    const list = state.meters.filter(m =>
      !q || [m.meterCode, m.customerName, m.location, m.meterType].some(v => (v || '').toLowerCase().includes(q)));
    document.getElementById('metersTableBody').innerHTML = list.length
      ? list.map(m => `<tr>
          <td class="mono"><strong>${AppCommon.escapeHtml(m.meterCode)}</strong></td>
          <td>${AppCommon.escapeHtml(m.customerName || 'Unassigned')}</td>
          <td><span class="pill pill-blue">${AppCommon.escapeHtml(m.meterType)}</span></td>
          <td>${AppCommon.escapeHtml(m.location || '')}</td>
          <td class="mono">${AppCommon.formatNumber(m.currentReadingKwh, 2)}</td>
          <td class="mono">${AppCommon.formatNumber(m.lastVoltage, 1)}V / ${AppCommon.formatNumber(m.lastCurrent, 2)}A</td>
          <td><span class="pill ${AppCommon.statusPill(m.status)}">${AppCommon.escapeHtml(m.status)}</span></td>
          <td>
            <div class="toolbar">
              <button class="btn btn-sm" onclick="AdminApp.viewMeterHistory(${m.id})" title="History"><i class="fa-solid fa-clock-rotate-left"></i></button>
              <button class="btn btn-sm" onclick="AdminApp.openMeterModal(${m.id})" title="Edit / Assign"><i class="fa-solid fa-pen"></i></button>
              <button class="btn btn-sm ${m.status === 'ACTIVE' ? 'btn-danger' : 'btn-neon'}" onclick="AdminApp.toggleMeterStatus(${m.id}, '${m.status === 'ACTIVE' ? 'DISCONNECTED' : 'ACTIVE'}')">
                ${m.status === 'ACTIVE' ? 'Disconnect' : 'Activate'}
              </button>
            </div>
          </td>
        </tr>`).join('')
      : '<tr><td colspan="8" style="text-align:center;color:var(--text-muted);">No smart meters found.</td></tr>';
  }

  function openMeterModal(id = null) {
    const m = id ? state.meters.find(x => x.id === id) : null;
    document.getElementById('meterModalTitle').textContent = m ? 'Edit / Assign Smart Meter' : 'Register Smart Meter';
    document.getElementById('meterEditId').value = m ? m.id : '';
    document.getElementById('meterCode').value = m ? m.meterCode : '';
    document.getElementById('meterType').value = m ? m.meterType : 'RESIDENTIAL';
    document.getElementById('meterCustomerSelect').value = m && m.customerId ? m.customerId : '0';
    document.getElementById('meterLocation').value = m ? (m.location || '') : '';
    document.getElementById('meterVoltage').value = m ? m.nominalVoltage : 230;
    document.getElementById('meterMaxLoad').value = m ? m.maxLoadKw : 10;
    document.getElementById('meterStatus').value = m ? m.status : 'ACTIVE';
    document.getElementById('meterInitReading').value = m ? m.currentReadingKwh : 0;
    document.getElementById('meterModal').classList.add('open');
  }

  async function saveMeter(e) {
    e.preventDefault();
    const id = document.getElementById('meterEditId').value;
    const payload = {
      id: id ? Number(id) : undefined,
      meterCode: document.getElementById('meterCode').value.trim(),
      meterType: document.getElementById('meterType').value,
      customerId: Number(document.getElementById('meterCustomerSelect').value || 0),
      location: document.getElementById('meterLocation').value.trim(),
      nominalVoltage: Number(document.getElementById('meterVoltage').value),
      maxLoadKw: Number(document.getElementById('meterMaxLoad').value),
      status: document.getElementById('meterStatus').value,
      initialReading: Number(document.getElementById('meterInitReading').value || 0)
    };
    try {
      const res = await AppCommon.apiFetch('/api/admin/meters', {
        method: id ? 'PUT' : 'POST',
        body: JSON.stringify(payload)
      });
      AppCommon.toast(res.message, 'success');
      closeModal('meterModal');
      await Promise.all([loadMeters(), loadCustomers(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function toggleMeterStatus(id, newStatus) {
    try {
      const res = await AppCommon.apiFetch('/api/admin/meters', {
        method: 'PUT',
        body: JSON.stringify({ id, action: 'status', status: newStatus })
      });
      AppCommon.toast(res.message, 'success');
      await Promise.all([loadMeters(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function viewMeterHistory(id) {
    try {
      const res = await AppCommon.apiFetch(`/api/admin/meters?id=${id}`);
      const d = res.data;
      document.getElementById('meterHistoryTitle').textContent = `History: ${d.meter.meterCode} (${d.meter.status})`;
      document.getElementById('meterHistoryBody').innerHTML = `
        <div class="table-wrap"><table><thead><tr><th>Time</th><th>Prev</th><th>Curr</th><th>Units</th><th>Supplied</th><th>V / A</th><th>Tamper</th><th>Source</th></tr></thead>
          <tbody>${(d.readings || []).map(r => `<tr>
            <td>${AppCommon.formatDateTime(r.recordedAt)}</td><td>${r.previousReading}</td><td>${r.currentReading}</td>
            <td>${r.unitsConsumed} kWh</td><td>${r.suppliedEnergyKwh} kWh</td><td>${r.voltage}V / ${r.currentAmp}A</td>
            <td>${r.tamperFlag ? '<span class="pill pill-red">YES</span>' : '<span class="pill pill-green">NO</span>'}</td>
            <td>${AppCommon.escapeHtml(r.readingSource)}</td>
          </tr>`).join('') || '<tr><td colspan="8">No readings recorded.</td></tr>'}</tbody>
        </table></div>`;
      document.getElementById('meterHistoryModal').classList.add('open');
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  // ---- SIMULATION ----
  function renderLiveTelemetryCards() {
    const container = document.getElementById('liveTelemetryCards');
    if (!container) return;
    container.innerHTML = state.meters.slice(0, 4).map(m => `
      <div class="glass-card" style="padding:14px;">
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <strong class="mono">${AppCommon.escapeHtml(m.meterCode)}</strong>
          <span class="pill ${AppCommon.statusPill(m.status)}">${AppCommon.escapeHtml(m.status)}</span>
        </div>
        <div style="font-size:0.78rem;color:var(--text-secondary);margin:4px 0;">${AppCommon.escapeHtml(m.customerName || 'Spare')} • [SIMULATED]</div>
        <div class="mono" style="font-size:1.15rem;color:var(--neon-cyan);">${AppCommon.formatNumber(m.currentReadingKwh, 2)} kWh</div>
        <small class="mono" style="color:var(--text-muted);">${AppCommon.formatNumber(m.lastVoltage, 1)}V | ${AppCommon.formatNumber(m.lastCurrent, 2)}A</small>
      </div>`).join('');
  }

  function applyScenarioPreset(val) {
    if (val === 'SUPPLY_MISMATCH') {
      document.getElementById('simSupplied').value = 100;
      document.getElementById('simUnits').value = 65;
      document.getElementById('simTamperFlag').checked = false;
    } else if (val === 'TAMPER') {
      document.getElementById('simSupplied').value = 30;
      document.getElementById('simUnits').value = 8;
      document.getElementById('simVoltage').value = 192;
      document.getElementById('simTamperFlag').checked = true;
    } else if (val === 'ZERO_CONSUMPTION') {
      document.getElementById('simSupplied').value = 22;
      document.getElementById('simUnits').value = 0;
      document.getElementById('simTamperFlag').checked = false;
    } else if (val === 'SPIKE') {
      document.getElementById('simSupplied').value = 180;
      document.getElementById('simUnits').value = 175;
      document.getElementById('simTamperFlag').checked = false;
    } else if (val === 'DROP') {
      document.getElementById('simSupplied').value = 25;
      document.getElementById('simUnits').value = 5;
      document.getElementById('simTamperFlag').checked = false;
    }
  }

  async function runSimulationTick(quiet = false) {
    try {
      const res = await AppCommon.apiFetch('/api/admin/simulation/tick', { method: 'POST', body: '{}' }, quiet);
      if (!quiet) {
        AppCommon.toast(`Simulated ${res.data.readingsGenerated} meter(s), ${res.data.alertsTriggered} alert(s) triggered.`,
          res.data.alertsTriggered > 0 ? 'warning' : 'success');
      }
      await Promise.all([loadMeters(), loadReadings(), loadDashboard(), loadNotifications()]);
    } catch (err) {
      if (!quiet) AppCommon.toast(err.message, 'error');
    }
  }

  function toggleLiveSimulation() {
    const btn = document.getElementById('simToggleBtn');
    const pill = document.getElementById('simLivePill');
    if (state.simTimer) {
      clearInterval(state.simTimer);
      state.simTimer = null;
      btn.innerHTML = '<i class="fa-solid fa-play"></i> Start Live Stream';
      pill.innerHTML = '<span class="pulse-dot"></span> Paused';
      AppCommon.toast('Live simulation paused.', 'info');
    } else {
      const ms = Number(document.getElementById('simIntervalSelect').value || 10000);
      runSimulationTick(true);
      state.simTimer = setInterval(() => runSimulationTick(true), ms);
      btn.innerHTML = '<i class="fa-solid fa-stop"></i> Stop Live Stream';
      pill.innerHTML = `<span class="pulse-dot"></span> Streaming (${ms / 1000}s)`;
      AppCommon.toast(`Live simulation active every ${ms / 1000}s.`, 'success');
    }
  }

  async function submitManualReading(e) {
    e.preventDefault();
    try {
      const res = await AppCommon.apiFetch('/api/admin/simulation/manual', {
        method: 'POST',
        body: JSON.stringify({
          meterId: Number(document.getElementById('simMeterSelect').value),
          scenario: document.getElementById('simScenarioSelect').value,
          unitsConsumed: Number(document.getElementById('simUnits').value),
          suppliedEnergyKwh: Number(document.getElementById('simSupplied').value),
          voltage: Number(document.getElementById('simVoltage').value),
          currentAmp: Number(document.getElementById('simCurrent').value),
          tamperFlag: document.getElementById('simTamperFlag').checked
        })
      });
      const alerts = res.data.alerts || [];
      AppCommon.toast(
        alerts.length > 0 ? `Reading recorded! ${alerts.length} theft/anomaly alert(s) flagged.` : 'Simulated reading recorded cleanly.',
        alerts.length > 0 ? 'warning' : 'success'
      );
      await Promise.all([loadMeters(), loadReadings(), loadTheftAlerts(), loadNotifications()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function loadReadings() {
    try {
      const meterId = document.getElementById('readingMeterFilter')?.value || 0;
      const res = await AppCommon.apiFetch(`/api/admin/simulation/readings?meterId=${meterId}&limit=40`, {}, true);
      state.readings = res.data || [];
      document.getElementById('readingsTableBody').innerHTML = state.readings.map(r => `<tr>
        <td class="mono">${AppCommon.escapeHtml(r.meterCode)}</td>
        <td>${AppCommon.escapeHtml(r.customerName || 'Spare')}</td>
        <td class="mono">${AppCommon.formatNumber(r.previousReading, 2)}</td>
        <td class="mono">${AppCommon.formatNumber(r.currentReading, 2)}</td>
        <td class="mono" style="color:var(--neon-cyan);">${AppCommon.formatNumber(r.unitsConsumed, 2)} kWh</td>
        <td class="mono">${AppCommon.formatNumber(r.suppliedEnergyKwh, 2)} kWh</td>
        <td class="mono">${AppCommon.formatNumber(r.voltage, 1)}V / ${AppCommon.formatNumber(r.currentAmp, 2)}A</td>
        <td>${r.tamperFlag ? '<span class="pill pill-red">TAMPER</span>' : '<span class="pill pill-green">OK</span>'}</td>
        <td><span class="pill pill-muted">${AppCommon.escapeHtml(r.readingSource)}</span></td>
        <td>${AppCommon.formatDateTime(r.recordedAt)}</td>
      </tr>`).join('');
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  // ---- THEFT ALERTS ----
  async function loadTheftAlerts() {
    try {
      const status = document.getElementById('theftStatusFilter')?.value || 'ALL';
      const res = await AppCommon.apiFetch(`/api/admin/theft?status=${encodeURIComponent(status)}`, {}, true);
      state.alerts = res.data.alerts || [];
      renderTheftAlerts();
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function renderTheftAlerts() {
    const q = state.searchQuery;
    const list = state.alerts.filter(a =>
      !q || [a.meterCode, a.customerName, a.detectionType, a.investigationStatus].some(v => (v || '').toLowerCase().includes(q)));
    document.getElementById('theftTableBody').innerHTML = list.length
      ? list.map(a => `<tr>
          <td class="mono"><strong>${AppCommon.escapeHtml(a.meterCode)}</strong></td>
          <td>${AppCommon.escapeHtml(a.customerName)}</td>
          <td>${AppCommon.escapeHtml(a.detectionType)}</td>
          <td class="mono">${AppCommon.formatNumber(a.previousReading, 2)}</td>
          <td class="mono">${AppCommon.formatNumber(a.currentReading, 2)}</td>
          <td class="mono" style="color:var(--warn-amber);">${AppCommon.formatNumber(a.differenceKwh, 2)} (${AppCommon.formatNumber(a.variancePercent, 1)}%)</td>
          <td>${AppCommon.formatDateTime(a.detectedAt)}</td>
          <td><span class="pill ${AppCommon.statusPill(a.severity)}">${AppCommon.escapeHtml(a.severity)}</span></td>
          <td><span class="pill ${AppCommon.statusPill(a.investigationStatus)}">${AppCommon.escapeHtml(a.investigationStatus)}</span></td>
          <td><button class="btn btn-sm btn-primary" onclick="AdminApp.openInvestigateModal(${a.id})">Investigate</button></td>
        </tr>`).join('')
      : '<tr><td colspan="10" style="text-align:center;color:var(--text-muted);">No alerts match filter.</td></tr>';
  }

  function openInvestigateModal(alertId) {
    const a = state.alerts.find(x => x.id === alertId);
    if (!a) return;
    document.getElementById('invAlertId').value = a.id;
    document.getElementById('invAlertSummary').innerHTML =
      `<div><strong>${AppCommon.escapeHtml(a.meterCode)} — ${AppCommon.escapeHtml(a.detectionType)}</strong><br><small>${AppCommon.escapeHtml(a.description)}</small></div>`;
    document.getElementById('invStatus').value = a.investigationStatus;
    document.getElementById('invRemarks').value = a.adminRemarks || '';
    document.getElementById('investigateModal').classList.add('open');
  }

  async function submitInvestigation(e) {
    e.preventDefault();
    try {
      const res = await AppCommon.apiFetch('/api/admin/theft', {
        method: 'PUT',
        body: JSON.stringify({
          id: Number(document.getElementById('invAlertId').value),
          investigationStatus: document.getElementById('invStatus').value,
          adminRemarks: document.getElementById('invRemarks').value.trim()
        })
      });
      AppCommon.toast(res.message, 'success');
      closeModal('investigateModal');
      await Promise.all([loadTheftAlerts(), loadMeters(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  // ---- BILLING & TARIFFS ----
  async function loadBilling() {
    try {
      const status = document.getElementById('billStatusFilter')?.value || 'ALL';
      const res = await AppCommon.apiFetch(`/api/admin/billing?status=${encodeURIComponent(status)}`, {}, true);
      state.bills = res.data.bills || [];
      state.tariffs = res.data.tariffs || [];
      renderTariffs();
      renderBills();
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function renderTariffs() {
    document.getElementById('tariffsGrid').innerHTML = state.tariffs.map(t => `
      <div class="glass-card" style="display:flex;flex-direction:column;gap:10px;">
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <strong>${AppCommon.escapeHtml(t.connectionType)}</strong>
          <span class="pill pill-amber">Demo Tariff</span>
        </div>
        <div class="form-grid" style="gap:8px;">
          <div class="form-field"><label>Rate/kWh (Rs.)</label><input class="input" id="tr_rate_${t.id}" type="number" step="0.1" value="${t.ratePerKwh}"></div>
          <div class="form-field"><label>Fixed (Rs.)</label><input class="input" id="tr_fixed_${t.id}" type="number" step="1" value="${t.fixedCharge}"></div>
          <div class="form-field"><label>Additional (Rs.)</label><input class="input" id="tr_add_${t.id}" type="number" step="1" value="${t.additionalCharge}"></div>
          <div class="form-field"><label>Tax (%)</label><input class="input" id="tr_tax_${t.id}" type="number" step="0.5" value="${t.taxPercent}"></div>
          <div class="form-field"><label>Loss Tolerance (%)</label><input class="input" id="tr_tol_${t.id}" type="number" step="0.5" value="${t.tolerancePercent}"></div>
          <div class="form-field"><label>Drop Threshold (%)</label><input class="input" id="tr_drop_${t.id}" type="number" step="1" value="${t.dropThresholdPercent}"></div>
        </div>
        <input type="hidden" id="tr_spike_${t.id}" value="${t.spikeMultiplier}">
        <input type="hidden" id="tr_name_${t.id}" value="${AppCommon.escapeHtml(t.tariffName)}">
        <button class="btn btn-sm btn-neon" onclick="AdminApp.saveTariff(${t.id})"><i class="fa-solid fa-floppy-disk"></i> Save Tariff &amp; Thresholds</button>
      </div>`).join('');
  }

  async function saveTariff(id) {
    try {
      const res = await AppCommon.apiFetch('/api/admin/billing/tariff', {
        method: 'PUT',
        body: JSON.stringify({
          id,
          tariffName: document.getElementById(`tr_name_${id}`).value,
          ratePerKwh: Number(document.getElementById(`tr_rate_${id}`).value),
          fixedCharge: Number(document.getElementById(`tr_fixed_${id}`).value),
          additionalCharge: Number(document.getElementById(`tr_add_${id}`).value),
          taxPercent: Number(document.getElementById(`tr_tax_${id}`).value),
          tolerancePercent: Number(document.getElementById(`tr_tol_${id}`).value),
          dropThresholdPercent: Number(document.getElementById(`tr_drop_${id}`).value),
          spikeMultiplier: Number(document.getElementById(`tr_spike_${id}`).value)
        })
      });
      AppCommon.toast(res.message, 'success');
      state.tariffs = res.data;
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function generateBills() {
    try {
      const customerId = Number(document.getElementById('billCustomerSelect').value || 0);
      const billingMonth = document.getElementById('billMonthInput').value;
      const res = await AppCommon.apiFetch('/api/admin/billing/generate', {
        method: 'POST',
        body: JSON.stringify({ customerId, billingMonth })
      });
      AppCommon.toast(res.message, 'success');
      await Promise.all([loadBilling(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  function renderBills() {
    const q = state.searchQuery;
    const list = state.bills.filter(b =>
      !q || [b.billNumber, b.customerName, b.meterCode, b.billingMonth].some(v => (v || '').toLowerCase().includes(q)));
    document.getElementById('billsTableBody').innerHTML = list.length
      ? list.map(b => `<tr>
          <td class="mono">${AppCommon.escapeHtml(b.billNumber)}</td>
          <td>${AppCommon.escapeHtml(b.customerName)}</td>
          <td class="mono">${AppCommon.escapeHtml(b.meterCode)}</td>
          <td>${AppCommon.escapeHtml(b.billingMonth)}</td>
          <td class="mono">${AppCommon.formatNumber(b.unitsConsumed, 2)}</td>
          <td class="mono"><strong>Rs. ${AppCommon.formatNumber(b.totalAmount, 2)}</strong></td>
          <td><span class="pill ${AppCommon.statusPill(b.status)}">${AppCommon.escapeHtml(b.status)}</span></td>
          <td>${AppCommon.escapeHtml(b.dueDate)}</td>
          <td>
            <div class="toolbar">
              ${b.status !== 'PAID' ? `<button class="btn btn-sm btn-neon" onclick="AdminApp.markBillPaid(${b.id})">Mark Paid</button>` : ''}
              <button class="btn btn-sm" onclick='AdminApp.downloadBill(${b.id})' title="Download Receipt"><i class="fa-solid fa-download"></i></button>
              <button class="btn btn-sm" onclick='AdminApp.printBillById(${b.id})' title="Print Bill"><i class="fa-solid fa-print"></i></button>
            </div>
          </td>
        </tr>`).join('')
      : '<tr><td colspan="9" style="text-align:center;color:var(--text-muted);">No bills found.</td></tr>';
  }

  async function markBillPaid(billId) {
    try {
      const res = await AppCommon.apiFetch('/api/admin/billing/pay', {
        method: 'POST',
        body: JSON.stringify({ billId, paymentMethod: 'UPI' })
      });
      AppCommon.toast(res.message, 'success');
      await Promise.all([loadBilling(), loadDashboard()]);
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  function downloadBill(id) {
    const b = state.bills.find(x => x.id === id);
    if (b) AppCommon.downloadReceipt(b);
  }
  function printBillById(id) {
    const b = state.bills.find(x => x.id === id);
    if (b) AppCommon.printBill(b);
  }

  // ---- REPORTS ----
  async function loadReports() {
    try {
      const res = await AppCommon.apiFetch('/api/admin/reports');
      state.reports = res.data;
      renderReportTable();
    } catch (e) {
      AppCommon.toast(e.message, 'error');
    }
  }

  function renderReportTable() {
    if (!state.reports) return;
    const type = document.getElementById('reportTypeSelect').value;
    const head = document.getElementById('reportHead');
    const body = document.getElementById('reportBody');

    if (type === 'daily') {
      head.innerHTML = '<tr><th>Date</th><th>Label</th><th>Units (kWh)</th><th>Avg Efficiency</th></tr>';
      body.innerHTML = state.reports.daily.map(r => `<tr><td>${r.date}</td><td>${r.label}</td><td class="mono">${r.units}</td><td>${r.efficiency}/100</td></tr>`).join('');
    } else if (type === 'weekly') {
      head.innerHTML = '<tr><th>Week</th><th>Total Units (kWh)</th></tr>';
      body.innerHTML = state.reports.weekly.map(r => `<tr><td>${r.label}</td><td class="mono">${r.units}</td></tr>`).join('');
    } else if (type === 'monthly') {
      head.innerHTML = '<tr><th>Month</th><th>Period</th><th>Total Units (kWh)</th></tr>';
      body.innerHTML = state.reports.monthly.map(r => `<tr><td>${r.month}</td><td>${r.label}</td><td class="mono">${r.units}</td></tr>`).join('');
    } else if (type === 'customer') {
      head.innerHTML = '<tr><th>Code</th><th>Customer</th><th>Type</th><th>Total Units (kWh)</th><th>Efficiency Score</th></tr>';
      body.innerHTML = state.reports.customerWise.map(r => `<tr><td class="mono">${r.customerCode}</td><td>${AppCommon.escapeHtml(r.customerName)}</td><td>${r.connectionType}</td><td class="mono">${r.totalUnits}</td><td>${r.efficiencyScore}/100</td></tr>`).join('');
    } else if (type === 'meter') {
      head.innerHTML = '<tr><th>Meter</th><th>Type</th><th>Status</th><th>Customer</th><th>Curr Reading</th><th>Logged Units</th><th>Peak Load</th></tr>';
      body.innerHTML = state.reports.meterWise.map(r => `<tr><td class="mono">${r.meterCode}</td><td>${r.meterType}</td><td>${r.status}</td><td>${AppCommon.escapeHtml(r.customerName)}</td><td class="mono">${r.currentReadingKwh}</td><td class="mono">${r.loggedUnits}</td><td>${r.peakLoadKw} kW</td></tr>`).join('');
    } else if (type === 'theft') {
      head.innerHTML = '<tr><th>Meter</th><th>Customer</th><th>Type</th><th>Diff (kWh)</th><th>Severity</th><th>Status</th><th>Date</th></tr>';
      body.innerHTML = state.reports.theft.map(r => `<tr><td class="mono">${r.meterCode}</td><td>${AppCommon.escapeHtml(r.customerName)}</td><td>${AppCommon.escapeHtml(r.detectionType)}</td><td class="mono">${r.differenceKwh}</td><td>${r.severity}</td><td>${r.investigationStatus}</td><td>${AppCommon.formatDateTime(r.detectedAt)}</td></tr>`).join('');
    } else {
      head.innerHTML = '<tr><th>Bill No</th><th>Customer</th><th>Month</th><th>Units</th><th>Total (INR)</th><th>Status</th><th>Due Date</th></tr>';
      body.innerHTML = state.reports.revenue.map(r => `<tr><td class="mono">${r.billNumber}</td><td>${AppCommon.escapeHtml(r.customerName)}</td><td>${r.billingMonth}</td><td class="mono">${r.unitsConsumed}</td><td class="mono">Rs. ${AppCommon.formatNumber(r.totalAmount, 2)}</td><td>${r.status}</td><td>${r.dueDate}</td></tr>`).join('');
    }
  }

  function exportReportCsv() {
    const type = document.getElementById('reportTypeSelect').value;
    window.location.href = AppCommon.url(`/api/admin/reports?format=csv&type=${encodeURIComponent(type)}`);
  }

  // ---- NOTIFICATIONS ----
  async function loadNotifications() {
    try {
      const res = await AppCommon.apiFetch('/api/notifications', {}, true);
      if (!res || !res.data) return;
      state.notifications = res.data.notifications || [];
      const unread = res.data.unreadCount || 0;
      const badge = document.getElementById('notifBadge');
      if (badge) {
        badge.style.display = unread > 0 ? 'grid' : 'none';
        badge.textContent = unread;
      }
      const list = document.getElementById('notificationsList');
      if (list) {
        list.innerHTML = state.notifications.length
          ? state.notifications.map(n => `
            <div class="glass-card" style="padding:14px;opacity:${n.read ? 0.68 : 1};border-left:3px solid ${n.severity === 'CRITICAL' ? 'var(--danger-rose)' : (n.severity === 'WARNING' ? 'var(--warn-amber)' : 'var(--neon-cyan)')};">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
                <strong>${AppCommon.escapeHtml(n.title)}</strong>
                <div class="toolbar">
                  <span class="pill ${AppCommon.statusPill(n.severity)}">${AppCommon.escapeHtml(n.category)}</span>
                  ${!n.read ? `<button class="btn btn-sm" onclick="AdminApp.markNotifRead(${n.id})">Read</button>` : ''}
                </div>
              </div>
              <p style="font-size:0.84rem;color:var(--text-secondary);margin:6px 0;">${AppCommon.escapeHtml(n.message)}</p>
              <small style="color:var(--text-muted);">${AppCommon.formatDateTime(n.createdAt)}</small>
            </div>`).join('')
          : '<div style="color:var(--text-muted);">No notifications yet.</div>';
      }
    } catch (_) {}
  }

  async function markNotifRead(id) {
    await AppCommon.apiFetch('/api/notifications/read', { method: 'POST', body: JSON.stringify({ id }) }, true);
    loadNotifications();
  }

  async function markAllNotificationsRead() {
    await AppCommon.apiFetch('/api/notifications/read', { method: 'POST', body: JSON.stringify({ all: true }) });
    loadNotifications();
  }

  function closeModal(id) {
    document.getElementById(id).classList.remove('open');
  }

  return {
    init,
    switchView,
    onGlobalSearch,
    toggleTrendMode,
    setCustomerPage,
    openCustomerModal,
    saveCustomer,
    viewCustomerDetails,
    deleteCustomer,
    openMeterModal,
    saveMeter,
    toggleMeterStatus,
    viewMeterHistory,
    loadMeters,
    applyScenarioPreset,
    runSimulationTick,
    toggleLiveSimulation,
    submitManualReading,
    loadReadings,
    loadTheftAlerts,
    openInvestigateModal,
    submitInvestigation,
    loadBilling,
    saveTariff,
    generateBills,
    markBillPaid,
    downloadBill,
    printBillById,
    renderReportTable,
    exportReportCsv,
    markNotifRead,
    markAllNotificationsRead,
    closeModal
  };
})();

document.addEventListener('DOMContentLoaded', AdminApp.init);
