import { useEffect, useMemo, useState } from "react";
import {
  ActivityIndicator, Pressable, SafeAreaView, ScrollView, StyleSheet,
  Switch, Text, TextInput, View
} from "react-native";
import * as AuthSession from "expo-auth-session";
import * as SecureStore from "expo-secure-store";
import { api } from "../src/lib/api";

type Offer = {
  offerId:string; roleTitle:string; startsAt:string; endsAt:string; timezone:string;
  hourlyPayAmount:number; currencyCode:string; locationName:string; employerName:string; status:string
};
type Skill = { code:string; name:string; category:string; description?:string; proficiency?:Proficiency };
type WorkerProfile = { profileExists:boolean; givenName?:string; familyName?:string; phoneE164?:string; homePostalCode?:string; preferredTravelDistanceKm?:number; marketplaceVisible?:boolean };
type AvailabilityRule = { id:string; isoWeekday:number; startTime:string; endTime:string; timezone:string; effectiveFrom:string; effectiveUntil?:string|null; status:string };
type Proficiency = "BEGINNER"|"INTERMEDIATE"|"ADVANCED"|"EXPERT"|"UNSPECIFIED";
const PROFICIENCIES:Proficiency[]=["BEGINNER","INTERMEDIATE","ADVANCED","EXPERT","UNSPECIFIED"];
const WEEKDAYS=[{label:"Mon",value:1},{label:"Tue",value:2},{label:"Wed",value:3},{label:"Thu",value:4},{label:"Fri",value:5},{label:"Sat",value:6},{label:"Sun",value:7}];
const issuer=process.env.EXPO_PUBLIC_OIDC_ISSUER??"";
const clientId=process.env.EXPO_PUBLIC_OIDC_CLIENT_ID??"";
const redirectUri=AuthSession.makeRedirectUri({scheme:"workforceconnect"});
const deviceTimezone=Intl.DateTimeFormat().resolvedOptions().timeZone||"UTC";
const localToday=(()=>{const date=new Date();return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,"0")}-${String(date.getDate()).padStart(2,"0")}`;})();

export default function WorkerHome(){
  const discovery=AuthSession.useAutoDiscovery(issuer||"https://invalid.example.test");
  const [request,response,promptAsync]=AuthSession.useAuthRequest({
    clientId,redirectUri,responseType:AuthSession.ResponseType.Code,
    scopes:["openid","profile","email"],usePKCE:true
  },discovery);
  const [signedIn,setSignedIn]=useState(false);
  const [profileExists,setProfileExists]=useState(false);
  const [offers,setOffers]=useState<Offer[]>([]);
  const [skills,setSkills]=useState<Skill[]>([]);
  const [availabilityRules,setAvailabilityRules]=useState<AvailabilityRule[]>([]);
  const [selectedSkills,setSelectedSkills]=useState<Record<string,Proficiency>>({});
  const [givenName,setGivenName]=useState("");
  const [familyName,setFamilyName]=useState("");
  const [phone,setPhone]=useState("");
  const [postalCode,setPostalCode]=useState("");
  const [travelDistance,setTravelDistance]=useState("25");
  const [weekday,setWeekday]=useState(1);
  const [startTime,setStartTime]=useState("09:00");
  const [endTime,setEndTime]=useState("17:00");
  const [effectiveFrom,setEffectiveFrom]=useState(localToday);
  const [marketplaceVisible,setMarketplaceVisible]=useState(false);
  const [message,setMessage]=useState("Sign in to manage your work profile and shift offers.");
  const [busy,setBusy]=useState(false);
  const [activeSection,setActiveSection]=useState<"offers"|"profile"|"availability">("offers");
  const skillGroups=useMemo(()=>skills.reduce<Record<string,Skill[]>>((groups,skill)=>{
    (groups[skill.category||"Other"]??=[]).push(skill);return groups;
  },{}),[skills]);

  async function loadOffers(){
    const data=await api<Offer[]>("/api/v1/workers/me/offers");setOffers(data);
  }
  async function loadSkills(){
    const [catalog,saved]=await Promise.all([
      api<Skill[]>("/api/v1/skills"),
      api<Array<{code:string;proficiency:Proficiency}>>("/api/v1/workers/me/skills")
    ]);
    setSkills(catalog);
    setSelectedSkills(Object.fromEntries(saved.map(skill=>[skill.code,skill.proficiency])));
  }
  async function loadProfile(){
    const profile=await api<WorkerProfile>("/api/v1/workers/me");
    if(profile.profileExists){
      setGivenName(profile.givenName??"");setFamilyName(profile.familyName??"");
      setPhone(profile.phoneE164??"");setPostalCode(profile.homePostalCode??"");
      setTravelDistance(profile.preferredTravelDistanceKm===undefined?"":String(profile.preferredTravelDistanceKm));
      setMarketplaceVisible(Boolean(profile.marketplaceVisible));
    }
  }
  async function loadAvailability(){
    const rules=await api<AvailabilityRule[]>("/api/v1/workers/me/availability/rules");
    setAvailabilityRules(rules);
  }
  async function loadWorkspace(){
    setBusy(true);
    try{await Promise.all([loadOffers(),loadSkills(),loadProfile(),loadAvailability()]);setMessage("Your worker workspace is ready.");}
    catch(error){setMessage(error instanceof Error?error.message:"Unable to load your workspace.");}
    finally{setBusy(false);}
  }
  useEffect(()=>{
    if(response?.type!=="success"||!response.params.code||!discovery||!request?.codeVerifier)return;
    let active=true;
    (async()=>{
      try{
        const tokens=await AuthSession.exchangeCodeAsync({
          clientId,code:response.params.code,redirectUri,
          extraParams:{code_verifier:request.codeVerifier!}
        },discovery);
        if(!tokens.accessToken)throw new Error("The identity provider did not return an access token.");
        await SecureStore.setItemAsync("wc_access_token",tokens.accessToken);
        if(active){setSignedIn(true);setMessage("Signed in securely.");void loadWorkspace();}
      }catch(error){if(active)setMessage(error instanceof Error?error.message:"Sign-in failed.");}
    })();
    return()=>{active=false;};
  },[response,discovery,request]);

  useEffect(()=>{
    SecureStore.getItemAsync("wc_access_token").then(token=>{
      if(token){setSignedIn(true);void loadWorkspace();}
    });
  },[]);

  async function run(action:()=>Promise<void>,success:string){
    setBusy(true);
    try{await action();setMessage(success);}
    catch(error){setMessage(error instanceof Error?error.message:"The request could not be completed.");}
    finally{setBusy(false);}
  }
  async function saveProfile(){
    const distance=travelDistance.trim()===""?null:Number(travelDistance);
    if(distance!==null&&(!Number.isInteger(distance)||distance<0||distance>500))throw new Error("Travel distance must be a whole number from 0 to 500 km.");
    if(phone.trim()&&!/^\+[1-9][0-9]{7,14}$/.test(phone.trim()))throw new Error("Enter phone in international E.164 format, for example +12125550123.");
    await api("/api/v1/workers/me",{method:"PUT",body:JSON.stringify({
      givenName:givenName.trim()||null,familyName:familyName.trim()||null,
      phoneE164:phone.trim()||null,homePostalCode:postalCode.trim()||null,
      preferredTravelDistanceKm:distance
    })});
  }
  async function saveSkills(){
    const body=Object.entries(selectedSkills).map(([skillCode,proficiency])=>({skillCode,proficiency}));
    const saved=await api<Array<{code:string;name:string;proficiency:Proficiency}>>("/api/v1/workers/me/skills",{method:"PUT",body:JSON.stringify(body)});
    setSelectedSkills(Object.fromEntries(saved.map(skill=>[skill.code,skill.proficiency])));
  }
  async function saveAvailability(){
    if(!/^([01]\d|2[0-3]):[0-5]\d$/.test(startTime)||!/^([01]\d|2[0-3]):[0-5]\d$/.test(endTime))throw new Error("Enter times in 24-hour HH:MM format.");
    if(startTime===endTime)throw new Error("Start and end times cannot be the same.");
    if(!/^\d{4}-\d{2}-\d{2}$/.test(effectiveFrom)||Number.isNaN(Date.parse(effectiveFrom)))throw new Error("Enter the effective date as YYYY-MM-DD.");
    await api("/api/v1/workers/me/availability/rules",{method:"POST",body:JSON.stringify({
      isoWeekday:weekday,startTime,endTime,timezone:deviceTimezone,effectiveFrom
    })});
    await loadAvailability();
  }
  async function toggleMarketplace(value:boolean){
    setMarketplaceVisible(value);
    await run(async()=>{await api("/api/v1/workers/me/marketplace-visibility",{method:"PUT",body:JSON.stringify({visible:value})});},
      value?"Your profile is visible to marketplace matching.":"Your profile is hidden from marketplace matching.");
  }
  async function respond(offerId:string,accept:boolean){
    await run(async()=>{
      await api(`/api/v1/workers/me/offers/${offerId}/${accept?"accept":"decline"}`,{method:"POST",body:JSON.stringify({})});
      await loadOffers();
    },accept?"Shift accepted.":"Shift declined.");
  }
  async function signOut(){
    await SecureStore.deleteItemAsync("wc_access_token");setSignedIn(false);setOffers([]);
    setSkills([]);setSelectedSkills({});setMessage("You have signed out.");
  }
  const nav=(section:typeof activeSection,label:string)=><Pressable style={[styles.tab,activeSection===section&&styles.tabActive]} onPress={()=>setActiveSection(section)}><Text style={[styles.tabText,activeSection===section&&styles.tabTextActive]}>{label}</Text></Pressable>;

  return <SafeAreaView style={styles.safe}><ScrollView contentContainerStyle={styles.container}>
    <View style={styles.brandRow}><View style={styles.mark}><Text style={styles.markText}>WAT</Text></View><Text style={styles.brand}>Work<Text style={styles.brandAccent}>AnyTime</Text></Text></View>
    <Text style={styles.eyebrow}>WORKER APP</Text><Text style={styles.title}>Your work, on your schedule.</Text>
    <Text style={styles.subtitle}>Manage your profile, availability and shift offers in one place.</Text>
    <View style={styles.status}><Text style={styles.statusText}>{message}</Text></View>
    {!signedIn?<Pressable style={styles.primary} disabled={!issuer||!clientId||!request||!discovery||busy} onPress={()=>promptAsync()}><Text style={styles.primaryText}>Sign in securely</Text></Pressable>:<>
      <View style={styles.nav}>{nav("offers","Offers")}{nav("profile","My profile")}{nav("availability","Availability")}</View>
      {busy&&<ActivityIndicator color="#087f78" style={{marginVertical:8}}/>}
      {activeSection==="offers"&&<>
        <View style={styles.sectionRow}><Text style={styles.sectionTitle}>Your shift offers</Text><Pressable onPress={()=>void run(loadOffers,"Offers refreshed.")}><Text style={styles.link}>Refresh</Text></Pressable></View>
        {offers.length===0?<Text style={styles.empty}>No shift offers yet. Keep your skills and availability up to date.</Text>:offers.map(offer=><View style={styles.offer} key={offer.offerId}>
          <Text style={styles.offerTitle}>{offer.roleTitle}</Text><Text style={styles.meta}>{offer.employerName} · {offer.locationName}</Text>
          <Text style={styles.meta}>{new Date(offer.startsAt).toLocaleString()} – {new Date(offer.endsAt).toLocaleTimeString()}</Text>
          <Text style={styles.pay}>{offer.currencyCode} {offer.hourlyPayAmount}/hr · {offer.status}</Text>
          {offer.status==="OFFERED"&&<View style={styles.actions}>
            <Pressable style={styles.primarySmall} disabled={busy} onPress={()=>void respond(offer.offerId,true)}><Text style={styles.primaryText}>Accept</Text></Pressable>
            <Pressable style={styles.secondarySmall} disabled={busy} onPress={()=>void respond(offer.offerId,false)}><Text style={styles.secondaryText}>Decline</Text></Pressable>
          </View>}
        </View>)}
      </>}
      {activeSection==="profile"&&<>
        <Text style={styles.sectionTitle}>Your worker profile</Text>
        <Text style={styles.fieldLabel}>First name</Text><TextInput style={styles.input} value={givenName} onChangeText={setGivenName} placeholder="First name" autoCapitalize="words"/>
        <Text style={styles.fieldLabel}>Last name</Text><TextInput style={styles.input} value={familyName} onChangeText={setFamilyName} placeholder="Last name" autoCapitalize="words"/>
        <Text style={styles.fieldLabel}>Phone (E.164 format)</Text><TextInput style={styles.input} value={phone} onChangeText={setPhone} placeholder="+12125550123" keyboardType="phone-pad"/>
        <Text style={styles.fieldLabel}>Home ZIP / postal code</Text><TextInput style={styles.input} value={postalCode} onChangeText={setPostalCode} placeholder="Postal code"/>
        <Text style={styles.fieldLabel}>Preferred travel distance (km)</Text><TextInput style={styles.input} value={travelDistance} onChangeText={setTravelDistance} keyboardType="number-pad" placeholder="25"/>
        <Pressable style={styles.primary} disabled={busy} onPress={()=>void run(saveProfile,"Worker profile saved.")}><Text style={styles.primaryText}>Save profile</Text></Pressable>
        <Text style={styles.sectionTitle}>Skills and experience</Text>
        <Text style={styles.helper}>Select the skills you can perform. Self-declared skills may require employer verification.</Text>
        {Object.entries(skillGroups).map(([category,items])=><View key={category} style={styles.skillGroup}>
          <Text style={styles.category}>{category}</Text>
          {items.map(skill=><View style={styles.skillRow} key={skill.code}>
            <Pressable style={styles.skillSelect} onPress={()=>setSelectedSkills(current=>{
              const next={...current};if(next[skill.code])delete next[skill.code];else next[skill.code]="INTERMEDIATE";return next;
            })}><View style={[styles.check,selectedSkills[skill.code]&&styles.checkSelected]}>{selectedSkills[skill.code]&&<Text style={styles.checkText}>✓</Text>}</View><Text style={styles.skillName}>{skill.name}</Text></Pressable>
            {selectedSkills[skill.code]&&<View style={styles.proficiency}>{PROFICIENCIES.map(level=><Pressable key={level} onPress={()=>setSelectedSkills(current=>({...current,[skill.code]:level}))}><Text style={[styles.level,selectedSkills[skill.code]===level&&styles.levelActive]}>{level[0]}</Text></Pressable>)}</View>}
          </View>)}
        </View>)}
        <Pressable style={styles.primary} disabled={busy} onPress={()=>void run(saveSkills,"Your skills have been saved.")}><Text style={styles.primaryText}>Save skills ({Object.keys(selectedSkills).length})</Text></Pressable>
        <View style={styles.visibility}><View style={{flex:1}}><Text style={styles.skillName}>Marketplace visibility</Text><Text style={styles.helper}>Allow eligible employers to find you for matching shifts.</Text></View><Switch value={marketplaceVisible} onValueChange={toggleMarketplace} trackColor={{true:"#087f78"}}/></View>
      </>}
      {activeSection==="availability"&&<>
        <Text style={styles.sectionTitle}>Weekly availability</Text>
        <Text style={styles.helper}>Add a recurring weekly time window. Times use your device timezone: {deviceTimezone}.</Text>
        <Text style={styles.fieldLabel}>Day of week</Text><View style={styles.dayRow}>{WEEKDAYS.map(day=><Pressable key={day.value} style={[styles.day,weekday===day.value&&styles.dayActive]} onPress={()=>setWeekday(day.value)}><Text style={[styles.dayText,weekday===day.value&&styles.dayTextActive]}>{day.label}</Text></Pressable>)}</View>
        <Text style={styles.fieldLabel}>Start time (24-hour)</Text><TextInput style={styles.input} value={startTime} onChangeText={setStartTime} placeholder="09:00"/>
        <Text style={styles.fieldLabel}>End time (24-hour)</Text><TextInput style={styles.input} value={endTime} onChangeText={setEndTime} placeholder="17:00"/>
        <Text style={styles.fieldLabel}>Effective from (YYYY-MM-DD)</Text><TextInput style={styles.input} value={effectiveFrom} onChangeText={setEffectiveFrom} placeholder="2026-12-07"/>
        <Pressable style={styles.primary} disabled={busy} onPress={()=>void run(saveAvailability,"Weekly availability rule added.")}><Text style={styles.primaryText}>Add availability</Text></Pressable>
        <Text style={styles.sectionTitle}>Saved availability rules</Text>
        {availabilityRules.length===0?<Text style={styles.empty}>No recurring availability has been added yet.</Text>:availabilityRules.map(rule=><View key={rule.id} style={styles.offer}><Text style={styles.offerTitle}>{WEEKDAYS.find(day=>day.value===rule.isoWeekday)?.label??"Day"} · {rule.startTime.slice(0,5)}–{rule.endTime.slice(0,5)}</Text><Text style={styles.meta}>{rule.timezone} · From {rule.effectiveFrom}</Text><Text style={styles.meta}>{rule.status}</Text></View>)}
        <Text style={styles.helper}>Availability rules are additive in this initial mobile release. Existing rules cannot yet be edited or deleted in the app.</Text>
      </>}
      <Pressable style={styles.secondaryWide} onPress={signOut}><Text style={styles.secondaryText}>Sign out</Text></Pressable>
    </>}
    <Text style={styles.footer}>Your profile and availability are under your control. WorkAnyTime is powered by WorkforceConnect. Eligibility and shift assignment decisions are enforced by its APIs.</Text>
  </ScrollView></SafeAreaView>;
}

const styles=StyleSheet.create({
 safe:{flex:1,backgroundColor:"#f3f7f7"},container:{padding:22,paddingTop:34,gap:12},
 brandRow:{flexDirection:"row",alignItems:"center",gap:10,marginBottom:20},mark:{width:36,height:36,borderRadius:10,backgroundColor:"#087f78",alignItems:"center",justifyContent:"center"},
 markText:{color:"white",fontWeight:"800",fontSize:18},brand:{color:"#172b3a",fontWeight:"800",fontSize:18},brandAccent:{color:"#087f78",fontWeight:"500"},
 eyebrow:{color:"#087f78",fontWeight:"800",letterSpacing:1.5,fontSize:11},title:{color:"#172b3a",fontSize:30,fontWeight:"800",lineHeight:36},
 subtitle:{color:"#627586",fontSize:14,lineHeight:21},status:{backgroundColor:"#e6f4f2",borderRadius:10,padding:13,marginTop:8},statusText:{color:"#06645f",fontSize:13},
 primary:{backgroundColor:"#087f78",padding:14,borderRadius:10,alignItems:"center",marginTop:8},primaryText:{color:"white",fontWeight:"800"},
 secondaryText:{color:"#06645f",fontWeight:"800"},sectionRow:{flexDirection:"row",justifyContent:"space-between",alignItems:"center",marginTop:12},
 sectionTitle:{fontSize:19,fontWeight:"800",color:"#172b3a",marginTop:10},link:{color:"#087f78",fontWeight:"700"},
 offer:{backgroundColor:"white",borderWidth:1,borderColor:"#dce5e9",borderRadius:12,padding:16,gap:7},offerTitle:{fontSize:16,color:"#172b3a",fontWeight:"800"},
 meta:{color:"#627586",fontSize:12},pay:{color:"#06645f",fontWeight:"700",fontSize:13,marginTop:4},actions:{flexDirection:"row",gap:9,marginTop:8},
 primarySmall:{flex:1,backgroundColor:"#087f78",borderRadius:8,padding:11,alignItems:"center"},secondarySmall:{flex:1,borderColor:"#b9d8d5",borderWidth:1,borderRadius:8,padding:11,alignItems:"center"},
 secondaryWide:{borderColor:"#b9d8d5",borderWidth:1,borderRadius:8,padding:13,alignItems:"center",marginTop:16},footer:{color:"#627586",fontSize:11,lineHeight:17,marginTop:24},
 nav:{flexDirection:"row",gap:7,marginTop:12},tab:{flex:1,paddingVertical:10,borderRadius:9,backgroundColor:"#e8eeee",alignItems:"center"},tabActive:{backgroundColor:"#087f78"},tabText:{fontSize:12,fontWeight:"700",color:"#627586"},tabTextActive:{color:"white"},
 empty:{backgroundColor:"white",padding:18,borderRadius:10,color:"#627586",fontSize:13},fieldLabel:{color:"#354b5b",fontSize:12,fontWeight:"700",marginTop:8},
 input:{backgroundColor:"white",borderWidth:1,borderColor:"#dce5e9",borderRadius:9,padding:12,fontSize:14,color:"#172b3a"},helper:{color:"#627586",fontSize:12,lineHeight:18},
 skillGroup:{backgroundColor:"white",borderRadius:10,padding:12,gap:8},category:{color:"#087f78",fontSize:12,fontWeight:"800",textTransform:"uppercase"},
 skillRow:{flexDirection:"row",justifyContent:"space-between",alignItems:"center",paddingVertical:5},skillSelect:{flexDirection:"row",alignItems:"center",gap:9,flex:1},check:{width:20,height:20,borderRadius:5,borderWidth:1,borderColor:"#9fb3bb",alignItems:"center",justifyContent:"center"},checkSelected:{backgroundColor:"#087f78",borderColor:"#087f78"},checkText:{color:"white",fontWeight:"800",fontSize:13},skillName:{color:"#172b3a",fontSize:13,fontWeight:"600"},
 proficiency:{flexDirection:"row",gap:4},level:{fontSize:10,color:"#627586",padding:5,borderRadius:5,backgroundColor:"#edf2f3",fontWeight:"800"},levelActive:{color:"white",backgroundColor:"#087f78"},
 visibility:{flexDirection:"row",alignItems:"center",gap:12,backgroundColor:"white",borderRadius:10,padding:13,marginTop:10},
 dayRow:{flexDirection:"row",gap:5},day:{flex:1,paddingVertical:10,borderRadius:8,backgroundColor:"white",alignItems:"center"},dayActive:{backgroundColor:"#087f78"},dayText:{fontSize:11,fontWeight:"700",color:"#627586"},dayTextActive:{color:"white"}
});
