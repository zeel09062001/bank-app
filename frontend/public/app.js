const API = "/api";
const $ = (id) => document.getElementById(id);

let accounts = [];
let selectedId = null;
let modalMode = null;

const inr = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", minimumFractionDigits: 2 });
const inrShort = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 0 });
const AVATAR_COLORS = ["#6366f1", "#0ea5e9", "#10b981", "#f59e0b", "#ec4899", "#8b5cf6", "#14b8a6", "#ef4444"];

async function api(path, opts = {}) {
  const res = await fetch(API + path, { headers: { "Content-Type": "application/json" }, ...opts });
  const data = res.status === 204 ? null : await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data?.error || res.statusText);
  return data;
}

function toast(msg) {
  const t = $("toast");
  t.textContent = msg;
  t.classList.add("show");
  clearTimeout(t._t);
  t._t = setTimeout(() => t.classList.remove("show"), 2400);
}

const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const initials = (n) => n.split(/\s+/).map((w) => w[0]).slice(0, 2).join("").toUpperCase();
const colorFor = (id) => AVATAR_COLORS[id % AVATAR_COLORS.length];

function fmtDate(iso) {
  const d = new Date(iso);
  return d.toLocaleDateString("en-IN", { day: "numeric", month: "short" }) + " · " +
         d.toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" });
}

/* ---------- Rendering ---------- */
function renderAccounts() {
  $("account-list").innerHTML = accounts.map((a) => `
    <button class="acc-item ${a.id === selectedId ? "active" : ""}" data-id="${a.id}">
      <span class="avatar" style="background:${colorFor(a.id)}">${esc(initials(a.holder_name))}</span>
      <span class="acc-info">
        <span class="acc-name">${esc(a.holder_name)}</span>
        <span class="acc-sub">${a.account_number} · ${a.account_type}</span>
      </span>
      <span class="acc-bal">${inrShort.format(a.balance)}</span>
    </button>`).join("");

  const has = accounts.length > 0;
  $("empty-state").classList.toggle("hidden", has);
  $("account-view").classList.toggle("hidden", !has);
}

function renderSelected() {
  const a = accounts.find((x) => x.id === selectedId);
  if (!a) return;
  $("greeting").textContent = `Welcome back, ${a.holder_name.split(" ")[0]} 👋`;
  $("bank-card").classList.toggle("current", a.account_type === "current");
  $("card-type").textContent = a.account_type;
  $("card-balance").textContent = inr.format(a.balance);
  $("card-name").textContent = a.holder_name;
  $("card-number").textContent = a.account_number;
}

const TXN_META = {
  deposit:      { icon: "↓", cls: "credit", sign: "+", label: () => "Deposit" },
  transfer_in:  { icon: "⇲", cls: "credit", sign: "+", label: (t) => `Received from ${t.counterparty}` },
  withdrawal:   { icon: "↑", cls: "debit",  sign: "−", label: () => "Withdrawal" },
  transfer_out: { icon: "⇱", cls: "debit",  sign: "−", label: (t) => `Sent to ${t.counterparty}` },
};

async function loadTransactions() {
  if (!selectedId) return;
  const txns = await api(`/accounts/${selectedId}/transactions`);
  let tin = 0, tout = 0;
  txns.forEach((t) => (TXN_META[t.type].cls === "credit" ? (tin += t.amount) : (tout += t.amount)));
  $("stat-in").textContent = `In ${inrShort.format(tin)}`;
  $("stat-out").textContent = `Out ${inrShort.format(tout)}`;
  $("txn-empty").classList.toggle("hidden", txns.length > 0);
  $("txn-list").innerHTML = txns.map((t) => {
    const m = TXN_META[t.type];
    return `
      <div class="txn">
        <div class="t-icon ${m.cls}">${m.icon}</div>
        <div>
          <div class="t-title">${esc(m.label(t))}</div>
          <div class="t-sub">${esc(t.description || "")} · ${fmtDate(t.created_at)}</div>
        </div>
        <div class="t-amt ${m.cls}">
          ${m.sign}${inr.format(t.amount)}
          <div class="t-bal">Bal ${inr.format(t.balance_after)}</div>
        </div>
      </div>`;
  }).join("");
}

async function loadSummary() {
  const s = await api("/summary");
  $("sum-total").textContent = inrShort.format(s.total_balance);
  $("sum-accounts").textContent = s.accounts;
  $("sum-txns").textContent = s.transactions;
}

async function refresh() {
  try {
    accounts = await api("/accounts");
    if (!accounts.find((a) => a.id === selectedId)) selectedId = accounts[0]?.id ?? null;
    renderAccounts();
    renderSelected();
    await Promise.all([loadTransactions(), loadSummary()]);
  } catch (e) {
    toast("Could not load data: " + e.message);
  }
}

async function checkHealth() {
  try {
    const info = await api("/info");
    $("status").className = "status ok";
    $("status-text").textContent = "All systems operational";
    $("pod-name").textContent = info.pod;
    $("db-info").textContent = info.db;
  } catch {
    $("status").className = "status err";
    $("status-text").textContent = "API unreachable";
  }
}

/* ---------- Modal ---------- */
const amountField = (label = "Amount") => `
  <div class="field">
    <label>${label}</label>
    <div class="amount-wrap"><span>₹</span><input name="amount" type="number" step="0.01" min="0.01" placeholder="0.00" required /></div>
    <div class="quick">${[500, 1000, 5000, 10000].map((v) => `<button type="button" data-amt="${v}">₹${v.toLocaleString("en-IN")}</button>`).join("")}</div>
  </div>`;
const noteField = `<div class="field"><label>Note (optional)</label><input name="description" maxlength="140" placeholder="e.g. Rent, Salary, Groceries" /></div>`;

const MODALS = {
  open: {
    title: "Open new account",
    submit: "Open account",
    fields: () => `
      <div class="field"><label>Account holder name</label><input name="holder_name" maxlength="100" placeholder="e.g. Priya Sharma" required /></div>
      <div class="field"><label>Account type</label>
        <select name="account_type"><option value="savings">Savings</option><option value="current">Current</option></select></div>
      <div class="field"><label>Initial deposit (optional)</label>
        <div class="amount-wrap"><span>₹</span><input name="initial_deposit" type="number" step="0.01" min="0" placeholder="0.00" /></div></div>`,
    run: async (f) => {
      const acc = await api("/accounts", { method: "POST", body: JSON.stringify({
        holder_name: f.holder_name, account_type: f.account_type, initial_deposit: f.initial_deposit || 0 }) });
      selectedId = acc.id;
      return `Account ${acc.account_number} opened`;
    },
  },
  deposit: {
    title: "Deposit money",
    submit: "Deposit",
    fields: () => amountField() + noteField,
    run: async (f) => {
      await api(`/accounts/${selectedId}/deposit`, { method: "POST", body: JSON.stringify(f) });
      return `${inr.format(f.amount)} deposited`;
    },
  },
  withdraw: {
    title: "Withdraw money",
    submit: "Withdraw",
    fields: () => amountField() + `<p class="hint">Available: ${inr.format(accounts.find((a) => a.id === selectedId).balance)}</p>` + noteField,
    run: async (f) => {
      await api(`/accounts/${selectedId}/withdraw`, { method: "POST", body: JSON.stringify(f) });
      return `${inr.format(f.amount)} withdrawn`;
    },
  },
  transfer: {
    title: "Transfer money",
    submit: "Send money",
    fields: () => {
      const others = accounts.filter((a) => a.id !== selectedId);
      return `
        <div class="field"><label>To account number</label>
          <input name="to_account_number" list="payees" placeholder="NB100000002" required />
          <datalist id="payees">${others.map((a) => `<option value="${a.account_number}">${esc(a.holder_name)}</option>`).join("")}</datalist>
        </div>` + amountField() + noteField;
    },
    run: async (f) => {
      await api("/transfers", { method: "POST", body: JSON.stringify({ ...f, from_account_id: selectedId }) });
      return `${inr.format(f.amount)} sent to ${f.to_account_number.toUpperCase()}`;
    },
  },
};

function openModal(mode) {
  modalMode = mode;
  const m = MODALS[mode];
  $("modal-title").textContent = m.title;
  $("modal-submit").textContent = m.submit;
  $("modal-fields").innerHTML = m.fields();
  $("modal-error").classList.add("hidden");
  $("modal").classList.remove("hidden");
  $("modal-fields").querySelector("input")?.focus();
}
const closeModal = () => $("modal").classList.add("hidden");

$("modal-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const data = Object.fromEntries(new FormData(e.target));
  const btn = $("modal-submit");
  btn.disabled = true;
  try {
    const msg = await MODALS[modalMode].run(data);
    closeModal();
    toast("✓ " + msg);
    await refresh();
  } catch (err) {
    $("modal-error").textContent = err.message;
    $("modal-error").classList.remove("hidden");
  } finally {
    btn.disabled = false;
  }
});

$("modal-fields").addEventListener("click", (e) => {
  const amt = e.target.dataset?.amt;
  if (amt) $("modal-form").querySelector('[name="amount"]').value = amt;
});
$("modal-close").addEventListener("click", closeModal);
$("modal").addEventListener("click", (e) => { if (e.target.id === "modal") closeModal(); });
document.addEventListener("keydown", (e) => { if (e.key === "Escape") closeModal(); });

/* ---------- Events ---------- */
$("account-list").addEventListener("click", async (e) => {
  const item = e.target.closest(".acc-item");
  if (!item) return;
  selectedId = Number(item.dataset.id);
  renderAccounts();
  renderSelected();
  await loadTransactions();
});
document.querySelectorAll("[data-modal]").forEach((b) => b.addEventListener("click", () => openModal(b.dataset.modal)));
$("open-account-btn").addEventListener("click", () => openModal("open"));
$("empty-open-btn").addEventListener("click", () => openModal("open"));
$("copy-acc").addEventListener("click", async () => {
  const a = accounts.find((x) => x.id === selectedId);
  try { await navigator.clipboard.writeText(a.account_number); toast("Account number copied"); }
  catch { toast(a.account_number); }
});

refresh();
checkHealth();
setInterval(checkHealth, 15000);
