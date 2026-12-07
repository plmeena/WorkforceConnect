import AuthControls from "../../components/AuthControls";

export default function LoginPage() {
  return <main className="login-shell">
    <div className="login-card">
      <div className="brand"><span className="brand-mark">W</span><span>Workforce<span className="brand-light">Connect</span></span></div>
      <p className="eyebrow">SECURE WORKFORCE ACCESS</p>
      <h1>Sign in to your workspace</h1>
      <p className="lede">Use your organization’s configured identity provider. Access is governed by your WorkforceConnect tenant membership and role.</p>
      <AuthControls />
      <p className="hint">If your organization has not configured single sign-on yet, contact its WorkforceConnect administrator.</p>
    </div>
  </main>;
}
