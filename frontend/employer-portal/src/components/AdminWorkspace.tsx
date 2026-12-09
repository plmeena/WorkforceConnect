"use client";

import { FormEvent, useEffect, useState } from "react";
import { api } from "../lib/api";

type Row = Record<string, unknown>;
type Section = "overview" | "tenants" | "employers" | "locations" | "workers" | "shifts";
const sections: Array<{id:Section;label:string}> = [
  {id:"overview",label:"Overview"},{id:"tenants",label:"Organizations"},
  {id:"employers",label:"Employers"},{id:"locations",label:"Locations"},
  {id:"workers",label:"Workers"},{id:"shifts",label:"Shift demands"}
];
const titles: Record<Section,string> = {
  overview:"Platform overview",tenants:"Organizations",employers:"Employer accounts",
  locations:"Work locations",workers:"Worker directory",shifts:"Shift demands"
};

export default function AdminWorkspace({busy,onNotice}:{busy:boolean;onNotice:(message:string,kind:"success"|"error"|"info")=>void}) {
  const [section,setSection]=useState<Section>("overview");
  const [summary,setSummary]=useState<Row>({});
  const [rows,setRows]=useState<Row[]>([]);
  const [loading,setLoading]=useState(false);
  const [tenantName,setTenantName]=useState("");
  const [tenantSlug,setTenantSlug]=useState("");
  const [employerTenantId,setEmployerTenantId]=useState("");
  const [employerLegalName,setEmployerLegalName]=useState("");
  const [employerDisplayName,setEmployerDisplayName]=useState("");
  const [locationTenantId,setLocationTenantId]=useState("");
  const [locationEmployerId,setLocationEmployerId]=useState("");
  const [locationName,setLocationName]=useState("");
  const [workerUserId,setWorkerUserId]=useState("");
  const [workerFirstName,setWorkerFirstName]=useState("");
  const [workerLastName,setWorkerLastName]=useState("");
  const [filter,setFilter]=useState("");

  async function load() {
    setLoading(true);
    try {
      if(section==="overview") setSummary(await api<Row>("/api/v1/admin/overview"));
      else setRows(await api<Row[]>(`/api/v1/admin/${section}`));
    } catch(e) { onNotice(e instanceof Error?e.message:"Unable to load platform data","error"); }
    finally { setLoading(false); }
  }
  useEffect(()=>{void load();},[section]);

  async function createTenant(e:FormEvent) {
    e.preventDefault();
    try {
      await api("/api/v1/admin/tenants",{method:"POST",body:JSON.stringify({name:tenantName,slug:tenantSlug})});
      setTenantName("");setTenantSlug("");onNotice("Organization created","success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Create failed","error");}
  }
  async function createEmployer(e:FormEvent) {
    e.preventDefault();
    try {
      await api(`/api/v1/admin/tenants/${employerTenantId}/employers`,{method:"POST",body:JSON.stringify({legalName:employerLegalName,displayName:employerDisplayName,businessType:"COMPANY"})});
      setEmployerLegalName("");setEmployerDisplayName("");onNotice("Employer account created","success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Create failed","error");}
  }
  async function createWorker(e:FormEvent) {
    e.preventDefault();
    try {
      await api("/api/v1/admin/workers",{method:"POST",body:JSON.stringify({userId:workerUserId,givenName:workerFirstName,familyName:workerLastName})});
      setWorkerUserId("");setWorkerFirstName("");setWorkerLastName("");onNotice("Worker profile provisioned","success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Create failed","error");}
  }
  async function createLocation(e:FormEvent) {
    e.preventDefault();
    try {
      await api(`/api/v1/admin/tenants/${locationTenantId}/employers/${locationEmployerId}/locations`,{method:"POST",body:JSON.stringify({name:locationName,countryCode:"US",timezone:"America/Chicago"})});
      setLocationName("");onNotice("Work location created","success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Create failed","error");}
  }
  async function changeStatus(row:Row,status:string) {
    const id=String(row.id);
    const resource=section==="tenants"?"tenants":section;
    if(!["tenants","employers","locations","workers"].includes(resource)) return;
    try {
      await api(`/api/v1/admin/${resource}/${id}`,{method:"PATCH",body:JSON.stringify({status})});
      onNotice(`${resource.slice(0,-1)} status updated`,"success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Update failed","error");}
  }
  async function edit(row:Row) {
    const resource=section==="tenants"?"tenants":section;
    let body:Row={};
    if(section==="tenants") { const name=window.prompt("Organization name",String(row.name??"")); if(name===null)return; body={name}; }
    else if(section==="employers") { const displayName=window.prompt("Employer display name",String(row.displayName??"")); if(displayName===null)return; const legalName=window.prompt("Legal name",String(row.legalName??"")); if(legalName===null)return; body={displayName,legalName}; }
    else if(section==="locations") { const name=window.prompt("Location name",String(row.name??"")); if(name===null)return; const city=window.prompt("City",String(row.city??"")); if(city===null)return; const region=window.prompt("State / region",String(row.region??"")); if(region===null)return; body={name,city,region}; }
    else if(section==="workers") { const givenName=window.prompt("First name",String(row.givenName??"")); if(givenName===null)return; const familyName=window.prompt("Last name",String(row.familyName??"")); if(familyName===null)return; body={givenName,familyName}; }
    else return;
    try { await api(`/api/v1/admin/${resource}/${String(row.id)}`,{method:"PATCH",body:JSON.stringify(body)}); onNotice("Record updated","success");void load(); }
    catch(err) {onNotice(err instanceof Error?err.message:"Update failed","error");}
  }
  async function remove(row:Row) {
    const resource=section==="tenants"?"tenants":section;
    const label=String(row.name??row.displayName??row.legalName??row.email??"this record");
    if(!window.confirm(`Deactivate ${label}? This is a soft delete; historical records are retained.`)) return;
    try {
      await api(`/api/v1/admin/${resource}/${String(row.id)}`,{method:"DELETE"});
      onNotice("Record deactivated; history retained","success");void load();
    } catch(err) {onNotice(err instanceof Error?err.message:"Delete failed","error");}
  }
  const visible=rows.filter(row=>JSON.stringify(row).toLowerCase().includes(filter.toLowerCase()));
  const metrics=[
    ["Organizations","tenantCount"],["Employers","employerCount"],["Locations","locationCount"],
    ["Workers","workerCount"],["Active workers","activeWorkerCount"],["Shift demands","shiftDemandCount"]
  ];
  const columns:Record<Exclude<Section,"overview">,Array<[string,string]>>={
    tenants:[["Organization","name"],["Slug","slug"],["Employers","employerCount"],["Locations","locationCount"],["Status","status"]],
    employers:[["Employer","displayName"],["Legal name","legalName"],["Organization","tenantName"],["Locations","locationCount"],["Status","status"]],
    locations:[["Location","name"],["Employer","employerName"],["Organization","tenantName"],["City","city"],["Timezone","timezone"],["Status","status"]],
    workers:[["Worker","displayName"],["Email","email"],["Phone","phoneE164"],["Skills","skills"],["Availability","availability"],["ZIP","homePostalCode"],["Marketplace","marketplaceVisible"],["Status","status"]],
    shifts:[["Role","roleTitle"],["Employer","employerName"],["Organization","tenantName"],["Starts","startsAt"],["Headcount","headcount"],["Status","status"]]
  };
  return <section className="admin-workspace">
    <aside className="admin-nav"><div className="admin-nav-title">PLATFORM CONTROL</div>{sections.map(s=><button key={s.id} className={section===s.id?"admin-nav-item selected":"admin-nav-item"} onClick={()=>setSection(s.id)}><span>{s.label}</span>{section===s.id&&<b>›</b>}</button>)}
      <div className="admin-nav-foot">Restricted administrator access</div>
    </aside>
    <div className="admin-main">
      <div className="admin-heading"><div><p className="eyebrow">WORKFORCECONNECT / ADMIN</p><h2>{titles[section]}</h2><p className="subtle">Cross-tenant platform operations and lifecycle management.</p></div><button className="button button-secondary button-small" onClick={()=>void load()} disabled={loading}>↻ Refresh</button></div>
      {section==="overview"?<>
        <div className="admin-metrics">{metrics.map(([label,key])=><article className="admin-metric" key={key}><span>{label}</span><strong>{summary[key]===undefined?"—":String(summary[key])}</strong></article>)}</div>
        <div className="admin-callout"><strong>Platform-wide visibility</strong><p>Browse every organization, employer, location, worker profile and shift demand. Administrative changes are recorded in the audit trail. Deletion deactivates records rather than removing historical data.</p></div>
        <div className="admin-quick-links">{sections.slice(1).map(s=><button key={s.id} onClick={()=>setSection(s.id)}>{s.label}<span>Open directory →</span></button>)}</div>
      </>:<>
        {section==="tenants"&&<form className="admin-create" onSubmit={createTenant}><strong>Create organization</strong><input value={tenantName} onChange={e=>setTenantName(e.target.value)} placeholder="Organization name" required/><input value={tenantSlug} onChange={e=>setTenantSlug(e.target.value)} placeholder="unique-url-slug" pattern="[a-z0-9]+(?:-[a-z0-9]+)*" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        {section==="employers"&&<form className="admin-create" onSubmit={createEmployer}><strong>Create employer</strong><input value={employerTenantId} onChange={e=>setEmployerTenantId(e.target.value)} placeholder="Organization ID" required/><input value={employerLegalName} onChange={e=>setEmployerLegalName(e.target.value)} placeholder="Legal name" required/><input value={employerDisplayName} onChange={e=>setEmployerDisplayName(e.target.value)} placeholder="Display name" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        {section==="workers"&&<form className="admin-create" onSubmit={createWorker}><strong>Add worker profile</strong><input value={workerUserId} onChange={e=>setWorkerUserId(e.target.value)} placeholder="Existing platform user ID" required/><input value={workerFirstName} onChange={e=>setWorkerFirstName(e.target.value)} placeholder="First name"/><input value={workerLastName} onChange={e=>setWorkerLastName(e.target.value)} placeholder="Last name"/><button className="button button-small" disabled={busy}>Create profile</button></form>}
        {section==="locations"&&<form className="admin-create" onSubmit={createLocation}><strong>Create location</strong><input value={locationTenantId} onChange={e=>setLocationTenantId(e.target.value)} placeholder="Organization ID" required/><input value={locationEmployerId} onChange={e=>setLocationEmployerId(e.target.value)} placeholder="Employer ID" required/><input value={locationName} onChange={e=>setLocationName(e.target.value)} placeholder="Location name" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        <div className="admin-table-tools"><span>{visible.length} records</span><input value={filter} onChange={e=>setFilter(e.target.value)} placeholder={`Search ${titles[section].toLowerCase()}…`}/></div>
        <div className="admin-table-wrap"><table className="admin-table"><thead><tr>{columns[section].map(([label])=><th key={label}>{label}</th>)}<th>Actions</th></tr></thead><tbody>
          {visible.map((row,i)=><tr key={String(row.id??i)}>{columns[section].map(([label,key])=><td key={key}>{key==="marketplaceVisible"?(row[key]?"Visible":"Hidden"):row[key]===null||row[key]===undefined?"—":String(row[key])}</td>)}<td><div className="admin-actions">
            {["tenants","employers","locations","workers"].includes(section)&&<select aria-label={`Change status for ${String(row.name??row.displayName??row.email??"record")}`} value={String(row.status??"")} onChange={e=>void changeStatus(row,e.target.value)}><option value={String(row.status??"")}>{String(row.status??"Status")}</option>{(section==="locations"?["ACTIVE","INACTIVE"]:section==="workers"?["ACTIVE","PAUSED","SUSPENDED","DELETED"]:["ACTIVE","SUSPENDED",section==="tenants"?"CLOSED":"CLOSED"]).filter(x=>x!==row.status).map(x=><option key={x}>{x}</option>)}</select>}
            {["tenants","employers","locations","workers"].includes(section)&&<button className="text-button danger-text" onClick={()=>void remove(row)}>Deactivate</button>}
          </div></td></tr>)}
          {!loading&&visible.length===0&&<tr><td colSpan={columns[section].length+1} className="admin-empty">No records found.</td></tr>}
        </tbody></table>{loading&&<p className="admin-empty">Loading…</p>}</div>
        {section==="workers"&&<p className="hint">A worker identity must first exist in the identity provider and platform user registry. Enter that existing platform user ID to provision the worker profile. Admins can then edit, pause, suspend or deactivate it.</p>}
        {section==="shifts"&&<p className="hint">Shift demand history is visible platform-wide. Shift creation and detailed scheduling remain in the employer workflow.</p>}
      </>}
    </div>
  </section>;
}
