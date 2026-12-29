/**
 * Customer Portal controller strictly scoped to the logged-in customer.
 */
const CustomerApp = (() => {
  const state = { data: null, charts: {} };

  async function init() {
    AppCommon.initThemeToggle();
    document.querySelectorAll('.nav-item[data-view]').forEach(btn => {
      btn.addEventListener('click', () => switchView(btn.dataset.view));
    });

    const sess = await AppCommon.apiFetch('/api/auth/session', {}, true);
    if (!sess || !sess.data || !sess.data.authenticated) {
      window.location.href = AppCommon.url('/login.html?tab=customer');
      return;
    }
    if (sess.data.role === 'ADMIN') {
      window.location.href = AppCommon.url('/admin/dashboard.html');
      return;
    }

    await Promise.all([loadDashboard(), loadNotifications()]);
    setInterval(loadNotifications, 15000);
  }

  function switchView(viewName) {
    document.querySelectorAll('.nav-item[data-view]').forEach(b => {
      b.classList.toggle('active', b.dataset.view === viewName);
    });
    document.querySelectorAll('.view-section').forEach(sec => {
      sec.classList.toggle('active', sec.id === 'view-' + viewName);
    });
    document.getElementById('sidebar').classList.remove('open');
  }

  async function loadDashboard() {
    try {
      const res = await AppCommon.apiFetch('/api/customer/dashboard');
      state.data = res.data;
      const c = res.data.customer;
      const m = res.data.meter;
      const ins = res.data.insights;

      document.getElementById('welcomeHeading').textContent = `Welcome, ${c.fullName}`;
      document.getElementById('custSidebarName').textContent = c.fullName;
      document.getElementById('custSidebarCode').textContent = c.customerCode;

      AppCommon.animateCounter(document.getElementById('cKpiCurMonth'), ins.currentMonthUnits, 1, '', ' kWh');
      AppCommon.animateCounter(document.getElementById('cKpiPrevMonth'), ins.previousMonthUnits, 1, '', ' kWh');
      AppCommon.animateCounter(document.getElementById('cKpiEstBill'), ins.estimatedBillAmount, 2, 'Rs. ');
      document.getElementById('cKpiEfficiency').textContent = `${ins.efficiencyScore}/100`;
      document.getElementById('cKpiPeakMeta').textContent =
        `Peak hour: ${ins.peakHour}:00 • Forecast: ${AppCommon.formatNumber(ins.projectedNextMonthUnits, 1)} kWh (Est.)`;

      document.getElementById('custInfoCard').innerHTML = `
        <div class="section-header"><h3>Customer Information</h3><span class="pill ${AppCommon.statusPill(c.status)}">${AppCommon.escapeHtml(c.status)}</span></div>
        <div style="display:grid;gap:8px;font-size:0.9rem;">
          <div><strong>Customer ID:</strong> <span class="mono">${AppCommon.escapeHtml(c.customerCode)}</span></div>
          <div><strong>Email:</strong> ${AppCommon.escapeHtml(c.email)}</div>
          <div><strong>Phone:</strong> ${AppCommon.escapeHtml(c.phone || 'Not provided')}</div>
          <div><strong>Address:</strong> ${AppCommon.escapeHtml(c.address)}, ${AppCommon.escapeHtml(c.city)} - ${AppCommon.escapeHtml(c.pincode)}</div>
          <div><strong>Connection Type:</strong> <span class="pill pill-blue">${AppCommon.escapeHtml(c.connectionType)}</span></div>
        </div>`;

      document.getElementById('meterInfoCard').innerHTML = m ? `
        <div class="section-header"><h3>Smart Meter Information</h3><span class="pill ${AppCommon.statusPill(m.status)}">${AppCommon.escapeHtml(m.status)}</span></div>
        <div style="display:grid;gap:8px;font-size:0.9rem;">
          <div><strong>Meter ID:</strong> <span class="mono">${AppCommon.escapeHtml(m.meterCode)}</span> <span class="pill pill-cyan">SIMULATED</span></div>
          <div><strong>Feeder Location:</strong> ${AppCommon.escapeHtml(m.location)}</div>
          <div><strong>Cumulative Reading:</strong> <span class="mono" style="color:var(--neon-cyan);">${AppCommon.formatNumber(m.currentReadingKwh, 2)} kWh</span></div>
          <div><strong>Live Telemetry:</strong> <span class="mono">${AppCommon.formatNumber(m.lastVoltage, 1)} V | ${AppCommon.formatNumber(m.lastCurrent, 2)} A</span></div>
          <div><strong>Last Reading:</strong> ${AppCommon.formatDateTime(m.lastReadingAt)}</div>
        </div>`
        : '<div style="color:var(--text-muted);">No smart meter assigned yet.</div>';

      document.getElementById('recommendationsList').innerHTML = (ins.recommendations || []).map(rec => `
        <div class="notice-banner"><i class="fa-solid fa-lightbulb" style="color:var(--neon-green);"></i><span>${AppCommon.escapeHtml(rec)}</span></div>`).join('');

      renderCharts(res.data);
      renderUsageHistory(res.data.dailyHistory || []);
      renderBills(res.data.bills || []);
      renderAlerts(res.data.alerts || []);

      // Populate profile form
      document.getElementById('profName').value = c.fullName;
      document.getElementById('profPhone').value = c.phone || '';
      document.getElementById('profAddress').value = c.address;
      document.getElementById('profCity').value = c.city;
      document.getElementById('profPincode').value = c.pincode;
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  function renderChart(id, cfg) {
    const canvas = document.getElementById(id);
    if (!canvas || typeof Chart === 'undefined') return;
    if (state.charts[id]) state.charts[id].destroy();
    Chart.defaults.color = '#94a3b8';
    Chart.defaults.borderColor = 'rgba(255,255,255,0.08)';
    state.charts[id] = new Chart(canvas, cfg);
  }

  function renderCharts(data) {
    renderChart('custMonthlyChart', {
      type: 'bar',
      data: {
        labels: data.monthlyChart.map(x => x.label),
        datasets: [{
          label: 'Monthly Consumption (kWh)',
          data: data.monthlyChart.map(x => x.units),
          backgroundColor: 'rgba(0, 229, 255, 0.55)',
          borderColor: '#00e5ff',
          borderWidth: 1,
          borderRadius: 8
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });

    renderChart('custDailyChart', {
      type: 'line',
      data: {
        labels: data.dailyChart.map(x => x.label),
        datasets: [{
          label: 'Simulated Daily Usage (kWh)',
          data: data.dailyChart.map(x => x.units),
          borderColor: '#00ff9d',
          backgroundColor: 'rgba(0, 255, 157, 0.16)',
          fill: true,
          tension: 0.35
        }]
      },
      options: { responsive: true, maintainAspectRatio: false }
    });
  }

  function renderUsageHistory(list) {
    document.getElementById('custDailyBody').innerHTML = list.length
      ? list.map(r => `<tr>
          <td>${r.recordDate}</td>
          <td class="mono">${AppCommon.escapeHtml(r.meterCode)}</td>
          <td>${r.billingMonth}</td>
          <td class="mono">${AppCommon.formatNumber(r.unitsKwh, 2)}</td>
          <td>${r.peakHour}:00 hrs</td>
          <td>${r.peakLoadKw} kW</td>
          <td><span class="pill pill-green">${r.efficiencyScore}/100</span></td>
        </tr>`).join('')
      : '<tr><td colspan="7" style="text-align:center;color:var(--text-muted);">No daily records yet.</td></tr>';
  }

  function renderBills(bills) {
    document.getElementById('custBillsBody').innerHTML = bills.length
      ? bills.map(b => `<tr>
          <td class="mono">${AppCommon.escapeHtml(b.billNumber)}</td>
          <td>${AppCommon.escapeHtml(b.billingMonth)}</td>
          <td class="mono">${AppCommon.formatNumber(b.unitsConsumed, 2)} kWh</td>
          <td>Rs. ${AppCommon.formatNumber(b.energyCharge, 2)}</td>
          <td>Rs. ${AppCommon.formatNumber(b.fixedCharge + b.additionalCharge + b.taxAmount, 2)}</td>
          <td class="mono"><strong>Rs. ${AppCommon.formatNumber(b.totalAmount, 2)}</strong></td>
          <td><span class="pill ${AppCommon.statusPill(b.status)}">${AppCommon.escapeHtml(b.status)}</span></td>
          <td>${AppCommon.escapeHtml(b.dueDate)}</td>
          <td>
            <div class="toolbar">
              ${b.status !== 'PAID' ? `<button class="btn btn-sm btn-neon" onclick="CustomerApp.openPayModal(${b.id})">Pay Now</button>` : ''}
              <button class="btn btn-sm" onclick="CustomerApp.downloadBill(${b.id})" title="Download Receipt"><i class="fa-solid fa-download"></i></button>
              <button class="btn btn-sm" onclick="CustomerApp.printBill(${b.id})" title="Print"><i class="fa-solid fa-print"></i></button>
            </div>
          </td>
        </tr>`).join('')
      : '<tr><td colspan="9" style="text-align:center;color:var(--text-muted);">No bills generated yet.</td></tr>';
  }

  function renderAlerts(alerts) {
    document.getElementById('custAlertsBody').innerHTML = alerts.length
      ? alerts.map(a => `<tr>
          <td>${AppCommon.escapeHtml(a.detectionType)}</td>
          <td class="mono">${AppCommon.formatNumber(a.differenceKwh, 2)}</td>
          <td><span class="pill ${AppCommon.statusPill(a.severity)}">${AppCommon.escapeHtml(a.severity)}</span></td>
          <td><span class="pill ${AppCommon.statusPill(a.investigationStatus)}">${AppCommon.escapeHtml(a.investigationStatus)}</span></td>
          <td>${AppCommon.formatDateTime(a.detectedAt)}</td>
        </tr>`).join('')
      : '<tr><td colspan="5" style="text-align:center;color:var(--text-muted);">No abnormal alerts on your meter.</td></tr>';
  }

  function openPayModal(billId) {
    const b = (state.data.bills || []).find(x => x.id === billId);
    if (!b) return;
    document.getElementById('payBillId').value = b.id;
    document.getElementById('paySummary').innerHTML =
      `<span>Paying <strong>${AppCommon.escapeHtml(b.billNumber)}</strong> for <strong>Rs. ${AppCommon.formatNumber(b.totalAmount, 2)}</strong></span>`;
    document.getElementById('payModal').classList.add('open');
  }

  async function confirmPay(e) {
    e.preventDefault();
    try {
      const res = await AppCommon.apiFetch('/api/customer/pay', {
        method: 'POST',
        body: JSON.stringify({
          billId: Number(document.getElementById('payBillId').value),
          paymentMethod: document.getElementById('payMethod').value
        })
      });
      AppCommon.toast(res.message, 'success');
      document.getElementById('payModal').classList.remove('open');
      await loadDashboard();
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  function downloadBill(id) {
    const b = (state.data.bills || []).find(x => x.id === id);
    if (b) AppCommon.downloadReceipt(b);
  }
  function printBill(id) {
    const b = (state.data.bills || []).find(x => x.id === id);
    if (b) AppCommon.printBill(b);
  }

  async function saveProfile(e) {
    e.preventDefault();
    try {
      const res = await AppCommon.apiFetch('/api/customer/profile', {
        method: 'PUT',
        body: JSON.stringify({
          fullName: document.getElementById('profName').value.trim(),
          phone: document.getElementById('profPhone').value.trim(),
          address: document.getElementById('profAddress').value.trim(),
          city: document.getElementById('profCity').value.trim(),
          pincode: document.getElementById('profPincode').value.trim(),
          currentPassword: document.getElementById('profCurPass').value,
          newPassword: document.getElementById('profNewPass').value
        })
      });
      AppCommon.toast(res.message, 'success');
      document.getElementById('profCurPass').value = '';
      document.getElementById('profNewPass').value = '';
      await loadDashboard();
    } catch (err) {
      AppCommon.toast(err.message, 'error');
    }
  }

  async function loadNotifications() {
    try {
      const res = await AppCommon.apiFetch('/api/notifications', {}, true);
      if (!res || !res.data) return;
      const unread = res.data.unreadCount || 0;
      const badge = document.getElementById('custNotifBadge');
      badge.style.display = unread > 0 ? 'grid' : 'none';
      badge.textContent = unread;

      const list = res.data.notifications || [];
      document.getElementById('custNotificationsList').innerHTML = list.length
        ? list.map(n => `
          <div class="glass-card" style="padding:14px;opacity:${n.read ? 0.68 : 1};border-left:3px solid ${n.severity === 'CRITICAL' ? 'var(--danger-rose)' : (n.severity === 'WARNING' ? 'var(--warn-amber)' : 'var(--neon-cyan)')};">
            <div style="display:flex;justify-content:space-between;align-items:center;">
              <strong>${AppCommon.escapeHtml(n.title)}</strong>
              <span class="pill ${AppCommon.statusPill(n.severity)}">${AppCommon.escapeHtml(n.category)}</span>
            </div>
            <p style="font-size:0.84rem;color:var(--text-secondary);margin:6px 0;">${AppCommon.escapeHtml(n.message)}</p>
            <small style="color:var(--text-muted);">${AppCommon.formatDateTime(n.createdAt)}</small>
          </div>`).join('')
        : '<div style="color:var(--text-muted);">No notifications.</div>';
    } catch (_) {}
  }

  async function markAllRead() {
    await AppCommon.apiFetch('/api/notifications/read', { method: 'POST', body: JSON.stringify({ all: true }) });
    loadNotifications();
  }

  return {
    init,
    switchView,
    openPayModal,
    confirmPay,
    downloadBill,
    printBill,
    saveProfile,
    markAllRead
  };
})();

document.addEventListener('DOMContentLoaded', CustomerApp.init);
