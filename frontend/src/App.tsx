import React, { useState } from "react";

type OrderRow = {
  id: string;
  codAmount: number;
  band: "green" | "amber" | "red";
  riskProb: number;
  reason: string;
  action: string;
  holdout: boolean;
  status: "PENDING" | "APPROVED" | "REJECTED";
};

const INITIAL_ORDERS: OrderRow[] = [
  { id: "ORD-000104", codAmount: 3499, band: "red", riskProb: 0.62, reason: "COD above Rs 2,000, First-time buyer, Short address", action: "Prepaid nudge", holdout: false, status: "PENDING" },
  { id: "ORD-000109", codAmount: 1850, band: "amber", riskProb: 0.38, reason: "First-time buyer, Cash-on-delivery", action: "WhatsApp confirm", holdout: true, status: "PENDING" },
  { id: "ORD-000112", codAmount: 899, band: "green", riskProb: 0.14, reason: "Lower risk: standard order profile", action: "Ship", holdout: false, status: "APPROVED" },
];

const BADGE: Record<OrderRow["band"], string> = {
  green: "#16a34a",
  amber: "#d97706",
  red: "#dc2626",
};

export default function App() {
  const [orders, setOrders] = useState<OrderRow[]>(INITIAL_ORDERS);
  const [trustDial, setTrustDial] = useState<"conservative" | "balanced" | "aggressive">("balanced");
  const [killSwitch, setKillSwitch] = useState(false);

  const updateStatus = (id: string, status: "APPROVED" | "REJECTED") => {
    setOrders((prev) => prev.map((o) => (o.id === id ? { ...o, status } : o)));
  };

  return (
    <div style={{ fontFamily: "system-ui, sans-serif", maxWidth: 960, margin: "2rem auto", padding: "0 1rem" }}>
      <h1>Returnless Seller Dashboard</h1>
      <p style={{ color: "#555" }}>RTO risk decisions, weekly treated vs holdout summary, and safety controls (synthetic demo data).</p>

      <section style={{ display: "flex", gap: "1rem", margin: "1.5rem 0", flexWrap: "wrap" }}>
        <div style={{ border: "1px solid #ddd", borderRadius: 8, padding: "1rem", minWidth: 200 }}>
          <strong>Weekly Treated RTO</strong>
          <div style={{ fontSize: 22 }}>TBD (live DB)</div>
        </div>
        <div style={{ border: "1px solid #ddd", borderRadius: 8, padding: "1rem", minWidth: 200 }}>
          <strong>Weekly Holdout RTO (10%)</strong>
          <div style={{ fontSize: 22 }}>TBD (live DB)</div>
        </div>
        <div style={{ border: "1px solid #ddd", borderRadius: 8, padding: "1rem", minWidth: 220 }}>
          <label><strong>Trust Dial: </strong></label>
          <select value={trustDial} onChange={(e) => setTrustDial(e.target.value as typeof trustDial)}>
            <option value="conservative">Conservative</option>
            <option value="balanced">Balanced</option>
            <option value="aggressive">Aggressive</option>
          </select>
          <div style={{ marginTop: 8 }}>
            <label>
              <input type="checkbox" checked={killSwitch} onChange={(e) => setKillSwitch(e.target.checked)} />{" "}
              <strong>Kill Switch</strong>
            </label>
          </div>
        </div>
      </section>

      <table style={{ width: "100%", borderCollapse: "collapse" }}>
        <thead>
          <tr style={{ textAlign: "left", borderBottom: "2px solid #ccc" }}>
            <th>Order</th><th>COD (Rs)</th><th>Risk</th><th>Reasons</th><th>Action</th><th>Holdout</th><th>Decision</th>
          </tr>
        </thead>
        <tbody>
          {orders.map((o) => (
            <tr key={o.id} style={{ borderBottom: "1px solid #eee" }}>
              <td>{o.id}</td>
              <td>{o.codAmount}</td>
              <td><span style={{ color: "#fff", background: BADGE[o.band], padding: "2px 8px", borderRadius: 12, fontSize: 12 }}>{o.band.toUpperCase()} ({(o.riskProb * 100).toFixed(0)}%)</span></td>
              <td>{o.reason}</td>
              <td>{o.action}</td>
              <td>{o.holdout ? "Yes (no action)" : "No"}</td>
              <td>
                {o.status === "PENDING" && !killSwitch ? (
                  <>
                    <button onClick={() => updateStatus(o.id, "APPROVED")}>Approve</button>{" "}
                    <button onClick={() => updateStatus(o.id, "REJECTED")}>Reject</button>
                  </>
                ) : (
                  <span>{killSwitch && o.status === "PENDING" ? "PAUSED" : o.status}</span>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
