"use client";

import { FormEvent, useEffect, useState } from "react";
import { api } from "../lib/api";

type Row = Record<string, unknown>;
type Section = "overview" | "tenants" | "employers" | "locations" | "workers" | "shifts";
type DetailKind = Exclude<Section,"overview">;
type AssumeTarget = {contextType:string;userId:string;email?:string|null;displayName:string;tenantId?:string|null;tenantName?:string|null;role:string;workerProfileId?:string|null};
const localAssumeEnabled = process.env.NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";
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
  const [detail,setDetail]=useState<{kind:DetailKind;id:string;data:Row}|null>(null);
  const [detailHistory,setDetailHistory]=useState<Array<{kind:DetailKind;id:string;data:Row}>>([]);
  const [detailLoading,setDetailLoading]=useState(false);
  const [assumeOpen,setAssumeOpen]=useState(false);
  const [assumeTargets,setAssumeTargets]=useState<AssumeTarget[]>([]);
  const [assumeSelection,setAssumeSelection]=useState("");
  const [assumeLoading,setAssumeLoading]=useState(false);

  async function load() {
    setLoading(true);
    try {
      if(section==="overview") setSummary(await api<Row>("/api/v1/admin/overview"));
      else setRows(await api<Row[]>(`/api/v1/admin/${section}`));
    } catch(e) { onNotice(e instanceof Error?e.message:"Unable to load platform data","error"); }
    finally { setLoading(false); }
  }
  useEffect(()=>{void load();},[section]);

  async function openDetail(kind:DetailKind,id:string) {
    setDetail({kind,id,data:{}});setDetailLoading(true);
    try { const data=await api<Row>(`/api/v1/admin/${kind}/${id}/workspace`);setDetail({kind,id,data}); }
    catch(err) {setDetail(null);onNotice(err instanceof Error?err.message:"Unable to load workspace detail","error");}
    finally {setDetailLoading(false);}
  }
  function navigateBack() {
    if(detailHistory.length===0){setDetail(null);return;}
    setDetail(detailHistory[detailHistory.length-1]);
    setDetailHistory(detailHistory.slice(0,-1));
  }
  async function openAssumePicker() {
    setAssumeOpen(true);setAssumeLoading(true);
    try {
      const targets=await api<AssumeTarget[]>("/api/v1/admin/assumable-identities");
      setAssumeTargets(targets);
      if(targets.length>0) setAssumeSelection(`${targets[0].contextType}:${targets[0].userId}:${targets[0].tenantId??""}`);
      if(targets.length===0) onNotice("No active employer memberships or worker profiles are available to test.","info");
    } catch(err) {setAssumeOpen(false);onNotice(err instanceof Error?err.message:"Unable to load test identities","error");}
    finally {setAssumeLoading(false);}
  }
  async function startAssuming() {
    const target=assumeTargets.find(item=>`${item.contextType}:${item.userId}:${item.tenantId??""}`===assumeSelection);
    if(!target) return;
    setAssumeLoading(true);
    try {
      const response=await fetch("/api/local-assume",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({userId:target.userId,contextType:target.contextType,tenantId:target.tenantId??null})});
      const body=await response.json() as {message?:string};
      if(!response.ok) throw new Error(body.message??"Unable to assume selected identity");
      window.location.assign("/");
    } catch(err) {onNotice(err instanceof Error?err.message:"Unable to assume selected identity","error");setAssumeLoading(false);}
  }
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
  const detailCollections:Record<DetailKind,Array<{title:string;key:string;columns:Array<[string,string]>;child?:DetailKind;childId?:string}>>={
    tenants:[
      {title:"Employer accounts",key:"employers",columns:[["Employer","displayName"],["Legal name","legalName"],["Locations","locationCount"],["Status","status"]],child:"employers"},
      {title:"Work locations",key:"locations",columns:[["Location","name"],["Employer","employerName"],["City","city"],["Timezone","timezone"],["Status","status"]],child:"locations"},
      {title:"Shift demand",key:"shifts",columns:[["Role","roleTitle"],["Employer","employerName"],["Location","locationName"],["Starts","startsAt"],["Headcount","headcount"],["Status","status"]],child:"shifts"}],
    employers:[
      {title:"Locations",key:"locations",columns:[["Location","name"],["City","city"],["Region","region"],["Timezone","timezone"],["Status","status"]],child:"locations"},
      {title:"Shift demand",key:"shifts",columns:[["Role","roleTitle"],["Location","locationName"],["Starts","startsAt"],["Headcount","headcount"],["Status","status"]],child:"shifts"}],
    locations:[{title:"Shift demand",key:"shifts",columns:[["Role","roleTitle"],["Starts","startsAt"],["Headcount","headcount"],["Assignments","assignmentCount"],["Status","status"]],child:"shifts"}],
    workers:[
      {title:"Skills & qualifications",key:"skills",columns:[["Skill","name"],["Category","category"],["Proficiency","proficiency"],["Verification","verificationStatus"]]},
      {title:"Weekly availability",key:"availability",columns:[["Weekday","isoWeekday"],["From","startTime"],["To","endTime"],["Timezone","timezone"],["Status","status"]]},
      {title:"Availability exceptions",key:"exceptions",columns:[["Date","localDate"],["From","startTime"],["To","endTime"],["Type","exceptionType"],["Note","note"]]},
      {title:"Shift assignments",key:"assignments",columns:[["Role","roleTitle"],["Employer","employerName"],["Location","locationName"],["Starts","startsAt"],["Status","status"]],child:"shifts",childId:"shiftDemandId"},
      {title:"Timesheets",key:"timesheets",columns:[["Role","roleTitle"],["Employer","employerName"],["Status","status"],["Worked min","workedMinutes"],["Regular min","regularMinutes"],["Overtime min","overtimeMinutes"],["Gross pay","totalPay"]]}],
    shifts:[
      {title:"Required skills",key:"requiredSkills",columns:[["Skill","name"],["Category","category"],["Minimum proficiency","minimumProficiency"],["Required","required"]]},
      {title:"Worker assignments",key:"assignments",columns:[["Worker","workerName"],["Email","email"],["Status","status"],["Starts","startsAt"],["Offer expires","offerExpiresAt"]],child:"workers",childId:"workerId"},
      {title:"Timesheets & attendance",key:"timesheets",columns:[["Worker","workerName"],["Status","status"],["Clock in","clockedInAt"],["Clock out","clockedOutAt"],["Worked min","workedMinutes"],["Overtime min","overtimeMinutes"],["Gross pay","totalPay"]]}]
  };
  function renderCollection(group:{title:string;key:string;columns:Array<[string,string]>;child?:DetailKind;childId?:string}) {
    const list=Array.isArray(detail?.data[group.key])?detail.data[group.key] as Row[]:[];
    return <section className="admin-detail-section" key={group.key}>
      <div className="admin-detail-section-heading"><h3>{group.title}</h3><span>{list.length}</span></div>
      {list.length===0?<p className="admin-detail-empty">No {group.title.toLowerCase()} found.</p>:
      <div className="admin-table-wrap"><table className="admin-table"><thead><tr>{group.columns.map(([label])=><th key={label}>{label}</th>)}{group.child&&<th>Workspace</th>}</tr></thead><tbody>
      {list.map((item,i)=><tr key={String(item.id??i)}>{group.columns.map(([label,key])=><td key={key}>{item[key]===null||item[key]===undefined?"—":typeof item[key]==="boolean"?(item[key]?"Yes":"No"):String(item[key])}</td>)}{group.child&&<td><button className="text-button" onClick={()=>void openDetail(group.child!,String(item[group.childId??"id"]??item.id))}>Open →</button></td>}</tr>)}
      </tbody></table></div>}
    </section>;
  }
  const columns:Record<Exclude<Section,"overview">,Array<[string,string]>>={
    tenants:[["Organization","name"],["Slug","slug"],["Employers","employerCount"],["Locations","locationCount"],["Status","status"]],
    employers:[["Employer","displayName"],["Legal name","legalName"],["Organization","tenantName"],["Locations","locationCount"],["Status","status"]],
    locations:[["Location","name"],["Employer","employerName"],["Organization","tenantName"],["City","city"],["Timezone","timezone"],["Status","status"]],
    workers:[["Worker","displayName"],["Email","email"],["Phone","phoneE164"],["Skills","skills"],["Availability","availability"],["ZIP","homePostalCode"],["Marketplace","marketplaceVisible"],["Status","status"]],
    shifts:[["Role","roleTitle"],["Employer","employerName"],["Organization","tenantName"],["Starts","startsAt"],["Headcount","headcount"],["Status","status"]]
  };
  const detailRecord=(detail?.data.record??{}) as Row;
  const detailTitle=String(detailRecord.displayName??detailRecord.name??detailRecord.roleTitle??detailRecord.givenName??titles[detail?.kind??section]);
  return <section className="admin-workspace">
    <aside className="admin-nav"><div className="admin-nav-title">PLATFORM CONTROL</div>{sections.map(s=><button key={s.id} className={section===s.id?"admin-nav-item selected":"admin-nav-item"} onClick={()=>{setDetail(null);setDetailHistory([]);setSection(s.id);}}><span>{s.label}</span>{section===s.id&&<b>›</b>}</button>)}
      <div className="admin-nav-foot">Restricted administrator access</div>
    </aside>
    <div className="admin-main">
      <div className="admin-heading"><div><p className="eyebrow">WORKFORCECONNECT / ADMIN{detail?" / WORKSPACE":""}</p><h2>{detail?detailTitle:titles[section]}</h2><p className="subtle">{detail?"Detailed record, relationships and activity.":"Cross-tenant platform operations and lifecycle management."}</p></div><div className="admin-heading-actions">{localAssumeEnabled&&<button className="button button-secondary button-small" onClick={()=>void openAssumePicker()}>Assume role</button>}{detail&&<button className="button button-secondary button-small" onClick={navigateBack}>← Back</button>}<button className="button button-secondary button-small" onClick={()=>detail?void openDetail(detail.kind,detail.id):void load()} disabled={loading||detailLoading}>↻ Refresh</button></div></div>
      {localAssumeEnabled&&assumeOpen&&<div className="admin-assume-panel"><div><strong>Test as an existing account</strong><p>Select an active employer membership or worker profile. This switches the local application identity for 30 minutes.</p></div><select aria-label="Select test identity" value={assumeSelection} onChange={e=>setAssumeSelection(e.target.value)} disabled={assumeLoading||assumeTargets.length===0}><option value="">Choose an account…</option>{assumeTargets.map((target,index)=><option key={`${target.contextType}:${target.userId}:${target.tenantId??index}`} value={`${target.contextType}:${target.userId}:${target.tenantId??""}`}>{target.contextType} · {target.displayName} · {target.tenantName??target.role}{target.email?` · ${target.email}`:""}</option>)}</select><div className="admin-assume-actions"><button className="button button-small" onClick={()=>void startAssuming()} disabled={assumeLoading||!assumeSelection}>{assumeLoading?"Loading…":"Assume selected role"}</button><button className="button button-secondary button-small" onClick={()=>setAssumeOpen(false)}>Cancel</button></div></div>}
      {detail?detailLoading?<div className="admin-detail-loading">Loading workspace details…</div>:<div className="admin-detail-view">
        <div className="admin-breadcrumb"><button onClick={()=>{setDetail(null);setDetailHistory([]);}}>Admin</button>{detailHistory.map((item,index)=><span key={`${item.kind}-${item.id}`}><span>›</span><button onClick={()=>{setDetail(item);setDetailHistory(history=>history.slice(0,index));}}>{String(((item.data.record??{}) as Row).displayName??((item.data.record??{}) as Row).name??((item.data.record??{}) as Row).roleTitle??titles[item.kind])}</button></span>)}<span>›</span><strong>{detailTitle}</strong></div>
        <div className="admin-detail-hero"><div><span className="eyebrow">{detail.kind.toUpperCase()} WORKSPACE</span><h3>{detailTitle}</h3><p>{String(detailRecord.email??detailRecord.tenantName??detailRecord.employerName??"Platform-wide record detail")}</p></div><span className={`admin-status-pill status-${String(detailRecord.status??"unknown").toLowerCase()}`}>{String(detailRecord.status??"DETAIL")}</span></div>
        <div className="admin-detail-facts">{Object.entries(detailRecord).filter(([k,v])=>!["id","tenantId","employerId","locationId","userId"].includes(k)&&v!==null&&v!==undefined).map(([k,v])=><div key={k}><span>{k.replace(/([A-Z])/g," $1").replace(/^./,x=>x.toUpperCase())}</span><strong>{typeof v==="boolean"?(v?"Yes":"No"):String(v)}</strong></div>)}</div>
        {detail.kind==="tenants"&&detail.data.counts?<div className="admin-detail-counts">{Object.entries(detail.data.counts as Row).map(([k,v])=><div key={k}><strong>{String(v)}</strong><span>{k}</span></div>)}</div>:null}
        {detailCollections[detail.kind].map(renderCollection)}
      </div>:section==="overview"?<>
        <div className="admin-metrics">{metrics.map(([label,key])=><article className="admin-metric" key={key}><span>{label}</span><strong>{summary[key]===undefined?"—":String(summary[key])}</strong></article>)}</div>
        <div className="admin-callout"><strong>Platform-wide visibility</strong><p>Browse every organization, employer, location, worker profile and shift demand. Administrative changes are recorded in the audit trail. Deletion deactivates records rather than removing historical data.</p></div>
        <div className="admin-quick-links">{sections.slice(1).map(s=><button key={s.id} onClick={()=>{setDetail(null);setSection(s.id);}}>{s.label}<span>Open directory →</span></button>)}</div>
      </>:<>
        {section==="tenants"&&<form className="admin-create" onSubmit={createTenant}><strong>Create organization</strong><input value={tenantName} onChange={e=>setTenantName(e.target.value)} placeholder="Organization name" required/><input value={tenantSlug} onChange={e=>setTenantSlug(e.target.value)} placeholder="unique-url-slug" pattern="[a-z0-9]+(?:-[a-z0-9]+)*" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        {section==="employers"&&<form className="admin-create" onSubmit={createEmployer}><strong>Create employer</strong><input value={employerTenantId} onChange={e=>setEmployerTenantId(e.target.value)} placeholder="Organization ID" required/><input value={employerLegalName} onChange={e=>setEmployerLegalName(e.target.value)} placeholder="Legal name" required/><input value={employerDisplayName} onChange={e=>setEmployerDisplayName(e.target.value)} placeholder="Display name" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        {section==="workers"&&<form className="admin-create" onSubmit={createWorker}><strong>Add worker profile</strong><input value={workerUserId} onChange={e=>setWorkerUserId(e.target.value)} placeholder="Existing platform user ID" required/><input value={workerFirstName} onChange={e=>setWorkerFirstName(e.target.value)} placeholder="First name"/><input value={workerLastName} onChange={e=>setWorkerLastName(e.target.value)} placeholder="Last name"/><button className="button button-small" disabled={busy}>Create profile</button></form>}
        {section==="locations"&&<form className="admin-create" onSubmit={createLocation}><strong>Create location</strong><input value={locationTenantId} onChange={e=>setLocationTenantId(e.target.value)} placeholder="Organization ID" required/><input value={locationEmployerId} onChange={e=>setLocationEmployerId(e.target.value)} placeholder="Employer ID" required/><input value={locationName} onChange={e=>setLocationName(e.target.value)} placeholder="Location name" required/><button className="button button-small" disabled={busy}>Create</button></form>}
        <div className="admin-table-tools"><span>{visible.length} records</span><input value={filter} onChange={e=>setFilter(e.target.value)} placeholder={`Search ${titles[section].toLowerCase()}…`}/></div>
        <div className="admin-table-wrap"><table className="admin-table"><thead><tr>{columns[section].map(([label])=><th key={label}>{label}</th>)}<th>Actions</th></tr></thead><tbody>
          {visible.map((row,i)=><tr key={String(row.id??i)}>{columns[section].map(([label,key])=><td key={key}>{key==="marketplaceVisible"?(row[key]?"Visible":"Hidden"):row[key]===null||row[key]===undefined?"—":String(row[key])}</td>)}<td><div className="admin-actions">
            <button className="text-button" onClick={()=>void openDetail(section,String(row.id))}>Open →</button>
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
