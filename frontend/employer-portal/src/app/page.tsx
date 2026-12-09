"use client";

import { FormEvent, useEffect, useState } from "react";
import { useSession } from "next-auth/react";
import AuthControls from "../components/AuthControls";
import AdminWorkspace from "../components/AdminWorkspace";
import { api, recordId } from "../lib/api";

type Skill = { code?: string; skillCode?: string; name?: string; category?: string };
type MatchResult = { candidates?: Array<Record<string, unknown>>; eligibleWorkerCount?: number; evaluatedWorkerCount?: number };
type Notice = { kind: "success" | "error" | "info"; text: string };
type CalendarShift = { id: string; roleTitle: string; startsAt: string; endsAt: string; timezone: string; location: string; locationId?: string; locationName?: string; employerName?: string; status?: string; headcount?: number; hourlyPayAmount?: number | string | null; currencyCode?: string | null; confirmedCount?: number; pendingOfferCount?: number; description?: string; requiredSkills?: string };
type AssumedContext = { active: boolean; contextType?: "EMPLOYER" | "WORKER" | null; tenantId?: string | null; label?: string | null };

const initialNotice: Notice = { kind: "info", text: "Connect to your WorkforceConnect API to get started." };
const localAuthEnabled = process.env.NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";

export default function Home() {
  const [mode, setMode] = useState<"employer" | "worker" | "admin">("employer");
  const { status: nextAuthStatus } = useSession();
  const [backendAuthStatus, setBackendAuthStatus] = useState<"loading" | "authenticated" | "unauthenticated">("loading");
  const authStatus = localAuthEnabled ? nextAuthStatus : backendAuthStatus;
  const [notice, setNotice] = useState<Notice>(initialNotice);
  const [busy, setBusy] = useState(false);
  const [identity, setIdentity] = useState<Record<string, unknown> | null>(null);
  const [tenantId, setTenantId] = useState("");
  const [employerId, setEmployerId] = useState("");
  const [locationId, setLocationId] = useState("");
  const [demandId, setDemandId] = useState("");
  const [matches, setMatches] = useState<MatchResult | null>(null);
  const [staffing, setStaffing] = useState<Record<string, unknown> | null>(null);
  const [calendarShifts, setCalendarShifts] = useState<CalendarShift[]>([]);
  const [employerShifts, setEmployerShifts] = useState<CalendarShift[]>([]);
  const [employerWorkspaceInfo, setEmployerWorkspaceInfo] = useState<{tenant?:Record<string,unknown>;employers?:Array<Record<string,unknown>>;locations?:Array<Record<string,unknown>>}>({});
  const [workerAssignments, setWorkerAssignments] = useState<Array<Record<string, unknown>>>([]);
  const [workerAvailability, setWorkerAvailability] = useState<Array<Record<string, unknown>>>([]);
  const [assumedContext, setAssumedContext] = useState<AssumedContext | null>(null);
  const [userRoles, setUserRoles] = useState<string[]>([]);
  const [assumeChecked, setAssumeChecked] = useState(false);
  const [offers, setOffers] = useState<Array<Record<string, unknown>>>([]);
  const [skills, setSkills] = useState<Skill[]>([]);
  const [requiredSkills, setRequiredSkills] = useState<string[]>([]);
  const [workerSkills, setWorkerSkills] = useState<string[]>([]);
  const [availabilityDay, setAvailabilityDay] = useState("6");
  const [profile, setProfile] = useState({ givenName: "", familyName: "", phoneE164: "", homePostalCode: "", preferredTravelDistanceKm: "15" });

  useEffect(() => {
    let cancelled = false;
    async function initializeWorkspace() {
      let assumed: AssumedContext | null = null;
      try {
        const response = await fetch("/api/local-assume", { cache: "no-store" });
        assumed = response.ok ? await response.json() as AssumedContext : null;
      } catch { /* Normal sign-in and manual workspace selection remain available. */ }
      if (cancelled) return;
      if (assumed?.active && assumed.contextType) {
        sessionStorage.removeItem("wc-tenant-id");
        sessionStorage.removeItem("wc-employer-id");
        sessionStorage.removeItem("wc-location-id");
        setAssumedContext(assumed);
        setUserRoles([assumed.contextType === "WORKER" ? "WORKER" : "EMPLOYER"]);
        setMode(assumed.contextType === "WORKER" ? "worker" : "employer");
        setAssumeChecked(true);
        try {
          if (assumed.contextType === "EMPLOYER" && assumed.tenantId) await hydrateEmployerWorkspace(assumed.tenantId);
          if (assumed.contextType === "WORKER") await hydrateWorkerWorkspace();
        } catch (error) {
          const message = error && typeof error === "object" && "message" in error
            ? String((error as {message:unknown}).message) : "Unable to load the selected account workspace.";
          setNotice({kind:"error",text:message});
        }
        return;
      }
      setAssumeChecked(true);
      const savedTenant = sessionStorage.getItem("wc-tenant-id");
      if (savedTenant) setTenantId(savedTenant);
      const savedEmployer = sessionStorage.getItem("wc-employer-id");
      if (savedEmployer) setEmployerId(savedEmployer);
      const savedLocation = sessionStorage.getItem("wc-location-id");
      if (savedLocation) setLocationId(savedLocation);
    }
    void initializeWorkspace();
    return () => { cancelled = true; };
  }, []);


  useEffect(() => {
    if (localAuthEnabled || !assumeChecked || assumedContext?.active) return;
    let cancelled = false;
    async function resolveSpringSession() {
      try {
        const response = await fetch("/api/backend/api/v1/identity/me", { cache: "no-store" });
        if (!response.ok) {
          if (!cancelled) setBackendAuthStatus("unauthenticated");
          return;
        }
        const context = await response.json() as Record<string, unknown>;
        if (cancelled) return;
        const roles = Array.isArray(context.roles) ? context.roles.map(String) : [];
        setIdentity(context);
        setUserRoles(roles);
        if (roles.includes("PLATFORM_ADMIN")) setMode("admin");
        else if (roles.includes("EMPLOYER")) setMode("employer");
        else if (roles.includes("WORKER")) setMode("worker");
        else setMode("employer");
        setBackendAuthStatus("authenticated");
      } catch {
        if (!cancelled) setBackendAuthStatus("unauthenticated");
      }
    }
    void resolveSpringSession();
    return () => { cancelled = true; };
  }, [assumeChecked, assumedContext?.active]);

  useEffect(() => {
    if (!localAuthEnabled || authStatus !== "authenticated" || !assumeChecked || assumedContext?.active) return;
    let cancelled = false;
    async function resolveWorkspaceRoles() {
      try {
        const context = await api<Record<string, unknown>>("/api/v1/identity/me");
        if (cancelled) return;
        const roles = Array.isArray(context.roles) ? context.roles.map(String) : [];
        setIdentity(context);
        setUserRoles(roles);
        if (roles.includes("PLATFORM_ADMIN")) setMode("admin");
        else if (roles.includes("EMPLOYER")) setMode("employer");
        else if (roles.includes("WORKER")) setMode("worker");
        else setMode("employer");
      } catch (error) {
        if (!cancelled) {
          const message = error && typeof error === "object" && "message" in error
            ? String((error as {message:unknown}).message) : "Unable to resolve your workspace permissions.";
          setNotice({kind:"error",text:message});
        }
      }
    }
    void resolveWorkspaceRoles();
    return () => { cancelled = true; };
  }, [authStatus, assumeChecked, assumedContext?.active]);

  const configured = authStatus === "authenticated";

  async function run<T>(action: () => Promise<T>, success: string, onSuccess?: (value: T) => void) {
    setBusy(true);
    setNotice({ kind: "info", text: "Working…" });
    try {
      const value = await action();
      onSuccess?.(value);
      setNotice({ kind: "success", text: success });
    } catch (error) {
      const message = error && typeof error === "object" && "message" in error
        ? String((error as { message: unknown }).message) : "Unexpected error";
      setNotice({ kind: "error", text: message });
    } finally { setBusy(false); }
  }

  async function hydrateEmployerWorkspace(assumedTenantId: string) {
    setNotice({kind:"info",text:"Loading the selected employer workspace and its shifts…"});
    const workspace = await api<{tenant:Record<string,unknown>;employers:Array<Record<string,unknown>>;locations:Array<Record<string,unknown>>;shifts:CalendarShift[]}>("/api/v1/tenants/"+assumedTenantId+"/shift-demands/workspace");
    setEmployerWorkspaceInfo({tenant:workspace.tenant,employers:workspace.employers,locations:workspace.locations});
    setTenantId(assumedTenantId);
    sessionStorage.setItem("wc-tenant-id",assumedTenantId);
    const firstEmployer = workspace.employers?.[0];
    const firstLocation = workspace.locations?.find(item=>!firstEmployer || item.employerId===firstEmployer.id) ?? workspace.locations?.[0];
    if(firstEmployer?.id){setEmployerId(String(firstEmployer.id));sessionStorage.setItem("wc-employer-id",String(firstEmployer.id));}
    if(firstLocation?.id){setLocationId(String(firstLocation.id));sessionStorage.setItem("wc-location-id",String(firstLocation.id));}
    const shifts = workspace.shifts ?? [];
    setEmployerShifts(shifts);
    setCalendarShifts(shifts.map(shift=>({...shift,location:String(shift.locationId??"")})));
    if(shifts.length>0){
      setDemandId(shifts[0].id);
      try {
        const snapshot=await api<Record<string,unknown>>("/api/v1/tenants/"+assumedTenantId+"/shift-demands/"+shifts[0].id+"/staffing");
        setStaffing(snapshot);
      } catch { setStaffing(null); }
    } else {setDemandId("");setStaffing(null);}
    setNotice({kind:"success",text:"Loaded "+(workspace.employers?.length??0)+" employer accounts, "+(workspace.locations?.length??0)+" locations and "+shifts.length+" shifts for "+String(workspace.tenant?.name??"this organization")+"."});
  }

  async function hydrateWorkerWorkspace() {
    setNotice({kind:"info",text:"Loading the selected worker profile, skills, availability and shift history…"});
    const [workerProfile, savedSkills, availability, assignments, workerOffers, catalogue] = await Promise.all([
      api<Record<string,unknown>>("/api/v1/workers/me"),
      api<Skill[]>("/api/v1/workers/me/skills"),
      api<Array<Record<string,unknown>>>("/api/v1/workers/me/availability/rules"),
      api<Array<Record<string,unknown>>>("/api/v1/workers/me/assignments"),
      api<Array<Record<string,unknown>>>("/api/v1/workers/me/offers"),
      api<Skill[]>("/api/v1/skills")
    ]);
    if(workerProfile.profileExists){
      setProfile({
        givenName:String(workerProfile.givenName??""),
        familyName:String(workerProfile.familyName??""),
        phoneE164:String(workerProfile.phoneE164??""),
        homePostalCode:String(workerProfile.homePostalCode??""),
        preferredTravelDistanceKm:String(workerProfile.preferredTravelDistanceKm??15)
      });
    }
    setWorkerSkills(savedSkills.map(skill=>String(skill.code??"")).filter(Boolean));
    setSkills(catalogue);
    setWorkerAvailability(availability);
    setWorkerAssignments(assignments);
    setOffers(workerOffers);
    setNotice({kind:"success",text:"Loaded worker profile, "+savedSkills.length+" skills, "+availability.length+" availability rules and "+assignments.length+" shift assignments."});
  }

  async function connect() {
    await run(() => api<Record<string, unknown>>("/api/v1/identity/me"), "Connected to WorkforceConnect.", setIdentity);
  }

  async function createTenant(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    await run(() => api<Record<string, unknown>>("/api/v1/tenants", { method: "POST", body: JSON.stringify({ name: data.get("name"), slug: data.get("slug") }) }), "Tenant created.", value => {
      const id = recordId(value); if (id) { setTenantId(id); sessionStorage.setItem("wc-tenant-id", id); setUserRoles(old => old.includes("EMPLOYER") ? old : [...old, "EMPLOYER"]); setMode("employer"); }
    });
  }

  async function createEmployer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    await run(() => api<Record<string, unknown>>(`/api/v1/tenants/${tenantId}/employers`, { method: "POST", body: JSON.stringify({ legalName: data.get("legalName"), displayName: data.get("displayName"), businessType: data.get("businessType") }) }), "Employer account created.", value => {
      const id = recordId(value); if (id) { setEmployerId(id); sessionStorage.setItem("wc-employer-id", id); }
    });
  }

  async function createLocation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    await run(() => api<Record<string, unknown>>(`/api/v1/tenants/${tenantId}/employers/${employerId}/locations`, { method: "POST", body: JSON.stringify({ name: data.get("name"), countryCode: data.get("countryCode"), timezone: data.get("timezone"), city: data.get("city"), region: data.get("region"), postalCode: data.get("postalCode") }) }), "Location created.", value => {
      const id = recordId(value); if (id) { setLocationId(id); sessionStorage.setItem("wc-location-id", id); }
    });
  }

  async function createDemand(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    await run(() => {
      const timezone = String(data.get("timezone"));
      const start = localDateTimeToIso(String(data.get("startsAt")), timezone);
      const end = localDateTimeToIso(String(data.get("endsAt")), timezone);
      return api<Record<string, unknown>>(`/api/v1/tenants/${tenantId}/shift-demands`, { method: "POST", body: JSON.stringify({
        employerId, locationId, roleTitle: data.get("roleTitle"), description: data.get("description"), startsAt: start, endsAt: end,
        timezone, headcount: Number(data.get("headcount")), hourlyPayAmount: Number(data.get("hourlyPayAmount")),
        currencyCode: data.get("currencyCode"), requiredSkills: requiredSkills.map(skillCode => ({ skillCode, minimumProficiency: "BEGINNER", required: true }))
      }) });
    }, "Draft shift demand created.", value => { const id = recordId(value); if (id) { setDemandId(id); setCalendarShifts(old => [...old, { id, roleTitle: String(data.get("roleTitle")), startsAt: localDateTimeToIso(String(data.get("startsAt")), String(data.get("timezone"))), endsAt: localDateTimeToIso(String(data.get("endsAt")), String(data.get("timezone"))), timezone: String(data.get("timezone")), location: locationId }]); } });
  }

  async function publishDemand() {
    await run(() => api(`/api/v1/tenants/${tenantId}/shift-demands/${demandId}/publish`, { method: "POST" }), "Shift demand published.");
  }

  async function loadMatches() {
    await run(() => api<MatchResult>(`/api/v1/tenants/${tenantId}/shift-demands/${demandId}/matches?limit=50`), "Eligible candidates loaded.", setMatches);
  }

  async function loadStaffing() {
    await run(() => api<Record<string, unknown>>(`/api/v1/tenants/${tenantId}/shift-demands/${demandId}/staffing`), "Staffing snapshot refreshed.", setStaffing);
  }

  async function sendOffer(worker: string) {
    await run(() => api(`/api/v1/tenants/${tenantId}/shift-demands/${demandId}/offers`, { method: "POST", body: JSON.stringify({ workerId: worker }) }), "Shift offer sent.");
  }

  async function loadSkills() {
    await run(() => api<Skill[]>("/api/v1/skills"), "Skill catalogue loaded.", setSkills);
  }

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    await run(() => api("/api/v1/workers/me", { method: "PUT", body: JSON.stringify({ ...profile, preferredTravelDistanceKm: Number(profile.preferredTravelDistanceKm) }) }), "Worker profile saved.", () => { setUserRoles(old => old.includes("WORKER") ? old : [...old, "WORKER"]); setMode("worker"); });
  }

  async function saveSkills() {
    await run(() => api("/api/v1/workers/me/skills", { method: "PUT", body: JSON.stringify(workerSkills.map(skillCode => ({ skillCode, proficiency: "INTERMEDIATE" }))) }), "Worker skills saved.");
  }

  async function saveAvailability(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    await run(() => api("/api/v1/workers/me/availability/rules", { method: "POST", body: JSON.stringify({
      isoWeekday: Number(availabilityDay), startTime: data.get("startTime"), endTime: data.get("endTime"),
      timezone: data.get("timezone"), effectiveFrom: data.get("effectiveFrom")
    }) }), "Availability rule saved.");
  }

  async function setVisibility(visible: boolean) {
    await run(() => api("/api/v1/workers/me/marketplace-visibility", { method: "PUT", body: JSON.stringify({ visible }) }), visible ? "Marketplace visibility enabled." : "Marketplace visibility disabled.");
  }

  async function loadOffers() {
    await run(() => api<Array<Record<string, unknown>>>("/api/v1/workers/me/offers"), "Your offers loaded.", setOffers);
  }

  async function respondOffer(id: string, accept: boolean) {
    await run(() => api(`/api/v1/workers/me/offers/${id}/${accept ? "accept" : "decline"}`, { method: "POST", body: JSON.stringify({}) }), accept ? "Offer accepted." : "Offer declined.", () => loadOffers());
  }

  return (
    <main className={`shell ${configured ? "is-authenticated" : "is-guest"}`}>
      <header className="topbar">
        <a className="brand" href="#"><span className="brand-mark">WAT</span><span>Work<span className="brand-light">AnyTime</span></span></a>
        <span className="environment">API-first workforce platform</span>
      </header>
      <section className="intro">
        <div><p className="eyebrow">HOURLY WORKFORCE OPERATIONS</p><h1>Put every available hour to work.</h1><p className="lede">One place for employers to plan coverage and for workers to share skills, availability and shift preferences.</p></div>
        <div className="intro-stat"><strong>01</strong><span>Retail & restaurants first</span></div>
      </section>
      <section className="connection panel">
        <div className="section-heading"><div><p className="eyebrow">SECURE API CONNECTION</p><h2>Sign in to WorkAnyTime</h2></div><span className={configured ? "status status-ready" : "status"}>{configured ? "Authenticated" : "Sign-in required"}</span></div>
        <div className="connection-form"><p className="subtle">{localAuthEnabled ? "Local development mode: use the synthetic local developer identity. Do not enable this mode outside your isolated machine." : "Sign in securely to access the workspace assigned to your account. Your available workspaces are determined by your active platform roles."}</p><AuthControls />{configured && <button className="button button-secondary" disabled={busy} onClick={connect}>Verify API access</button>}</div>
        {identity && <p className="subtle">Authenticated API identity verified.</p>}
        <p className="hint">{localAuthEnabled ? "The local profile bypasses API authentication only. Tenant membership and role permissions are still enforced." : "Configure the OIDC issuer, client ID, client secret and server-side API URL in the deployment environment. The backend continues to enforce tenant membership and permissions."}</p>
      </section>

      <nav className="tabs" aria-label="Workspace">
        {assumedContext?.active ? <span className="pill">{assumedContext.contextType === "WORKER" ? "Worker test workspace" : "Employer test workspace"} · Existing account data</span> : !configured ? <span className="pill">Sign in to open your workspace</span> : <>
          {(userRoles.includes("EMPLOYER") || userRoles.length === 0) && <button className={mode === "employer" ? "tab active" : "tab"} onClick={() => setMode("employer")}>Employer workspace</button>}
          {(userRoles.includes("WORKER") || userRoles.length === 0) && <button className={mode === "worker" ? "tab active" : "tab"} onClick={() => setMode("worker")}>Worker workspace</button>}
          {userRoles.includes("PLATFORM_ADMIN") && <button className={mode === "admin" ? "tab active" : "tab"} onClick={() => setMode("admin")}>Platform admin</button>}
        </>}
      </nav>
      <div className={`notice notice-${notice.kind}`} role="status">{notice.text}</div>

      {mode === "admin" ? <AdminWorkspace busy={busy} onNotice={(text, kind) => setNotice({text,kind})} /> : mode === "employer" ? (
        <section className="workspace">
          <div className="section-heading"><div><p className="eyebrow">EMPLOYER OPERATIONS</p><h2>Build your staffing plan</h2></div><span className="pill">Employer portal</span></div>
          {assumedContext?.contextType==="EMPLOYER"&&<article className="panel assumed-entity-summary">
            <div className="section-heading"><div><p className="eyebrow">ASSUMED EMPLOYER ACCOUNT</p><h3>{String(employerWorkspaceInfo.tenant?.name??"Organization workspace")}</h3></div><span className="status status-ready">{String(employerWorkspaceInfo.tenant?.status??"ACTIVE")}</span></div>
            <div className="entity-summary-grid"><div><strong>Employer accounts</strong>{(employerWorkspaceInfo.employers??[]).map(item=><span key={String(item.id)}>{String(item.displayName)} · {String(item.legalName??"")} ({String(item.status)})</span>)}</div><div><strong>Locations</strong>{(employerWorkspaceInfo.locations??[]).map(item=><span key={String(item.id)}>{String(item.name)} · {String(item.city??"")} {String(item.region??"")} · {String(item.timezone)}</span>)}</div></div>
          </article>}
          <div className="grid">
            <article className="panel">
              <Step number="01" title="Create your organization" description="Set up the tenant that owns your workforce operations." />
              <form onSubmit={createTenant} className="form-stack">
                <Field label="Organization name" name="name" placeholder="Northstar Hospitality" required />
                <Field label="Unique URL slug" name="slug" placeholder="northstar-hospitality" pattern="[a-z0-9]+(?:-[a-z0-9]+)*" required />
                <button className="button" disabled={!configured || busy}>Create organization</button>
              </form>
              <IdValue label="Tenant ID" value={tenantId} onChange={setTenantId} />
            </article>
            <article className="panel">
              <Step number="02" title="Add an employer" description="Create the legal or operating employer account." />
              <form onSubmit={createEmployer} className="form-stack">
                <Field label="Legal name" name="legalName" placeholder="Northstar Hospitality LLC" required />
                <Field label="Display name" name="displayName" placeholder="Northstar" required />
                <label className="field"><span>Business type</span><select name="businessType"><option value="COMPANY">Company</option><option value="FRANCHISE">Franchise</option><option value="SOLE_PROPRIETOR">Sole proprietor</option><option value="NONPROFIT">Nonprofit</option><option value="OTHER">Other</option></select></label>
                <button className="button" disabled={!configured || !tenantId || busy}>Create employer</button>
              </form>
              <IdValue label="Employer ID" value={employerId} onChange={setEmployerId} />
            </article>
            <article className="panel">
              <Step number="03" title="Add a work location" description="Use the location's IANA time zone for accurate scheduling." />
              <form onSubmit={createLocation} className="form-stack">
                <Field label="Location name" name="name" placeholder="Downtown store" required />
                <div className="two-fields"><Field label="City" name="city" placeholder="Dallas" /><Field label="State / region" name="region" placeholder="TX" /></div>
                <div className="two-fields"><Field label="Postal code" name="postalCode" placeholder="75009" /><Field label="Country code" name="countryCode" defaultValue="US" required /></div>
                <Field label="IANA time zone" name="timezone" defaultValue="America/Chicago" required />
                <button className="button" disabled={!configured || !tenantId || !employerId || busy}>Create location</button>
              </form>
              <IdValue label="Location ID" value={locationId} onChange={setLocationId} />
            </article>
            <article className="panel">
              <Step number="04" title="Publish a shift" description="Create a draft staffing demand, then publish it for matching." />
              <form onSubmit={createDemand} className="form-stack">
                <Field label="Role title" name="roleTitle" placeholder="Restaurant associate" required />
                <Field label="Description" name="description" placeholder="Front-of-house service and closing duties" />
                <div className="two-fields"><Field label="Start (local)" name="startsAt" type="datetime-local" required /><Field label="End (local)" name="endsAt" type="datetime-local" required /></div>
                <div className="two-fields"><Field label="Headcount" name="headcount" type="number" defaultValue="2" required /><Field label="Hourly pay" name="hourlyPayAmount" type="number" step="0.01" defaultValue="18" required /></div>
                <div className="two-fields"><Field label="Currency" name="currencyCode" defaultValue="USD" required /><Field label="IANA time zone" name="timezone" defaultValue="America/Chicago" required /></div>
                <SkillPicker skills={skills} selected={requiredSkills} onToggle={code => setRequiredSkills(old => old.includes(code) ? old.filter(x => x !== code) : [...old, code])} onLoad={loadSkills} busy={busy} />
                <button className="button" disabled={!configured || !tenantId || !employerId || !locationId || busy}>Create draft shift</button>
              </form>
              <IdValue label="Demand ID" value={demandId} onChange={setDemandId} />
              <div className="button-row"><button className="button button-secondary" disabled={!configured || !demandId || busy} onClick={publishDemand}>Publish demand</button><button className="button button-secondary" disabled={!configured || !demandId || busy} onClick={loadMatches}>Find eligible workers</button></div>
            </article>
          </div>
          <section className="operations-dashboard">
            <article className="panel dashboard-card">
              <div className="section-heading"><div><p className="eyebrow">LIVE STAFFING SNAPSHOT</p><h3>Selected shift coverage</h3></div><button className="button button-secondary button-small" disabled={!configured || !tenantId || !demandId || busy} onClick={loadStaffing}>Refresh</button></div>
              {staffing ? <div className="metric-grid">
                <Metric label="Required" value={staffing.headcount} />
                <Metric label="Confirmed" value={staffing.confirmedCount} />
                <Metric label="Open slots" value={staffing.openSlots} />
                <Metric label="Pending offers" value={staffing.pendingOfferCount} />
              </div> : <p className="hint">Create a shift demand, then refresh to load its confirmed coverage and outstanding offers.</p>}
              {staffing && <p className="subtle">Demand status: {String(staffing.status ?? "—")}</p>}
            </article>
            <ShiftCalendar shifts={calendarShifts} />
            <article className="panel shift-details-card">
              <div className="section-heading"><div><p className="eyebrow">WORKSPACE DATA</p><h3>Shift details</h3></div><span className="pill">{employerShifts.length} shifts</span></div>
              {employerShifts.length===0 ? <p className="hint">No shift demands are currently associated with this employer membership.</p> :
                <div className="shift-detail-list">{employerShifts.map(shift=><div className="shift-detail" key={shift.id}>
                  <div className="shift-detail-top"><strong>{shift.roleTitle}</strong><span className="status">{shift.status??"—"}</span></div>
                  <p>{shift.employerName} · {shift.locationName}</p>
                  <p>{formatShiftRange(shift.startsAt,shift.endsAt,shift.timezone)}</p>
                  <div className="shift-detail-meta"><span>{shift.headcount??0} workers needed</span><span>{shift.confirmedCount??0} confirmed</span><span>{shift.pendingOfferCount??0} pending offers</span><span>{shift.hourlyPayAmount==null?"Pay not set":String(shift.currencyCode??"USD")+" "+shift.hourlyPayAmount+"/hr"}</span></div>
                  {shift.description&&<p className="subtle">{shift.description}</p>}
                  {shift.requiredSkills&&<p className="subtle">Skills: {shift.requiredSkills}</p>}
                  <button className="button button-secondary button-small" onClick={()=>{setDemandId(shift.id);void api<Record<string,unknown>>("/api/v1/tenants/"+tenantId+"/shift-demands/"+shift.id+"/staffing").then(setStaffing).catch(()=>setStaffing(null));}}>View staffing</button>
                </div>)}</div>}
            </article>
          </section>
          {matches && <article className="panel results"><div className="section-heading"><div><p className="eyebrow">DETERMINISTIC MATCHING</p><h3>{matches.eligibleWorkerCount ?? matches.candidates?.length ?? 0} eligible workers</h3></div><span className="pill">Employer controlled</span></div><p className="subtle">Candidates are filtered by required skills, availability and active assignment conflicts. Offers are sent only after an employer action.</p>
            {(matches.candidates ?? []).map((candidate, index) => <div className="candidate" key={String(candidate.workerId ?? index)}><div><strong>{String(candidate.displayName ?? "Eligible worker")}</strong><p>{Array.isArray(candidate.reasons) ? candidate.reasons.join(" · ") : "Eligibility checks passed"}</p></div><div className="candidate-action"><b>{String(candidate.matchScore ?? "—")}/100</b><button className="button button-small" onClick={() => sendOffer(String(candidate.workerId))} disabled={busy}>Send offer</button></div></div>)}
          </article>}
        </section>
      ) : (
        <section className="workspace">
          <div className="section-heading"><div><p className="eyebrow">WORKER EXPERIENCE</p><h2>Make your availability visible</h2></div><span className="pill">Worker workspace</span></div>
          <div className="grid">
            <article className="panel">
              <Step number="01" title="Your worker profile" description="Keep your contact and travel preferences current." />
              <form className="form-stack" onSubmit={saveProfile}>
                <div className="two-fields"><Field label="First name" value={profile.givenName} onChange={v => setProfile(p => ({ ...p, givenName: v }))} /><Field label="Last name" value={profile.familyName} onChange={v => setProfile(p => ({ ...p, familyName: v }))} /></div>
                <Field label="Phone (E.164)" value={profile.phoneE164} onChange={v => setProfile(p => ({ ...p, phoneE164: v }))} placeholder="+12145550123" />
                <div className="two-fields"><Field label="Home ZIP / postal code" value={profile.homePostalCode} onChange={v => setProfile(p => ({ ...p, homePostalCode: v }))} /><Field label="Travel distance (km)" type="number" value={profile.preferredTravelDistanceKm} onChange={v => setProfile(p => ({ ...p, preferredTravelDistanceKm: v }))} /></div>
                <button className="button" disabled={!configured || busy}>Save worker profile</button>
              </form>
            </article>
            <article className="panel">
              <Step number="02" title="Skills and experience" description="Choose skills from the shared retail and restaurant taxonomy." />
              <SkillPicker skills={skills} selected={workerSkills} onToggle={code => setWorkerSkills(old => old.includes(code) ? old.filter(x => x !== code) : [...old, code])} onLoad={loadSkills} busy={busy} />
              <button className="button" disabled={!configured || !workerSkills.length || busy} onClick={saveSkills}>Save my skills</button>
              <p className="hint">Skills are self-declared until an employer or authorized process verifies them.</p>
            </article>
            <article className="panel">
              <Step number="03" title="Weekly availability" description="Availability uses local time and an IANA time zone." />
              <form className="form-stack" onSubmit={saveAvailability}>
                <label className="field"><span>Day of week</span><select value={availabilityDay} onChange={e => setAvailabilityDay(e.target.value)}><option value="1">Monday</option><option value="2">Tuesday</option><option value="3">Wednesday</option><option value="4">Thursday</option><option value="5">Friday</option><option value="6">Saturday</option><option value="7">Sunday</option></select></label>
                <div className="two-fields"><Field label="Start time" name="startTime" type="time" defaultValue="09:00" required /><Field label="End time" name="endTime" type="time" defaultValue="17:00" required /></div>
                <Field label="IANA time zone" name="timezone" defaultValue="America/Chicago" required />
                <Field label="Effective from" name="effectiveFrom" type="date" required />
                <button className="button" disabled={!configured || busy}>Save availability</button>
              </form>
            </article>
            <article className="panel">
              <Step number="04" title="Marketplace and offers" description="You control whether employers can discover your profile." />
              <div className="button-row"><button className="button" disabled={!configured || busy} onClick={() => setVisibility(true)}>Make me discoverable</button><button className="button button-secondary" disabled={!configured || busy} onClick={() => setVisibility(false)}>Pause discovery</button></div>
              <div className="divider" />
              <button className="button button-secondary" disabled={!configured || busy} onClick={loadOffers}>Refresh my shift offers</button>
              {offers.map((offer, index) => <div className="offer" key={String(offer.offerId ?? index)}><div><strong>{String(offer.roleTitle ?? offer.shiftTitle ?? "Shift offer")}</strong><p>{String(offer.employerName??"Employer")} · {String(offer.locationName??"Location")}</p><p>{formatShiftRange(String(offer.startsAt??""),String(offer.endsAt??""),String(offer.timezone??"UTC"))} · {String(offer.status ?? "PENDING")}</p><p>{offer.hourlyPayAmount==null?"Pay not set":String(offer.currencyCode??"USD")+" "+String(offer.hourlyPayAmount)+"/hr"}</p></div>{String(offer.status)==="OFFERED"&&<div className="button-row"><button className="button button-small" disabled={busy} onClick={() => respondOffer(String(offer.offerId), true)}>Accept</button><button className="button button-small button-secondary" disabled={busy} onClick={() => respondOffer(String(offer.offerId), false)}>Decline</button></div>}</div>)}
            </article>
          </div>
          <article className="panel shift-details-card worker-shift-details">
            <div className="section-heading"><div><p className="eyebrow">MY WORK</p><h3>Shift details & history</h3></div><span className="pill">{workerAssignments.length} assignments</span></div>
            {workerAssignments.length===0 ? <p className="hint">No shift assignments yet. New offers and confirmed shifts will appear here.</p> :
              <div className="shift-detail-list">{workerAssignments.map((shift,index)=><div className="shift-detail" key={String(shift.assignmentId??index)}>
                <div className="shift-detail-top"><strong>{String(shift.roleTitle??"Shift")}</strong><span className="status">{String(shift.assignmentStatus??"—")}</span></div>
                <p>{String(shift.employerName??"Employer")} · {String(shift.locationName??"Location")}</p>
                <p>{formatShiftRange(String(shift.startsAt??""),String(shift.endsAt??""),String(shift.timezone??"UTC"))}</p>
                <div className="shift-detail-meta"><span>{shift.hourlyPayAmount==null?"Pay not set":String(shift.currencyCode??"USD")+" "+String(shift.hourlyPayAmount)+"/hr"}</span><span>{shift.attendanceStatus?"Time: "+String(shift.attendanceStatus):"Attendance not started"}</span><span>{shift.workedMinutes==null?"":String(shift.workedMinutes)+" worked minutes"}</span><span>{shift.overtimeMinutes==null?"":String(shift.overtimeMinutes)+" overtime minutes"}</span></div>
                {typeof shift.description==="string"&&shift.description.length>0&&<p className="subtle">{shift.description}</p>}
              </div>)}</div>}
            <div className="availability-summary"><strong>Saved weekly availability</strong>{workerAvailability.length===0?<p className="hint">No recurring availability rules saved.</p>:workerAvailability.map((rule,index)=><span key={String(rule.id??index)}>Day {String(rule.isoWeekday)} · {String(rule.startTime)}–{String(rule.endTime)} · {String(rule.timezone)}</span>)}</div>
          </article>
        </section>
      )}
      <footer><span>WorkAnyTime <span className="subtle">· powered by WorkforceConnect</span></span><span>Deterministic eligibility · Human-controlled decisions · Tenant-aware APIs</span></footer>
    </main>
  );
}

function formatShiftRange(startsAt:string,endsAt:string,timeZone:string) {
  if(!startsAt||!endsAt) return "Schedule not available";
  try {
    const date=new Intl.DateTimeFormat(undefined,{timeZone,weekday:"short",month:"short",day:"numeric",year:"numeric"}).format(new Date(startsAt));
    const time=new Intl.DateTimeFormat(undefined,{timeZone,hour:"numeric",minute:"2-digit"}).format(new Date(startsAt));
    const end=new Intl.DateTimeFormat(undefined,{timeZone,hour:"numeric",minute:"2-digit"}).format(new Date(endsAt));
    return date+" · "+time+"–"+end+" ("+timeZone+")";
  } catch { return startsAt+" – "+endsAt; }
}

function localDateTimeToIso(value: string, timeZone: string): string {
  if (!value) throw new Error("Shift start and end are required.");
  const [datePart, timePart] = value.split("T");
  const [year, month, day] = datePart.split("-").map(Number);
  const [hour, minute] = timePart.split(":").map(Number);
  const desired = Date.UTC(year, month - 1, day, hour, minute);
  const formatter = new Intl.DateTimeFormat("en-US", {
    timeZone, year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23"
  });
  let guess = desired;
  for (let i = 0; i < 3; i++) {
    const parts = Object.fromEntries(formatter.formatToParts(new Date(guess)).map(part => [part.type, part.value]));
    const represented = Date.UTC(Number(parts.year), Number(parts.month) - 1, Number(parts.day),
      Number(parts.hour), Number(parts.minute), Number(parts.second));
    const delta = desired - represented;
    if (delta === 0) break;
    guess += delta;
  }
  const result = new Date(guess);
  const values = Object.fromEntries(formatter.formatToParts(result).map(part => [part.type, part.value]));
  if (Number(values.year) !== year || Number(values.month) !== month || Number(values.day) !== day ||
      Number(values.hour) !== hour || Number(values.minute) !== minute) {
    throw new Error("That local time is invalid in the selected time zone during a daylight-saving clock change.");
  }
  return result.toISOString();
}

function Field(props: { label: string; name?: string; value?: string; onChange?: (value: string) => void; placeholder?: string; type?: string; defaultValue?: string; required?: boolean; pattern?: string; step?: string }) {
  return <label className="field"><span>{props.label}</span><input name={props.name} type={props.type ?? "text"} value={props.value} defaultValue={props.value === undefined ? props.defaultValue : undefined} onChange={props.onChange ? e => props.onChange?.(e.target.value) : undefined} placeholder={props.placeholder} required={props.required} pattern={props.pattern} step={props.step} /></label>;
}

function Step({ number, title, description }: { number: string; title: string; description: string }) {
  return <div className="step"><span>{number}</span><div><h3>{title}</h3><p>{description}</p></div></div>;
}

function IdValue({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return <label className="field id-field"><span>{label} (editable)</span><input value={value} onChange={e => onChange(e.target.value)} placeholder="Generated after creation; paste an existing ID if needed" /></label>;
}

function SkillPicker({ skills, selected, onToggle, onLoad, busy }: { skills: Skill[]; selected: string[]; onToggle: (code: string) => void; onLoad: () => void; busy: boolean }) {
  return <div className="skill-picker"><div className="skill-heading"><span>Skill requirements / skills</span><button type="button" className="text-button" onClick={onLoad} disabled={busy}>Load catalogue</button></div>
    {skills.length === 0 ? <p className="hint">Load the catalogue to select supported skills.</p> : <div className="skill-list">{skills.map((skill, index) => { const code = skill.code ?? skill.skillCode ?? ""; return <label className="skill-option" key={code || index}><input type="checkbox" checked={selected.includes(code)} onChange={() => onToggle(code)} /><span>{skill.name ?? code}<small>{skill.category ?? code}</small></span></label>; })}</div>}
  </div>;
}

function Metric({ label, value }: { label: string; value: unknown }) {
  return <div className="metric"><span>{label}</span><strong>{value === undefined || value === null ? "—" : String(value)}</strong></div>;
}

function ShiftCalendar({ shifts }: { shifts: CalendarShift[] }) {
  const [month, setMonth] = useState(() => {
    const now = new Date();
    return new Date(now.getFullYear(), now.getMonth(), 1);
  });
  const year = month.getFullYear();
  const monthIndex = month.getMonth();
  const firstWeekday = new Date(year, monthIndex, 1).getDay();
  const daysInMonth = new Date(year, monthIndex + 1, 0).getDate();
  const cells = Array.from({ length: Math.ceil((firstWeekday + daysInMonth) / 7) * 7 }, (_, index) => {
    const day = index - firstWeekday + 1;
    return day > 0 && day <= daysInMonth ? day : null;
  });
  const byDay = new Map<string, CalendarShift[]>();
  for (const shift of shifts) {
    const date = new Intl.DateTimeFormat("en-CA", { timeZone: shift.timezone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(shift.startsAt));
    byDay.set(date, [...(byDay.get(date) ?? []), shift]);
  }
  const monthLabel = month.toLocaleDateString(undefined, { month: "long", year: "numeric" });
  return <article className="panel calendar-card">
    <div className="section-heading"><div><p className="eyebrow">SHIFT CALENDAR</p><h3>{monthLabel}</h3></div>
      <div className="calendar-nav"><button aria-label="Previous month" onClick={() => setMonth(new Date(year, monthIndex - 1, 1))}>‹</button><button aria-label="Next month" onClick={() => setMonth(new Date(year, monthIndex + 1, 1))}>›</button></div>
    </div>
    <div className="calendar-grid">{["Sun","Mon","Tue","Wed","Thu","Fri","Sat"].map(day => <span className="calendar-weekday" key={day}>{day}</span>)}
      {cells.map((day, index) => {
        const key = day ? `${year}-${String(monthIndex + 1).padStart(2,"0")}-${String(day).padStart(2,"0")}` : "";
        const events = byDay.get(key) ?? [];
        return <div className={day ? "calendar-day" : "calendar-day calendar-empty"} key={index}>
          {day && <><span>{day}</span>{events.map(event => <small key={event.id} title={event.roleTitle}>{event.roleTitle}</small>)}</>}
        </div>;
      })}
    </div>
    <p className="hint">Calendar currently shows shifts created in this browser session. A persisted, tenant-scoped demand listing API is a follow-up backend capability.</p>
  </article>;
}
