const employerUrl = process.env.NEXT_PUBLIC_EMPLOYER_PORTAL_URL || "https://app.workanytime.org";
const workerUrl = process.env.NEXT_PUBLIC_WORKER_APP_URL || "https://worker.workanytime.org";

const capabilities = [
  {
    number: "01",
    title: "Make every shift visible",
    description: "Publish staffing needs by location, role, time and headcount. Keep upcoming coverage in one clear workspace."
  },
  {
    number: "02",
    title: "Match on real availability",
    description: "Bring skills, qualifications and availability together before a shift is offered. Eligibility rules stay deterministic."
  },
  {
    number: "03",
    title: "Keep the work connected",
    description: "Coordinate offers, confirmations, attendance and timesheets through a connected workflow."
  }
];

const audiences = [
  {
    eyebrow: "FOR EMPLOYERS",
    title: "Build a more dependable schedule.",
    body: "See staffing demand, understand who is eligible and manage shift coverage across your locations.",
    items: ["Create and publish shift demand", "Review eligible worker matches", "Send offers and track confirmations", "Manage attendance and timesheets"],
    href: employerUrl,
    action: "Employer sign in",
    tone: "blue"
  },
  {
    eyebrow: "FOR WORKERS",
    title: "Find shifts that fit your life.",
    body: "Make your skills and availability visible, review shift offers and manage your work in one place.",
    items: ["Create your worker profile", "Share skills and availability", "Review shift details and pay", "Accept or decline offers"],
    href: workerUrl,
    action: "Worker experience",
    tone: "mint"
  }
];

export default function HomePage() {
  return (
    <main>
      <header className="site-header">
        <a className="brand" href="#" aria-label="WorkAnyTime home">
          <span className="brand-mark">WAT</span>
          <span>WorkAnyTime</span>
        </a>
        <nav className="desktop-nav" aria-label="Main navigation">
          <a href="#how-it-works">How it works</a>
          <a href="#employers">Employers</a>
          <a href="#workers">Workers</a>
        </nav>
        <a className="header-cta" href={employerUrl}>Sign in <span aria-hidden="true">↗</span></a>
      </header>

      <section className="hero">
        <div className="hero-glow" aria-hidden="true" />
        <div className="hero-copy">
          <div className="eyebrow"><span className="eyebrow-dot" /> A better way to staff hourly work</div>
          <h1>The right people.<br /><span>The right shifts.</span><br />Anytime.</h1>
          <p className="hero-lede">Bring staffing needs and worker availability together. WorkAnyTime helps teams coordinate hourly work with more clarity, confidence and less back-and-forth.</p>
          <div className="hero-actions">
            <a className="button button-primary" href="#employers">I’m hiring <span aria-hidden="true">→</span></a>
            <a className="button button-secondary" href="#workers">I’m looking for shifts</a>
          </div>
          <div className="hero-note"><span className="note-check">✓</span> Skills-first matching <span className="note-divider">·</span> Clear shift details <span className="note-divider">·</span> Connected workflows</div>
        </div>

        <div className="hero-visual" aria-label="Illustration of a staffing dashboard">
          <div className="visual-orbit orbit-one" />
          <div className="visual-orbit orbit-two" />
          <div className="dashboard-card">
            <div className="dashboard-top"><div><span className="tiny-label">WORKFORCE OVERVIEW</span><strong>Today at a glance</strong></div><span className="live-pill"><i /> LIVE VIEW</span></div>
            <div className="dashboard-stats">
              <div><span>Open shifts</span><strong>12</strong><small>Across 3 locations</small></div>
              <div><span>Eligible people</span><strong>28</strong><small>Skills + availability</small></div>
            </div>
            <div className="coverage-heading"><span>Shift coverage</span><span>Today <b>⌄</b></span></div>
            <div className="coverage-row"><span className="coverage-icon server">S</span><div className="coverage-info"><strong>Server · Evening</strong><small>4:00 PM – 10:00 PM</small></div><span className="coverage-status">3 matched</span></div>
            <div className="coverage-row"><span className="coverage-icon retail">R</span><div className="coverage-info"><strong>Retail associate</strong><small>5:00 PM – 9:00 PM</small></div><span className="coverage-status pending">2 matched</span></div>
            <div className="coverage-row"><span className="coverage-icon care">C</span><div className="coverage-info"><strong>Customer service</strong><small>6:00 PM – 11:00 PM</small></div><span className="coverage-status">4 matched</span></div>
            <div className="dashboard-foot"><span className="foot-avatar">A</span><span className="foot-avatar avatar-two">N</span><span className="foot-avatar avatar-three">M</span><span>People ready for the right shift</span></div>
          </div>
          <div className="floating-chip chip-top"><span className="chip-icon">✓</span><span><b>Eligibility checked</b><small>Skills and availability</small></span></div>
          <div className="floating-chip chip-bottom"><span className="chip-icon chip-clock">↗</span><span><b>Less coordination</b><small>One connected workflow</small></span></div>
        </div>
        <div className="hero-bottom"><span>BUILT FOR HOURLY TEAMS</span><div><span>RETAIL</span><i /> <span>RESTAURANTS</span><i /> <span>LOCAL OPERATIONS</span></div></div>
      </section>

      <section className="intro-section" id="how-it-works">
        <div className="section-kicker">ONE CONNECTED WORKFLOW</div>
        <div className="intro-grid">
          <h2>Staffing should feel<br /><em>straightforward.</em></h2>
          <p>Hourly work moves quickly. WorkAnyTime brings the essential pieces into one connected experience, so employers can plan coverage and workers can make informed decisions.</p>
        </div>
        <div className="capability-grid">
          {capabilities.map((item) => (
            <article className="capability-card" key={item.number}>
              <span className="card-number">{item.number}</span>
              <div className="card-arrow" aria-hidden="true">↗</div>
              <h3>{item.title}</h3>
              <p>{item.description}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="audience-section" id="employers">
        <div className="section-kicker">MADE FOR BOTH SIDES OF THE SHIFT</div>
        <div className="audience-grid">
          {audiences.map((audience) => (
            <article className={`audience-card ${audience.tone}`} id={audience.tone === "mint" ? "workers" : undefined} key={audience.eyebrow}>
              <div className="audience-top"><span>{audience.eyebrow}</span><span className="audience-symbol">{audience.tone === "blue" ? "↗" : "✳"}</span></div>
              <h2>{audience.title}</h2>
              <p>{audience.body}</p>
              <ul>{audience.items.map((item) => <li key={item}><span>✓</span>{item}</li>)}</ul>
              <a className="audience-link" href={audience.href}>{audience.action} <span aria-hidden="true">→</span></a>
            </article>
          ))}
        </div>
      </section>

      <section className="principles-section">
        <div className="principles-copy">
          <div className="section-kicker">BUILT AROUND TRUST</div>
          <h2>Good matches start<br />with <em>the right facts.</em></h2>
          <p>Skills and availability matter. WorkAnyTime uses clear eligibility rules to help surface suitable matches. Automated assistance supports the workflow; it does not override required qualifications or employer decisions.</p>
        </div>
        <div className="principle-list">
          <div><span>01</span><section><b>Eligibility before recommendations</b><p>Required skills and availability are checked before a worker is considered a match.</p></section></div>
          <div><span>02</span><section><b>People stay in control</b><p>Employers decide whom to invite. Workers choose whether to accept an offer.</p></section></div>
          <div><span>03</span><section><b>One connected record</b><p>Shift offers, attendance and timesheets follow a consistent workflow.</p></section></div>
        </div>
      </section>

      <section className="closing-section">
        <div className="closing-orb" aria-hidden="true" />
        <div className="section-kicker">LET’S MAKE THE NEXT SHIFT EASIER</div>
        <h2>Bring your people<br />and your plans <em>together.</em></h2>
        <p>Discover a more connected way to coordinate hourly work.</p>
        <a className="button button-light" href={employerUrl}>Explore WorkAnyTime <span aria-hidden="true">→</span></a>
      </section>

      <footer className="site-footer">
        <a className="brand footer-brand" href="#"><span className="brand-mark">WAT</span><span>WorkAnyTime</span></a>
        <span className="footer-powered">Powered by WorkforceConnect</span>
        <span className="footer-copy">© {new Date().getFullYear()} WorkAnyTime. All rights reserved.</span>
      </footer>
    </main>
  );
}
