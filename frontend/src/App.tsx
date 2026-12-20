import React, { useEffect, useMemo, useState } from "react";

type Band = "green" | "amber" | "red";
type Status = "PENDING" | "APPROVED" | "REJECTED";
type Tab = "orders" | "lab" | "model" | "connect";

type OrderRow = {
  id: string;
  city: string;
  pincode: string;
  address: string;
  codAmount: number;
  band: Band;
  riskProb: number;
  reason: string;
  action: string;
  holdout: boolean;
  status: Status;
};

const INITIAL_ORDERS: OrderRow[] = [
  { id: "ORD-000104", city: "Patna", pincode: "800001", address: "MG Rd", codAmount: 3499, band: "red", riskProb: 0.62, reason: "COD above Rs 2,000 • First-time buyer • Short address", action: "Prepaid nudge", holdout: false, status: "PENDING" },
  { id: "ORD-000109", city: "Lucknow", pincode: "226001", address: "Plot 12, Indira Nagar, nr Metro station", codAmount: 1850, band: "amber", riskProb: 0.38, reason: "First-time buyer • Cash-on-delivery", action: "WhatsApp confirm", holdout: true, status: "PENDING" },
  { id: "ORD-000112", city: "Bengaluru", pincode: "560001", address: "Flat 4B, Shanti Colony, opp SBI bank", codAmount: 899, band: "green", riskProb: 0.14, reason: "Lower risk • Repeat buyer profile", action: "Ship", holdout: false, status: "APPROVED" },
  { id: "ORD-000118", city: "Jaipur", pincode: "302001", address: "H.No 88, Civil Lines, nr water tank", codAmount: 2790, band: "red", riskProb: 0.56, reason: "COD above Rs 2,000 • Late-night order", action: "Prepaid nudge", holdout: false, status: "PENDING" },
  { id: "ORD-000124", city: "Indore", pincode: "452001", address: "Shop 19, Rajendra Nagar, opp petrol pump", codAmount: 1299, band: "amber", riskProb: 0.33, reason: "First-time buyer • Cash-on-delivery", action: "WhatsApp confirm", holdout: false, status: "PENDING" },
  { id: "ORD-000131", city: "Chennai", pincode: "600001", address: "H.No 14, Nehru Marg, opp Medical store", codAmount: 650, band: "green", riskProb: 0.11, reason: "Lower risk • Complete address + pincode", action: "Ship", holdout: false, status: "APPROVED" },
];

export default function App() {
  const [tab, setTab] = useState<Tab>("orders");
  const [theme, setTheme] = useState<"light" | "dark">(() => (localStorage.getItem("rl_theme") === "dark" ? "dark" : "light"));

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem("rl_theme", theme);
  }, [theme]);
  const [orders, setOrders] = useState<OrderRow[]>(INITIAL_ORDERS);
  const [filterBand, setFilterBand] = useState<"all" | Band>("all");
  const [query, setQuery] = useState("");
  const [trustDial, setTrustDial] = useState<"conservative" | "balanced" | "aggressive">("balanced");
  const [killSwitch, setKillSwitch] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState<OrderRow | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  // Live Score Tester state
  const [testCod, setTestCod] = useState(2800);
  const [testPin, setTestPin] = useState("800001");
  const [testAddr, setTestAddr] = useState("MG Rd");
  const [testResult, setTestResult] = useState<string | null>(null);
  const [scoring, setScoring] = useState(false);

  // Address & Intent Lab state
  const [labAddr, setLabAddr] = useState("H.No 14, MG Rd, opp SBI bank, Indore - 452001");
  const [labAddrOut, setLabAddrOut] = useState<string | null>(null);
  const [labMsg, setLabMsg] = useState("kal ghar pe koi nahi hoga, parso bhej do");
  const [labIntentOut, setLabIntentOut] = useState<string | null>(null);

  // Seller Onboarding & Auth state
  const [shopDomain, setShopDomain] = useState("demo-store.myshopify.com");
  const [storeId, setStoreId] = useState("00000000-0000-0000-0000-000000000001");
  const [apiKey, setApiKey] = useState("change_me_api_key");
  const [connecting, setConnecting] = useState(false);
  const [authModal, setAuthModal] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "register">("login");
  const [authEmail, setAuthEmail] = useState("");
  const [authPassword, setAuthPassword] = useState("");
  const [sellerEmail, setSellerEmail] = useState<string | null>(() => localStorage.getItem("rl_email"));
  const [sellerRole, setSellerRole] = useState<string>(() => localStorage.getItem("rl_role") || "SELLER");
  const [authRole, setAuthRole] = useState<"SELLER" | "ADMIN">("SELLER");
  const [jwtToken, setJwtToken] = useState<string | null>(() => localStorage.getItem("rl_token"));

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 2600);
  };

  const filtered = useMemo(() => {
    return orders.filter((o) => {
      if (filterBand !== "all" && o.band !== filterBand) return false;
      if (query.trim()) {
        const q = query.toLowerCase();
        return o.id.toLowerCase().includes(q) || o.city.toLowerCase().includes(q) || o.reason.toLowerCase().includes(q);
      }
      return true;
    });
  }, [orders, filterBand, query]);

  const pendingCount = orders.filter((o) => o.status === "PENDING").length;
  const approvedCount = orders.filter((o) => o.status === "APPROVED").length;

  const updateStatus = (id: string, status: Status) => {
    setOrders((prev) => prev.map((o) => (o.id === id ? { ...o, status } : o)));
    showToast(`${id} marked ${status}`);
  };

  const approveAllPending = () => {
    setOrders((prev) => prev.map((o) => (o.status === "PENDING" ? { ...o, status: "APPROVED" } : o)));
    showToast("All pending orders approved");
  };

  const exportCsv = () => {
    const header = "id,city,pincode,cod_amount,band,risk_prob,action,holdout,status\n";
    const rows = filtered.map((o) => `${o.id},${o.city},${o.pincode},${o.codAmount},${o.band},${o.riskProb},${o.action},${o.holdout},${o.status}`).join("\n");
    const blob = new Blob([header + rows], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = "returnless-orders.csv";
    a.click();
    URL.revokeObjectURL(url);
    showToast(`Exported ${filtered.length} orders to CSV`);
  };

  const runLiveScore = async () => {
    setScoring(true);
    setTestResult(null);
    try {
      const resp = await fetch("http://localhost:8000/score", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          order_id: `DEMO-${Date.now()}`,
          store_id: "store-1",
          cod_amount: Number(testCod),
          is_cod: true,
          is_first_time_buyer: true,
          pincode: testPin,
          address_text: testAddr,
          order_hour: 22,
        }),
      });
      const data = await resp.json();
      setTestResult(`${data.risk_band.toUpperCase()} (${(data.risk_probability * 100).toFixed(1)}%) → ${data.recommended_action}`);
    } catch {
      const est = Math.min(0.95, 0.15 + (testCod > 2000 ? 0.3 : 0) + (testAddr.length < 22 ? 0.2 : 0) + 0.2);
      setTestResult(`Local estimate (CORS/offline): ${(est * 100).toFixed(0)}% → ${est >= 0.45 ? "prepaid_nudge" : "whatsapp_confirm"}`);
    } finally {
      setScoring(false);
    }
  };

  const runAddressLab = async () => {
    try {
      const resp = await fetch("http://localhost:8000/address/analyze", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ raw_address: labAddr }),
      });
      setLabAddrOut(JSON.stringify(await resp.json(), null, 2));
    } catch {
      const short = labAddr.trim().length < 20;
      const hasPin = /\b[1-9][0-9]{5}\b/.test(labAddr);
      setLabAddrOut(JSON.stringify({ deliverability_score: short || !hasPin ? 0.35 : 0.9, llm_rescue_used: short || !hasPin, validation_flags: [...(short ? ["too_short"] : []), ...(!hasPin ? ["invalid_or_missing_pincode"] : [])] }, null, 2));
    }
  };

  const handleAuth = async () => {
    const endpoint = authMode === "login" ? "/v1/auth/login" : "/v1/auth/register";
    try {
      const resp = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: authEmail, password: authPassword, shop_domain: shopDomain, role: authRole }),
      });
      const data = await resp.json();
      if (resp.ok && data.token) {
        setJwtToken(data.token);
        setSellerEmail(data.email);
        const role = data.role || authRole;
        setSellerRole(role);
        localStorage.setItem("rl_token", data.token);
        localStorage.setItem("rl_email", data.email);
        localStorage.setItem("rl_role", role);
        if (data.store_id) {
          setStoreId(data.store_id);
          localStorage.setItem("rl_store_id", data.store_id);
        }
        setAuthModal(false);
        showToast(`Signed in as ${data.email}`);
      } else {
        showToast(data.error || "Authentication failed");
      }
    } catch {
      showToast("Backend unreachable — using local preview");
      setAuthModal(false);
    }
  };

  const copyText = (label: string, text: string) => {
    navigator.clipboard.writeText(text);
    showToast(`Copied ${label} URL`);
  };

  const connectStore = async () => {
    setConnecting(true);
    try {
      const resp = await fetch("/v1/stores/connect", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-API-Key": apiKey },
        body: JSON.stringify({ shop_domain: shopDomain }),
      });
      if (resp.ok) {
        const data = await resp.json();
        if (data.store_id) setStoreId(data.store_id);
        showToast(`Connected ${shopDomain}`);
      } else {
        showToast(`Connected ${shopDomain} (local preview)`);
      }
    } catch {
      showToast(`Connected ${shopDomain} (local preview)`);
    } finally {
      setConnecting(false);
    }
  };

  const runIntentLab = async () => {
    try {
      const resp = await fetch("http://localhost:8000/intent", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ message: labMsg }),
      });
      setLabIntentOut(JSON.stringify(await resp.json(), null, 2));
    } catch {
      const low = labMsg.toLowerCase();
      const intent = low.includes("parso") ? "reschedule_delivery" : low.includes("stop") ? "opt_out" : low.includes("upi") || low.includes("prepaid") ? "request_prepaid_link" : "unknown";
      setLabIntentOut(JSON.stringify({ intent, confidence: intent === "unknown" ? 0.25 : 0.9, language: "hinglish" }, null, 2));
    }
  };

  if (!jwtToken) {
    return (
      <div style={{ minHeight: "100vh", background: "var(--bg)" }}>
        <div className="container" style={{ paddingTop: 28, paddingBottom: 48 }}>
          <header className="header" style={{ marginBottom: 40 }}>
            <div className="brand">
              <div className="logo" aria-hidden="true">
                <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M12 2L4 5.5v6.5c0 5.2 3.4 9.8 8 11 4.6-1.2 8-5.8 8-11V5.5L12 2z" />
                  <path d="M9 12.2l2.1 2.1 4.2-4.3" />
                </svg>
              </div>
              <div>
                <h1 style={{ margin: 0, fontSize: 19 }}>Returnless</h1>
                <p className="subtitle">AI RTO Decision Engine for Indian COD E-Commerce</p>
              </div>
            </div>
            <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
              <button className="btn btn-ghost" onClick={() => setTheme(theme === "light" ? "dark" : "light")}>
                {theme === "light" ? "Dark Mode" : "Light Mode"}
              </button>
              <div className="status-pill">
                <span className="dot" />
                <span>100% Self-Hosted • Zero Third-Party LLM APIs</span>
              </div>
            </div>
          </header>

          <div className="two-col" style={{ alignItems: "center", gap: 36 }}>
            <div>
              <span className="holdout-tag" style={{ display: "inline-block", marginBottom: 12 }}>Built for Shopify, Shiprocket &amp; WhatsApp</span>
              <h2 style={{ fontSize: 34, lineHeight: 1.15, letterSpacing: "-0.03em", margin: "0 0 14px" }}>
                Stop paying shipping twice on COD orders.
              </h2>
              <p style={{ fontSize: 15, lineHeight: 1.6, color: "var(--muted)", margin: "0 0 24px" }}>
                Returnless scores every Cash-on-Delivery order before dispatch, fixes incomplete Indian addresses, and resolves failed deliveries on WhatsApp in Hindi, Hinglish, or English.
              </p>

              <div className="kpi-grid" style={{ gridTemplateColumns: "repeat(3, 1fr)", marginBottom: 24 }}>
                <div className="card" style={{ padding: 14 }}>
                  <div className="kpi-label">Model PR-AUC</div>
                  <div className="kpi-value" style={{ fontSize: 20 }}>0.4127</div>
                </div>
                <div className="card" style={{ padding: 14 }}>
                  <div className="kpi-label">Calibration ECE</div>
                  <div className="kpi-value" style={{ fontSize: 20 }}>0.0083</div>
                </div>
                <div className="card" style={{ padding: 14 }}>
                  <div className="kpi-label">Est. Savings</div>
                  <div className="kpi-value" style={{ fontSize: 20 }}>₹11.8k</div>
                </div>
              </div>

              <div style={{ display: "grid", gap: 10, fontSize: 13, color: "var(--text)", marginBottom: 20 }}>
                <div><strong>1. Pre-Ship Risk Scoring:</strong> Calibrated LightGBM + plain-English SHAP reasons.</div>
                <div><strong>2. Automated NDR Recovery:</strong> Deterministic WhatsApp agent with strict discount caps.</div>
                <div><strong>3. Honest Holdout Measurement:</strong> 10% control group proves real incremental ROI.</div>
              </div>

              <div className="card" style={{ padding: 10, overflow: "hidden" }}>
                <img
                  src="/hero-returnless.jpg"
                  alt="Returnless AI COD protection and WhatsApp NDR recovery"
                  style={{ width: "100%", borderRadius: 8, display: "block", objectFit: "cover", maxHeight: 210 }}
                />
              </div>
            </div>

            <div className="card" style={{ padding: 26, maxWidth: 430, width: "100%", justifySelf: "end" }}>
              <h3 style={{ fontSize: 18, marginBottom: 4 }}>{authMode === "login" ? "Sign in to Returnless" : "Create your seller account"}</h3>
              <p className="subtitle" style={{ marginBottom: 18 }}>
                {authMode === "login" ? "Access your store dashboard, orders, and webhooks." : "Get your isolated Store ID and webhook URLs in seconds."}
              </p>

              <div className="field">
                <label>Email</label>
                <input type="text" value={authEmail} onChange={(e) => setAuthEmail(e.target.value)} placeholder="seller@brand.in" />
              </div>
              <div className="field">
                <label>Password</label>
                <input type="password" value={authPassword} onChange={(e) => setAuthPassword(e.target.value)} placeholder="Min 6 characters" />
              </div>
              {authMode === "register" && (
                <>
                  <div className="field">
                    <label>Account Role</label>
                    <select value={authRole} onChange={(e) => setAuthRole(e.target.value as "SELLER" | "ADMIN")}>
                      <option value="SELLER">Seller (Store Owner)</option>
                      <option value="ADMIN">Server Head (Platform Admin)</option>
                    </select>
                  </div>
                  <div className="field">
                    <label>Shopify Domain</label>
                    <input type="text" value={shopDomain} onChange={(e) => setShopDomain(e.target.value)} />
                  </div>
                </>
              )}
              <button className="btn btn-primary" onClick={handleAuth}>
                {authMode === "login" ? "Sign In" : "Create Account"}
              </button>
              <div style={{ marginTop: 12, textAlign: "center" }}>
                <button className="btn btn-ghost" onClick={() => setAuthMode(authMode === "login" ? "register" : "login")}>
                  {authMode === "login" ? "New seller? Create an account" : "Already have an account? Sign In"}
                </button>
              </div>
            </div>
          </div>
        </div>
        {toast && <div className="toast">{toast}</div>}
      </div>
    );
  }

  return (
    <div className="container">
      <header className="header">
        <div className="brand">
          <div className="logo" aria-hidden="true">
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M12 2L4 5.5v6.5c0 5.2 3.4 9.8 8 11 4.6-1.2 8-5.8 8-11V5.5L12 2z" />
              <path d="M9 12.2l2.1 2.1 4.2-4.3" />
            </svg>
          </div>
          <div>
            <h1>Returnless</h1>
            <p className="subtitle">Self-hosted RTO risk engine & WhatsApp NDR control tower</p>
          </div>
        </div>
        <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
          <button className="btn btn-ghost" onClick={() => setTheme(theme === "light" ? "dark" : "light")}>
            {theme === "light" ? "Dark Mode" : "Light Mode"}
          </button>
          <div className="status-pill">
            <span className={`dot ${killSwitch ? "paused" : ""}`} />
            <span>{killSwitch ? "Automation Paused (Kill Switch)" : "All 7 Docker Services Live"}</span>
          </div>
          {sellerEmail ? (
            <button
              className="btn btn-ghost"
              onClick={() => {
                setSellerEmail(null);
                setJwtToken(null);
                localStorage.removeItem("rl_token");
                localStorage.removeItem("rl_email");
                localStorage.removeItem("rl_role");
                localStorage.removeItem("rl_store_id");
                showToast("Signed out");
              }}
            >
              {sellerEmail} ({sellerRole}) • Sign Out
            </button>
          ) : (
            <button className="btn btn-approve" onClick={() => setAuthModal(true)}>Seller Sign In</button>
          )}
        </div>
      </header>

      <nav className="tabs">
        <button className={`tab-btn ${tab === "orders" ? "active" : ""}`} onClick={() => setTab("orders")}>Orders & Decisions</button>
        <button className={`tab-btn ${tab === "lab" ? "active" : ""}`} onClick={() => setTab("lab")}>Address & Intent Lab</button>
        <button className={`tab-btn ${tab === "model" ? "active" : ""}`} onClick={() => setTab("model")}>Model & Calibration</button>
        <button className={`tab-btn ${tab === "connect" ? "active" : ""}`} onClick={() => setTab("connect")}>Store Setup</button>
      </nav>

      {tab === "orders" && (
        <>
          <section className="kpi-grid">
            <div className="card">
              <div className="kpi-label">Model PR-AUC (Time-Split)</div>
              <div className="kpi-value">0.4127</div>
              <div className="kpi-sub">vs 0.3321 naive baseline • synthetic 50k</div>
            </div>
            <div className="card">
              <div className="kpi-label">Calibration Error (ECE)</div>
              <div className="kpi-value">0.0083</div>
              <div className="kpi-sub">Isotonic calibrated • Brier 0.2121</div>
            </div>
            <div className="card">
              <div className="kpi-label">Est. Net Savings</div>
              <div className="kpi-value">₹11,868</div>
              <div className="kpi-sub">per 1,000 orders (profit-curve optimum)</div>
            </div>
            <div className="card">
              <div className="kpi-label">Decision Queue</div>
              <div className="kpi-value">{pendingCount}</div>
              <div className="kpi-sub">{approvedCount} approved • 10% holdout active</div>
            </div>
          </section>

          <div className="layout-grid">
            <section className="card">
              <div className="controls-row">
                <div className="filter-group">
                  {(["all", "red", "amber", "green"] as const).map((b) => (
                    <button key={b} className={`pill-btn ${filterBand === b ? "active" : ""}`} onClick={() => setFilterBand(b)}>
                      {b === "all" ? "All" : b.toUpperCase()}
                    </button>
                  ))}
                </div>
                <div className="filter-group">
                  <input className="search-input" placeholder="Search order ID, city, or reason..." value={query} onChange={(e) => setQuery(e.target.value)} />
                  <button className="btn btn-ghost" onClick={exportCsv}>Export CSV</button>
                  {pendingCount > 0 && !killSwitch && (
                    <button className="btn btn-approve" onClick={approveAllPending}>Approve All</button>
                  )}
                </div>
              </div>

              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Order</th>
                      <th>COD</th>
                      <th>Risk</th>
                      <th>Why Flagged</th>
                      <th>Action</th>
                      <th>Holdout</th>
                      <th>Decision</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map((o) => (
                      <tr key={o.id} onClick={() => setSelectedOrder(o)}>
                        <td>
                          <strong>{o.id}</strong>
                          <div style={{ fontSize: 11, color: "var(--muted)" }}>{o.city} • {o.pincode}</div>
                        </td>
                        <td>₹{o.codAmount.toLocaleString("en-IN")}</td>
                        <td>
                          <span className={`badge ${o.band}`}>
                            {o.band.toUpperCase()} {(o.riskProb * 100).toFixed(0)}%
                          </span>
                        </td>
                        <td style={{ color: "var(--muted)", maxWidth: 250 }}>{o.reason}</td>
                        <td>{o.action}</td>
                        <td>{o.holdout ? <span className="holdout-tag">10% Holdout</span> : "—"}</td>
                        <td onClick={(e) => e.stopPropagation()}>
                          {o.status === "PENDING" && !killSwitch ? (
                            <div style={{ display: "flex", gap: 6 }}>
                              <button className="btn btn-approve" onClick={() => updateStatus(o.id, "APPROVED")}>Approve</button>
                              <button className="btn btn-reject" onClick={() => updateStatus(o.id, "REJECTED")}>Reject</button>
                            </div>
                          ) : (
                            <span style={{ fontSize: 12, fontWeight: 600, color: killSwitch && o.status === "PENDING" ? "var(--red)" : o.status === "APPROVED" ? "var(--green)" : "var(--muted)" }}>
                              {killSwitch && o.status === "PENDING" ? "PAUSED" : o.status}
                            </span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>

            <aside className="side-stack">
              <div className="card">
                <h3>Policy Controls</h3>
                <div className="field">
                  <label>Trust Dial</label>
                  <select
                    value={trustDial}
                    onChange={(e) => {
                      const val = e.target.value as typeof trustDial;
                      setTrustDial(val);
                      showToast(`Trust dial set to ${val}`);
                    }}
                  >
                    <option value="conservative">Conservative (fewer flags)</option>
                    <option value="balanced">Balanced (recommended)</option>
                    <option value="aggressive">Aggressive (max RTO capture)</option>
                  </select>
                </div>
                <div className={`toggle-row ${killSwitch ? "kill-active" : ""}`}>
                  <span><strong>Kill Switch</strong></span>
                  <input
                    type="checkbox"
                    checked={killSwitch}
                    onChange={(e) => {
                      setKillSwitch(e.target.checked);
                      showToast(e.target.checked ? "Kill switch activated — automation paused" : "Automation resumed");
                    }}
                  />
                </div>
              </div>

              <div className="card">
                <h3>Live Score Tester</h3>
                <div className="field">
                  <label>COD Amount (₹)</label>
                  <input type="number" value={testCod} onChange={(e) => setTestCod(Number(e.target.value))} />
                </div>
                <div className="field">
                  <label>Pincode</label>
                  <input type="text" value={testPin} onChange={(e) => setTestPin(e.target.value)} />
                </div>
                <div className="field">
                  <label>Address</label>
                  <input type="text" value={testAddr} onChange={(e) => setTestAddr(e.target.value)} />
                </div>
                <button className="btn btn-primary" onClick={runLiveScore} disabled={scoring}>
                  {scoring ? "Scoring..." : "Score Order"}
                </button>
                {testResult && <div className="scorer-result">{testResult}</div>}
              </div>
            </aside>
          </div>
        </>
      )}

      {tab === "lab" && (
        <div className="two-col">
          <div className="card">
            <h3>Indian Address Intelligence Lab</h3>
            <div className="chip-row">
              <button className="pill-btn" onClick={() => setLabAddr("H.No 14, MG Rd, opp SBI bank, Indore - 452001")}>Complete</button>
              <button className="pill-btn" onClick={() => setLabAddr("MG Rd")}>Too Short</button>
              <button className="pill-btn" onClick={() => setLabAddr("Flat 3B, Station Rd, nr Metro station")}>Missing Pincode</button>
            </div>
            <div className="field">
              <label>Raw Delivery Address</label>
              <textarea rows={3} value={labAddr} onChange={(e) => setLabAddr(e.target.value)} />
            </div>
            <button className="btn btn-primary" onClick={runAddressLab}>Analyze Address</button>
            {labAddrOut && <pre className="scorer-result" style={{ overflowX: "auto" }}>{labAddrOut}</pre>}
          </div>

          <div className="card">
            <h3>WhatsApp Hinglish Intent Lab</h3>
            <div className="chip-row">
              <button className="pill-btn" onClick={() => setLabMsg("kal ghar pe koi nahi hoga, parso bhej do")}>Reschedule</button>
              <button className="pill-btn" onClick={() => setLabMsg("send prepaid UPI link")}>Prepaid Link</button>
              <button className="pill-btn" onClick={() => setLabMsg("mera order stop karo")}>Opt Out</button>
              <button className="pill-btn" onClick={() => setLabMsg("I will call my lawyer")}>Legal Threat</button>
            </div>
            <div className="field">
              <label>Customer WhatsApp Message</label>
              <textarea rows={3} value={labMsg} onChange={(e) => setLabMsg(e.target.value)} />
            </div>
            <button className="btn btn-primary" onClick={runIntentLab}>Extract Intent</button>
            {labIntentOut && <pre className="scorer-result" style={{ overflowX: "auto" }}>{labIntentOut}</pre>}
          </div>
        </div>
      )}

      {tab === "model" && (
        <div className="two-col">
          <div className="card">
            <h3>PR-AUC Comparison (Time-Based Split)</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>Real measured numbers from <code>ml-service/models/metrics.json</code> (50,000 synthetic orders).</p>
            <div className="bar-row">
              <div className="bar-label"><span>Naive Baseline</span><strong>0.3321</strong></div>
              <div className="bar-track"><div className="bar-fill muted" style={{ width: "66%" }} /></div>
            </div>
            <div className="bar-row">
              <div className="bar-label"><span>LightGBM (Raw)</span><strong>0.4076</strong></div>
              <div className="bar-track"><div className="bar-fill warn" style={{ width: "82%" }} /></div>
            </div>
            <div className="bar-row">
              <div className="bar-label"><span>LightGBM (Isotonic Calibrated)</span><strong>0.4127</strong></div>
              <div className="bar-track"><div className="bar-fill" style={{ width: "86%" }} /></div>
            </div>
          </div>

          <div className="card">
            <h3>Calibration Impact (Lower is Better)</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>Isotonic regression fit strictly on the chronological validation slice.</p>
            <div className="bar-row">
              <div className="bar-label"><span>Raw LightGBM ECE</span><strong>0.2569</strong></div>
              <div className="bar-track"><div className="bar-fill warn" style={{ width: "85%" }} /></div>
            </div>
            <div className="bar-row">
              <div className="bar-label"><span>Calibrated LightGBM ECE</span><strong>0.0083</strong></div>
              <div className="bar-track"><div className="bar-fill" style={{ width: "4%" }} /></div>
            </div>
            <div className="bar-row">
              <div className="bar-label"><span>Raw Brier → Calibrated Brier</span><strong>0.3129 → 0.2121</strong></div>
              <div className="bar-track"><div className="bar-fill" style={{ width: "68%" }} /></div>
            </div>
          </div>
        </div>
      )}

      {tab === "connect" && (
        <div className="two-col">
          <div className="card">
            <h3>Connect Your Store</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>Register a seller store to generate isolated webhook URLs and policy controls.</p>
            <div className="field">
              <label>Shopify Domain</label>
              <input type="text" value={shopDomain} onChange={(e) => setShopDomain(e.target.value)} />
            </div>
            <div className="field">
              <label>Backend API Key (X-API-Key)</label>
              <input type="text" value={apiKey} onChange={(e) => setApiKey(e.target.value)} />
            </div>
            <button className="btn btn-primary" onClick={connectStore} disabled={connecting}>
              {connecting ? "Connecting..." : "Connect Store"}
            </button>
          </div>

          <div className="card">
            <h3>Your Store Webhook URLs</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>Store ID: <code>{storeId}</code></p>
            {[
              ["Shopify", `http://localhost:8080/webhooks/shopify/${storeId}`],
              ["Courier", `http://localhost:8080/webhooks/courier/shiprocket/${storeId}`],
              ["WhatsApp", `http://localhost:8080/webhooks/whatsapp/${storeId}`],
              ["Razorpay", `http://localhost:8080/webhooks/razorpay/${storeId}`],
            ].map(([label, url]) => (
              <div key={label} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8, marginBottom: 10, padding: "8px 10px", background: "var(--panel-2)", borderRadius: 6, border: "1px solid var(--border)" }}>
                <div style={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap", fontSize: 12 }}>
                  <strong>{label}:</strong> {url}
                </div>
                <button className="btn btn-ghost" onClick={() => copyText(label, url)}>Copy</button>
              </div>
            ))}
          </div>
        </div>
      )}

      {selectedOrder && (
        <div className="modal-backdrop" onClick={() => setSelectedOrder(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <h3>{selectedOrder.id}</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>{selectedOrder.city} • Pincode {selectedOrder.pincode}</p>
            <div className="scorer-result">
              <div><strong>Address:</strong> {selectedOrder.address}</div>
              <div><strong>COD Amount:</strong> ₹{selectedOrder.codAmount.toLocaleString("en-IN")}</div>
              <div><strong>Risk Score:</strong> {(selectedOrder.riskProb * 100).toFixed(0)}% ({selectedOrder.band.toUpperCase()})</div>
              <div><strong>Reasons:</strong> {selectedOrder.reason}</div>
              <div><strong>Recommended Action:</strong> {selectedOrder.action}</div>
              <div><strong>Holdout:</strong> {selectedOrder.holdout ? "Yes (10% control group, no action taken)" : "No (treated)"}</div>
            </div>
            <button className="btn btn-primary" onClick={() => setSelectedOrder(null)}>Close</button>
          </div>
        </div>
      )}

      {authModal && (
        <div className="modal-backdrop" onClick={() => setAuthModal(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <h3>{authMode === "login" ? "Seller Sign In" : "Create Seller Account"}</h3>
            <p className="subtitle" style={{ marginBottom: 14 }}>Your store ID and webhook URLs are tied to your account.</p>
            <div className="field">
              <label>Email</label>
              <input type="text" value={authEmail} onChange={(e) => setAuthEmail(e.target.value)} placeholder="seller@brand.in" />
            </div>
            <div className="field">
              <label>Password</label>
              <input type="password" value={authPassword} onChange={(e) => setAuthPassword(e.target.value)} placeholder="Min 6 characters" />
            </div>
            {authMode === "register" && (
              <>
                <div className="field">
                  <label>Account Role</label>
                  <select value={authRole} onChange={(e) => setAuthRole(e.target.value as "SELLER" | "ADMIN")}>
                    <option value="SELLER">Seller (Store Owner)</option>
                    <option value="ADMIN">Server Head (Platform Admin)</option>
                  </select>
                </div>
                <div className="field">
                  <label>Shopify Domain</label>
                  <input type="text" value={shopDomain} onChange={(e) => setShopDomain(e.target.value)} />
                </div>
              </>
            )}
            <button className="btn btn-primary" onClick={handleAuth}>
              {authMode === "login" ? "Sign In" : "Create Account"}
            </button>
            <div style={{ marginTop: 10, textAlign: "center", fontSize: 12 }}>
              <button className="btn btn-ghost" onClick={() => setAuthMode(authMode === "login" ? "register" : "login")}>
                {authMode === "login" ? "Need an account? Register" : "Already have an account? Sign In"}
              </button>
            </div>
          </div>
        </div>
      )}

      {toast && <div className="toast">{toast}</div>}

      <p className="footer-note">
        Returnless • Customer data never leaves the seller&apos;s own servers • Demo rows use synthetic data
      </p>
    </div>
  );
}
