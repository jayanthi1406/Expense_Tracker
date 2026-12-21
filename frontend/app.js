// Local development serves the frontend on 5500/5173 and calls Spring Boot directly.
// Docker/production serves it through Nginx, which proxies /api to the backend service.
const LOCAL_DEV_PORTS = new Set(["5500", "5173"]);
export const API_BASE_URL = LOCAL_DEV_PORTS.has(window.location.port)
  ? "http://localhost:8080"
  : "";
const EXPENSES_ENDPOINT = `${API_BASE_URL}/api/expenses`;

const ACCOUNTS_KEY = "expense_tracker_accounts";
const SESSION_KEY = "expense_tracker_session";

const state = {
  user: null,
  expenses: [],
  totalExpenses: 0,
  transactionCount: 0,
  loading: false,
  submitting: false,
  deletingIds: new Set(),
};

const els = {
  authView: document.getElementById("auth-view"),
  appShell: document.getElementById("app-shell"),
  tabLogin: document.getElementById("tab-login"),
  tabSignup: document.getElementById("tab-signup"),
  loginForm: document.getElementById("login-form"),
  signupForm: document.getElementById("signup-form"),
  authError: document.getElementById("auth-error"),
  authErrorTitle: document.getElementById("auth-error-title"),
  authErrorMessage: document.getElementById("auth-error-message"),
  userBadge: document.getElementById("user-badge"),
  logoutBtn: document.getElementById("logout-btn"),
  connectionStatus: document.getElementById("connection-status"),
  refreshBtn: document.getElementById("refresh-btn"),
  totalExpenses: document.getElementById("total-expenses"),
  transactionCount: document.getElementById("transaction-count"),
  filteredCount: document.getElementById("filtered-count"),
  globalError: document.getElementById("global-error"),
  globalErrorTitle: document.getElementById("global-error-title"),
  globalErrorMessage: document.getElementById("global-error-message"),
  globalErrorDetails: document.getElementById("global-error-details"),
  dismissErrorBtn: document.getElementById("dismiss-error-btn"),
  form: document.getElementById("expense-form"),
  submitBtn: document.getElementById("submit-btn"),
  dateInput: document.getElementById("date"),
  searchInput: document.getElementById("search-input"),
  monthFilter: document.getElementById("month-filter"),
  categoryFilter: document.getElementById("category-filter"),
  sortSelect: document.getElementById("sort-select"),
  monthlyBreakdown: document.getElementById("monthly-breakdown"),
  monthlyBreakdownTotal: document.getElementById("monthly-breakdown-total"),
  monthlyCategoryList: document.getElementById("monthly-category-list"),
  loadingState: document.getElementById("loading-state"),
  emptyState: document.getElementById("empty-state"),
  tbody: document.getElementById("expense-tbody"),
};

function formatCurrency(value) {
  const num = Number(value ?? 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
  }).format(Number.isFinite(num) ? num : 0);
}

function setConnectionStatus(online) {
  els.connectionStatus.textContent = online ? "API: ONLINE" : "API: OFFLINE";
  els.connectionStatus.classList.toggle("is-online", online);
  els.connectionStatus.classList.toggle("is-offline", !online);
}

function clearErrors() {
  els.globalError.classList.add("hidden");
  els.globalErrorDetails.innerHTML = "";
  document.querySelectorAll(".field-error").forEach((el) => {
    el.textContent = "";
  });
}

function showError(title, message, validationErrors = null) {
  els.globalErrorTitle.textContent = title;
  els.globalErrorMessage.textContent = message || "Request failed.";
  els.globalErrorDetails.innerHTML = "";

  if (validationErrors && typeof validationErrors === "object") {
    for (const [field, msg] of Object.entries(validationErrors)) {
      const fieldErrorEl = Array.from(
        document.querySelectorAll("[data-error-for]")
      ).find((el) => el.dataset.errorFor === field);
      if (fieldErrorEl) {
        fieldErrorEl.textContent = msg;
      }
      const li = document.createElement("li");
      li.textContent = `${field}: ${msg}`;
      els.globalErrorDetails.appendChild(li);
    }
  }

  els.globalError.classList.remove("hidden");
}

async function apiRequest(url, options = {}) {
  const response = await fetch(url, {
    headers: {
      "Content-Type": "application/json",
      ...(options.headers || {}),
    },
    ...options,
  });

  if (response.status === 204) {
    return null;
  }

  const contentType = response.headers.get("content-type") || "";
  const isJson = contentType.includes("application/json");
  const payload = isJson ? await response.json() : null;

  if (!response.ok) {
    const err = new Error(
      payload?.message || `HTTP ${response.status} ${response.statusText}`
    );
    err.status = payload?.status ?? response.status;
    err.error = payload?.error ?? response.statusText;
    err.validationErrors = payload?.validationErrors ?? null;
    throw err;
  }

  return payload;
}

function updateCategoryFilterOptions() {
  const currentCat = els.categoryFilter.value;
  const categories = Array.from(
    new Set(state.expenses.map((e) => e.category).filter(Boolean))
  ).sort((a, b) => a.localeCompare(b));

  els.categoryFilter.innerHTML = '<option value="ALL">All Categories</option>';
  for (const cat of categories) {
    const opt = document.createElement("option");
    opt.value = cat;
    opt.textContent = cat;
    els.categoryFilter.appendChild(opt);
  }
  if (categories.includes(currentCat)) {
    els.categoryFilter.value = currentCat;
  }

  const currentMonth = els.monthFilter.value;
  const months = Array.from(
    new Set(
      state.expenses
        .map((e) => String(e.date || "").slice(0, 7))
        .filter((m) => /^\d{4}-\d{2}$/.test(m))
    )
  ).sort((a, b) => b.localeCompare(a));

  els.monthFilter.innerHTML = '<option value="ALL">All Months</option>';
  for (const month of months) {
    const opt = document.createElement("option");
    opt.value = month;
    opt.textContent = month;
    els.monthFilter.appendChild(opt);
  }
  if (months.includes(currentMonth)) {
    els.monthFilter.value = currentMonth;
  }
}

function getFilteredExpenses() {
  const query = els.searchInput.value.trim().toLowerCase();
  const month = els.monthFilter.value;
  const category = els.categoryFilter.value;
  const sort = els.sortSelect.value;

  const filtered = state.expenses.filter((item) => {
    const matchesQuery =
      !query || item.description.toLowerCase().includes(query);
    const matchesMonth =
      month === "ALL" || String(item.date || "").startsWith(month);
    const matchesCategory =
      category === "ALL" || item.category === category;
    return matchesQuery && matchesMonth && matchesCategory;
  });

  filtered.sort((a, b) => {
    switch (sort) {
      case "date-asc":
      case "month-asc":
        return compareExpensesByDateAndId(a, b, 1);
      case "amount-desc":
        return Number(b.amount) - Number(a.amount);
      case "amount-asc":
        return Number(a.amount) - Number(b.amount);
      case "date-desc":
      case "month-desc":
      default:
        return compareExpensesByDateAndId(a, b, -1);
    }
  });

  return filtered;
}

function compareExpensesByDateAndId(a, b, direction) {
  const dateComparison = String(a.date).localeCompare(String(b.date));
  if (dateComparison !== 0) {
    return dateComparison * direction;
  }
  return (Number(a.id) - Number(b.id)) * direction;
}

function renderMonthlyBreakdown(visible) {
  if (!visible.length) {
    els.monthlyBreakdown.classList.add("hidden");
    return;
  }

  const byCategory = new Map();
  let total = 0;
  for (const item of visible) {
    const amt = Number(item.amount) || 0;
    total += amt;
    const prev = byCategory.get(item.category) || { total: 0, count: 0 };
    byCategory.set(item.category, {
      total: prev.total + amt,
      count: prev.count + 1,
    });
  }

  els.monthlyBreakdownTotal.textContent = formatCurrency(total);
  els.monthlyCategoryList.innerHTML = "";

  const sorted = Array.from(byCategory.entries()).sort(
    (a, b) => b[1].total - a[1].total
  );
  for (const [cat, info] of sorted) {
    const chip = document.createElement("div");
    chip.className = "monthly-cat-chip";
    const categoryLabel = document.createElement("span");
    categoryLabel.textContent = `${cat} (${info.count})`;
    const categoryTotal = document.createElement("strong");
    categoryTotal.textContent = formatCurrency(info.total);
    chip.appendChild(categoryLabel);
    chip.appendChild(categoryTotal);
    els.monthlyCategoryList.appendChild(chip);
  }

  els.monthlyBreakdown.classList.remove("hidden");
}

function render() {
  els.totalExpenses.textContent = formatCurrency(state.totalExpenses);
  els.transactionCount.textContent = String(state.transactionCount ?? 0);

  const visible = getFilteredExpenses();
  els.filteredCount.textContent = String(visible.length);
  renderMonthlyBreakdown(visible);

  els.loadingState.classList.toggle("hidden", !state.loading);
  els.emptyState.classList.toggle(
    "hidden",
    state.loading || visible.length > 0
  );

  els.tbody.innerHTML = "";
  for (const expense of visible) {
    const tr = document.createElement("tr");

    const dateTd = document.createElement("td");
    dateTd.textContent = expense.date;

    const descTd = document.createElement("td");
    descTd.textContent = expense.description;

    const catTd = document.createElement("td");
    const badge = document.createElement("span");
    badge.className = "category-badge";
    badge.textContent = expense.category;
    catTd.appendChild(badge);

    const amountTd = document.createElement("td");
    amountTd.className = "num-col";
    amountTd.textContent = formatCurrency(expense.amount);

    const actionTd = document.createElement("td");
    actionTd.className = "action-col";
    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "btn btn-outline btn-delete";
    const isDeleting = state.deletingIds.has(expense.id);
    delBtn.textContent = isDeleting ? "…" : "Delete";
    delBtn.disabled = isDeleting;
    delBtn.addEventListener("click", () => handleDelete(expense.id));
    actionTd.appendChild(delBtn);

    tr.append(dateTd, descTd, catTd, amountTd, actionTd);
    els.tbody.appendChild(tr);
  }
}

async function fetchExpenses() {
  state.loading = true;
  els.refreshBtn.disabled = true;
  render();

  try {
    const data = await apiRequest(EXPENSES_ENDPOINT, { method: "GET" });
    state.expenses = Array.isArray(data?.expenses) ? data.expenses : [];
    state.totalExpenses = data?.totalExpenses ?? 0;
    state.transactionCount = data?.transactionCount ?? state.expenses.length;
    setConnectionStatus(true);
    updateCategoryFilterOptions();
  } catch (err) {
    setConnectionStatus(false);
    showError(
      err.status ? `HTTP ${err.status} — ${err.error}` : "Network / CORS Error",
      err.message,
      err.validationErrors
    );
  } finally {
    state.loading = false;
    els.refreshBtn.disabled = false;
    render();
  }
}

async function handleCreate(event) {
  event.preventDefault();
  clearErrors();

  const formData = new FormData(els.form);
  const payload = {
    description: String(formData.get("description") || "").trim(),
    amount: Number(formData.get("amount")),
    category: String(formData.get("category") || "").trim(),
    date: String(formData.get("date") || ""),
  };

  state.submitting = true;
  els.submitBtn.disabled = true;
  els.submitBtn.textContent = "Saving…";

  try {
    await apiRequest(EXPENSES_ENDPOINT, {
      method: "POST",
      body: JSON.stringify(payload),
    });
    els.form.reset();
    els.dateInput.valueAsDate = new Date();
    await fetchExpenses();
  } catch (err) {
    showError(
      err.status ? `HTTP ${err.status} — ${err.error}` : "Network / CORS Error",
      err.message,
      err.validationErrors
    );
  } finally {
    state.submitting = false;
    els.submitBtn.disabled = false;
    els.submitBtn.textContent = "Add Expense";
  }
}

async function handleDelete(id) {
  clearErrors();
  state.deletingIds.add(id);
  render();

  try {
    await apiRequest(`${EXPENSES_ENDPOINT}/${id}`, { method: "DELETE" });
    await fetchExpenses();
  } catch (err) {
    showError(
      err.status ? `HTTP ${err.status} — ${err.error}` : "Network / CORS Error",
      err.message,
      err.validationErrors
    );
  } finally {
    state.deletingIds.delete(id);
    render();
  }
}

async function hashPassword(password) {
  const bytes = new TextEncoder().encode(password);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function getStoredAccounts() {
  try {
    const raw = localStorage.getItem(ACCOUNTS_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

function saveStoredAccounts(accounts) {
  localStorage.setItem(ACCOUNTS_KEY, JSON.stringify(accounts));
}

function getStoredSession() {
  try {
    const raw = localStorage.getItem(SESSION_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function setSession(user) {
  state.user = user;
  if (user) {
    localStorage.setItem(SESSION_KEY, JSON.stringify(user));
  } else {
    localStorage.removeItem(SESSION_KEY);
  }
}

function showAuthError(title, message) {
  els.authErrorTitle.textContent = title;
  els.authErrorMessage.textContent = message;
  els.authError.classList.remove("hidden");
}

function clearAuthError() {
  els.authError.classList.add("hidden");
}

function switchAuthTab(mode) {
  clearAuthError();
  const isLogin = mode === "login";
  els.tabLogin.classList.toggle("is-active", isLogin);
  els.tabSignup.classList.toggle("is-active", !isLogin);
  els.tabLogin.setAttribute("aria-selected", String(isLogin));
  els.tabSignup.setAttribute("aria-selected", String(!isLogin));
  els.loginForm.classList.toggle("hidden", !isLogin);
  els.signupForm.classList.toggle("hidden", isLogin);
}

function enterApp(user) {
  setSession(user);
  els.userBadge.textContent = `${user.name} (${user.email})`;
  els.authView.classList.add("hidden");
  els.appShell.classList.remove("hidden");
  fetchExpenses();
}

function signOut() {
  setSession(null);
  els.appShell.classList.add("hidden");
  els.authView.classList.remove("hidden");
  els.loginForm.reset();
  els.signupForm.reset();
  switchAuthTab("login");
}

async function handleLogin(event) {
  event.preventDefault();
  clearAuthError();

  const formData = new FormData(els.loginForm);
  const email = String(formData.get("email") || "").trim().toLowerCase();
  const password = String(formData.get("password") || "");

  if (!email || !password) {
    showAuthError("Missing Fields", "Enter both email and password.");
    return;
  }

  const accounts = getStoredAccounts();
  const account = accounts.find((a) => a.email === email);
  if (!account) {
    showAuthError("Sign In Failed", "No account found for this email.");
    return;
  }

  const passwordHash = await hashPassword(password);
  if (account.passwordHash !== passwordHash) {
    showAuthError("Sign In Failed", "Incorrect password.");
    return;
  }

  enterApp({ name: account.name, email: account.email });
}

async function handleSignup(event) {
  event.preventDefault();
  clearAuthError();

  const formData = new FormData(els.signupForm);
  const name = String(formData.get("name") || "").trim();
  const email = String(formData.get("email") || "").trim().toLowerCase();
  const password = String(formData.get("password") || "");
  const confirmPassword = String(formData.get("confirmPassword") || "");

  if (!name || !email || !password) {
    showAuthError("Missing Fields", "Please fill in all required fields.");
    return;
  }
  if (password.length < 6) {
    showAuthError("Weak Password", "Password must be at least 6 characters.");
    return;
  }
  if (password !== confirmPassword) {
    showAuthError("Password Mismatch", "Passwords do not match.");
    return;
  }

  const accounts = getStoredAccounts();
  if (accounts.some((a) => a.email === email)) {
    showAuthError("Account Exists", "An account with this email already exists.");
    return;
  }

  const passwordHash = await hashPassword(password);
  const newAccount = {
    name,
    email,
    passwordHash,
    createdAt: new Date().toISOString(),
  };
  accounts.push(newAccount);
  saveStoredAccounts(accounts);

  enterApp({ name: newAccount.name, email: newAccount.email });
}

function init() {
  els.dateInput.valueAsDate = new Date();
  els.tabLogin.addEventListener("click", () => switchAuthTab("login"));
  els.tabSignup.addEventListener("click", () => switchAuthTab("signup"));
  els.loginForm.addEventListener("submit", handleLogin);
  els.signupForm.addEventListener("submit", handleSignup);
  els.logoutBtn.addEventListener("click", signOut);

  els.form.addEventListener("submit", handleCreate);
  els.refreshBtn.addEventListener("click", fetchExpenses);
  els.dismissErrorBtn.addEventListener("click", clearErrors);
  els.searchInput.addEventListener("input", render);
  els.monthFilter.addEventListener("change", render);
  els.categoryFilter.addEventListener("change", render);
  els.sortSelect.addEventListener("change", render);

  const existingSession = getStoredSession();
  if (existingSession?.email) {
    enterApp(existingSession);
  } else {
    els.authView.classList.remove("hidden");
    els.appShell.classList.add("hidden");
  }
}

init();
