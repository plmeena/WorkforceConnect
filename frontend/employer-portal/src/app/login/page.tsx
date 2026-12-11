import AuthControls from "../../components/AuthControls";

export default function LoginPage() {
  return <main className="login-shell">
    <div className="login-card">
      <div className="brand"><span className="brand-mark">W</span><span>Work<span className="brand-light">AnyTime</span></span></div>
      <p className="eyebrow">SECURE WORKFORCE ACCESS</p>
      <h1>Sign in to your workspace</h1>
      <p className="lede">Sign in through your organization’s identity provider. Your WorkAnyTime workspace and permissions are determined by your active employer, worker or platform-administrator roles.</p>
      <AuthControls />
      <p className="hint">Your identity provider verifies who you are. WorkAnyTime controls your workspace access and organization permissions.</p>
    </div>
  </main>;
}
