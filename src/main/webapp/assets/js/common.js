/**
 * Shared frontend helpers: API client, theme toggle, animated counters,
 * notifications drawer, toast feedback, and printable bill receipt utilities.
 */
const AppCommon = (() => {
  const pathParts = window.location.pathname.split('/');
  const appCtx = (pathParts.length > 1 && pathParts[1] === 'intelligent-power-system')
    ? '/intelligent-power-system'
    : '';

  function url(path) {
    if (path.startsWith('http')) return path;
    return appCtx + (path.startsWith('/') ? path : '/' + path);
  }

  function showLoader(show) {
    const el = document.getElementById('globalLoader');
    if (el) el.classList.toggle('active', !!show);
  }

  function toast(message, type = 'info') {
    let stack = document.getElementById('toastStack');
    if (!stack) {
      stack = document.createElement('div');
      stack.id = 'toastStack';
      stack.className = 'toast-stack';
      document.body.appendChild(stack);
    }
    const colors = {
      success: 'var(--neon-green)',
      error: 'var(--danger-rose)',
      warning: 'var(--warn-amber)',
      info: 'var(--neon-cyan)'
    };
    const icons = {
      success: 'fa-circle-check',
      error: 'fa-circle-exclamation',
      warning: 'fa-triangle-exclamation',
      info: 'fa-bolt'
    };
    const item = document.createElement('div');
    item.className = 'toast';
    item.style.borderLeft = `3px solid ${colors[type] || colors.info}`;
    item.innerHTML = `<i class="fa-solid ${icons[type] || icons.info}" style="color:${colors[type] || colors.info}"></i>
                      <span>${escapeHtml(message)}</span>`;
    stack.appendChild(item);
    setTimeout(() => item.remove(), 4200);
  }

  async function apiFetch(endpoint, options = {}, quiet = false) {
    if (!quiet) showLoader(true);
    try {
      const opts = {
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
        ...options
      };
      const resp = await fetch(url(endpoint), opts);
      const data = await resp.json().catch(() => ({}));
      if (resp.status === 401 && !endpoint.includes('/api/auth/')) {
        window.location.href = url('/login.html');
        return null;
      }
      if (!resp.ok || data.success === false) {
        throw new Error(data.error || `Request failed (${resp.status})`);
      }
      return data;
    } finally {
      if (!quiet) showLoader(false);
    }
  }

  function escapeHtml(val) {
    if (val === null || val === undefined) return '';
    return String(val)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatNumber(n, decimals = 0) {
    const num = Number(n || 0);
    return num.toLocaleString('en-IN', {
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals
    });
  }

  function formatDateTime(ts) {
    if (!ts) return '—';
    const d = new Date(ts);
    if (isNaN(d.getTime())) return String(ts);
    return d.toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
  }

  function animateCounter(el, target, decimals = 0, prefix = '', suffix = '') {
    if (!el) return;
    const end = Number(target || 0);
    const duration = 650;
    const startTime = performance.now();
    function step(now) {
      const progress = Math.min((now - startTime) / duration, 1);
      const eased = 1 - Math.pow(1 - progress, 3);
      const current = end * eased;
      el.textContent = `${prefix}${formatNumber(current, decimals)}${suffix}`;
      if (progress < 1) requestAnimationFrame(step);
      else el.textContent = `${prefix}${formatNumber(end, decimals)}${suffix}`;
    }
    requestAnimationFrame(step);
  }

  function initThemeToggle(btnId = 'themeToggleBtn') {
    const saved = localStorage.getItem('ips_theme') || 'dark';
    document.documentElement.setAttribute('data-theme', saved);
    updateThemeIcon(btnId, saved);
    const btn = document.getElementById(btnId);
    if (btn) {
      btn.addEventListener('click', () => {
        const next = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
        document.documentElement.setAttribute('data-theme', next);
        localStorage.setItem('ips_theme', next);
        updateThemeIcon(btnId, next);
      });
    }
  }

  function updateThemeIcon(btnId, theme) {
    const btn = document.getElementById(btnId);
    if (!btn) return;
    btn.innerHTML = theme === 'dark'
      ? '<i class="fa-solid fa-sun"></i>'
      : '<i class="fa-solid fa-moon"></i>';
    btn.title = theme === 'dark' ? 'Switch to Light Glass Theme' : 'Switch to Dark Cyber Theme';
  }

  async function logout() {
    try {
      await apiFetch('/api/auth/logout', { method: 'POST' });
    } catch (_) {}
    window.location.href = url('/login.html');
  }

  function statusPill(status) {
    const s = String(status || '').toUpperCase();
    if (['ACTIVE', 'PAID', 'NORMAL', 'RESOLVED', 'SUCCESS'].includes(s)) return 'pill-green';
    if (['UNDER INVESTIGATION', 'PENDING', 'UNPAID'].includes(s)) return 'pill-amber';
    if (['SUSPICIOUS', 'CONFIRMED', 'HIGH', 'CRITICAL', 'OVERDUE', 'DISCONNECTED'].includes(s)) return 'pill-red';
    if (['INACTIVE', 'LOW'].includes(s)) return 'pill-muted';
    return 'pill-cyan';
  }

  function buildReceiptHtml(bill) {
    return `<!DOCTYPE html><html><head><meta charset="UTF-8"><title>Receipt ${escapeHtml(bill.billNumber)}</title>
      <style>
        body{font-family:Inter,Arial,sans-serif;padding:32px;color:#0f172a;max-width:740px;margin:auto}
        .hdr{display:flex;justify-content:space-between;border-bottom:2px solid #0284c7;padding-bottom:14px;margin-bottom:20px}
        .grid{display:grid;grid-template-columns:1fr 1fr;gap:14px;margin-bottom:20px;font-size:14px}
        table{width:100%;border-collapse:collapse;margin-top:14px}
        th,td{padding:10px;border:1px solid #cbd5e1;text-align:left;font-size:14px}
        th{background:#f1f5f9}
        .total{font-size:18px;font-weight:700;color:#0284c7}
        .note{margin-top:20px;font-size:12px;color:#475569;border-top:1px dashed #cbd5e1;padding-top:10px}
      </style></head><body>
      <div class="hdr">
        <div><h2 style="margin:0;color:#0284c7">Intelligent Power Consumption System</h2><small>Smart Grid Billing Receipt (Demonstration Tariff)</small></div>
        <div style="text-align:right"><strong>${escapeHtml(bill.billNumber)}</strong><br><small>Status: ${escapeHtml(bill.status)}</small></div>
      </div>
      <div class="grid">
        <div><strong>Customer:</strong> ${escapeHtml(bill.customerName)} (${escapeHtml(bill.customerCode)})<br><strong>Address:</strong> ${escapeHtml(bill.customerAddress || '')}</div>
        <div><strong>Meter Code:</strong> ${escapeHtml(bill.meterCode)}<br><strong>Billing Month:</strong> ${escapeHtml(bill.billingMonth)}<br><strong>Due Date:</strong> ${escapeHtml(bill.dueDate)}</div>
      </div>
      <table>
        <thead><tr><th>Charge Component</th><th>Details</th><th>Amount (INR)</th></tr></thead>
        <tbody>
          <tr><td>Energy Charge</td><td>${formatNumber(bill.unitsConsumed, 2)} kWh @ Rs. ${formatNumber(bill.ratePerKwh, 2)}/kWh</td><td>Rs. ${formatNumber(bill.energyCharge, 2)}</td></tr>
          <tr><td>Fixed Grid Charge</td><td>Monthly connected load fee</td><td>Rs. ${formatNumber(bill.fixedCharge, 2)}</td></tr>
          <tr><td>Additional Charges</td><td>Metering & simulated telemetry fee</td><td>Rs. ${formatNumber(bill.additionalCharge, 2)}</td></tr>
          <tr><td>Electricity Tax</td><td>Applicable demonstration tax</td><td>Rs. ${formatNumber(bill.taxAmount, 2)}</td></tr>
          <tr><td colspan="2" class="total">Total Payable / Paid</td><td class="total">Rs. ${formatNumber(bill.totalAmount, 2)}</td></tr>
        </tbody>
      </table>
      <p style="margin-top:14px;font-size:13px"><strong>Receipt No:</strong> ${escapeHtml(bill.receiptNumber || 'Pending Payment')} | <strong>Method:</strong> ${escapeHtml(bill.paymentMethod || 'N/A')}</p>
      <div class="note">Note: Generated using configurable demonstration tariffs (not official BESCOM rates) and simulated smart meter telemetry.</div>
      </body></html>`;
  }

  function downloadReceipt(bill) {
    const html = buildReceiptHtml(bill);
    const blob = new Blob([html], { type: 'text/html;charset=utf-8' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `${bill.billNumber || 'electricity-bill'}.html`;
    a.click();
    URL.revokeObjectURL(a.href);
  }

  function printBill(bill) {
    const w = window.open('', '_blank', 'width=820,height=680');
    if (!w) { toast('Please allow pop-ups to print receipt.', 'warning'); return; }
    w.document.write(buildReceiptHtml(bill));
    w.document.close();
    w.focus();
    setTimeout(() => w.print(), 250);
  }

  return {
    url,
    apiFetch,
    toast,
    showLoader,
    escapeHtml,
    formatNumber,
    formatDateTime,
    animateCounter,
    initThemeToggle,
    logout,
    statusPill,
    downloadReceipt,
    printBill
  };
})();
