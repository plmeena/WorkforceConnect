import { useEffect, useState } from "react";
import { ActivityIndicator, Pressable, SafeAreaView, ScrollView, StyleSheet, Text, View } from "react-native";
import * as AuthSession from "expo-auth-session";
import * as SecureStore from "expo-secure-store";
import { api } from "../src/lib/api";

type Offer = { offerId:string; roleTitle:string; startsAt:string; endsAt:string; timezone:string; hourlyPayAmount:number; currencyCode:string; locationName:string; employerName:string; status:string };
const issuer = process.env.EXPO_PUBLIC_OIDC_ISSUER ?? "";
const clientId = process.env.EXPO_PUBLIC_OIDC_CLIENT_ID ?? "";
const redirectUri = AuthSession.makeRedirectUri({ scheme:"workforceconnect" });

export default function WorkerHome() {
  const discovery = AuthSession.useAutoDiscovery(issuer || "https://invalid.example.test");
  const [request,response,promptAsync] = AuthSession.useAuthRequest({
    clientId, redirectUri, responseType:AuthSession.ResponseType.Code,
    scopes:["openid","profile","email"], usePKCE:true
  }, discovery);
  const [signedIn,setSignedIn] = useState(false);
  const [offers,setOffers] = useState<Offer[]>([]);
  const [message,setMessage] = useState("Sign in to view your shift offers.");
  const [busy,setBusy] = useState(false);

  async function refreshOffers() {
    setBusy(true);
    try { const data=await api<Offer[]>("/api/v1/workers/me/offers"); setOffers(data); setMessage(data.length ? "Your latest shift offers." : "No shift offers yet."); }
    catch(error) { setMessage(error instanceof Error ? error.message : "Unable to load offers."); }
    finally { setBusy(false); }
  }

  useEffect(() => {
    if(response?.type!=="success" || !response.params.code || !discovery || !request?.codeVerifier) return;
    let active=true;
    (async()=>{
      try {
        const tokens=await AuthSession.exchangeCodeAsync({clientId,code:response.params.code,redirectUri,extraParams:{code_verifier:request.codeVerifier!}},discovery);
        if(!tokens.accessToken) throw new Error("The identity provider did not return an access token.");
        await SecureStore.setItemAsync("wc_access_token",tokens.accessToken);
        if(active){setSignedIn(true);setMessage("Signed in securely.");}
      } catch(error) { if(active)setMessage(error instanceof Error?error.message:"Sign-in failed."); }
    })();
    return ()=>{active=false;};
  },[response,discovery,request]);

  useEffect(()=>{
    SecureStore.getItemAsync("wc_access_token").then(token=>{if(token){setSignedIn(true);void refreshOffers();}});
  },[]);

  async function respond(offerId:string,accept:boolean) {
    setBusy(true);
    try {
      await api(`/api/v1/workers/me/offers/${offerId}/${accept?"accept":"decline"}`,{method:"POST",body:JSON.stringify({})});
      setMessage(accept?"Shift accepted.":"Shift declined.");
      await refreshOffers();
    } catch(error) { setMessage(error instanceof Error?error.message:"Unable to respond to this offer."); }
    finally { setBusy(false); }
  }
  async function signOut(){await SecureStore.deleteItemAsync("wc_access_token");setSignedIn(false);setOffers([]);setMessage("You have signed out.");}

  return <SafeAreaView style={styles.safe}><ScrollView contentContainerStyle={styles.container}>
    <View style={styles.brandRow}><View style={styles.mark}><Text style={styles.markText}>W</Text></View><Text style={styles.brand}>Workforce<Text style={styles.brandAccent}>Connect</Text></Text></View>
    <Text style={styles.eyebrow}>WORKER APP</Text><Text style={styles.title}>Your work, on your schedule.</Text>
    <Text style={styles.subtitle}>Manage shift offers and stay connected to work opportunities.</Text>
    <View style={styles.status}><Text style={styles.statusText}>{message}</Text></View>
    {!signedIn ? <Pressable style={styles.primary} disabled={!issuer||!clientId||!request||!discovery||busy} onPress={()=>promptAsync()}><Text style={styles.primaryText}>Sign in securely</Text></Pressable> : <>
      <View style={styles.sectionRow}><Text style={styles.sectionTitle}>Your shift offers</Text><Pressable onPress={refreshOffers}><Text style={styles.link}>Refresh</Text></Pressable></View>
      {busy&&<ActivityIndicator color="#087f78"/>}
      {offers.map(offer=><View style={styles.offer} key={offer.offerId}>
        <Text style={styles.offerTitle}>{offer.roleTitle}</Text><Text style={styles.meta}>{offer.employerName} · {offer.locationName}</Text>
        <Text style={styles.meta}>{new Date(offer.startsAt).toLocaleString()} – {new Date(offer.endsAt).toLocaleTimeString()}</Text>
        <Text style={styles.pay}>{offer.currencyCode} {offer.hourlyPayAmount}/hr · {offer.status}</Text>
        {offer.status==="OFFERED"&&<View style={styles.actions}>
          <Pressable style={styles.primarySmall} disabled={busy} onPress={()=>respond(offer.offerId,true)}><Text style={styles.primaryText}>Accept</Text></Pressable>
          <Pressable style={styles.secondarySmall} disabled={busy} onPress={()=>respond(offer.offerId,false)}><Text style={styles.secondaryText}>Decline</Text></Pressable>
        </View>}
      </View>)}
      <Pressable style={styles.secondaryWide} onPress={signOut}><Text style={styles.secondaryText}>Sign out</Text></Pressable>
    </>}
    <Text style={styles.footer}>Your availability and profile remain under your control. Eligibility and shift assignment decisions are enforced by WorkforceConnect APIs.</Text>
  </ScrollView></SafeAreaView>;
}

const styles=StyleSheet.create({
 safe:{flex:1,backgroundColor:"#f3f7f7"},container:{padding:22,paddingTop:34,gap:14},
 brandRow:{flexDirection:"row",alignItems:"center",gap:10,marginBottom:26},mark:{width:36,height:36,borderRadius:10,backgroundColor:"#087f78",alignItems:"center",justifyContent:"center"},
 markText:{color:"white",fontWeight:"800",fontSize:18},brand:{color:"#172b3a",fontWeight:"800",fontSize:18},brandAccent:{color:"#087f78",fontWeight:"500"},
 eyebrow:{color:"#087f78",fontWeight:"800",letterSpacing:1.5,fontSize:11},title:{color:"#172b3a",fontSize:32,fontWeight:"800",lineHeight:38},
 subtitle:{color:"#627586",fontSize:15,lineHeight:22},status:{backgroundColor:"#e6f4f2",borderRadius:10,padding:13,marginTop:10},statusText:{color:"#06645f",fontSize:13},
 primary:{backgroundColor:"#087f78",padding:15,borderRadius:10,alignItems:"center",marginTop:8},primaryText:{color:"white",fontWeight:"800"},
 secondaryText:{color:"#06645f",fontWeight:"800"},sectionRow:{flexDirection:"row",justifyContent:"space-between",alignItems:"center",marginTop:18},
 sectionTitle:{fontSize:19,fontWeight:"800",color:"#172b3a"},link:{color:"#087f78",fontWeight:"700"},
 offer:{backgroundColor:"white",borderWidth:1,borderColor:"#dce5e9",borderRadius:12,padding:16,gap:7},offerTitle:{fontSize:16,color:"#172b3a",fontWeight:"800"},
 meta:{color:"#627586",fontSize:12},pay:{color:"#06645f",fontWeight:"700",fontSize:13,marginTop:4},actions:{flexDirection:"row",gap:9,marginTop:8},
 primarySmall:{flex:1,backgroundColor:"#087f78",borderRadius:8,padding:11,alignItems:"center"},secondarySmall:{flex:1,borderColor:"#b9d8d5",borderWidth:1,borderRadius:8,padding:11,alignItems:"center"},
 secondaryWide:{borderColor:"#b9d8d5",borderWidth:1,borderRadius:8,padding:13,alignItems:"center",marginTop:12},footer:{color:"#627586",fontSize:11,lineHeight:17,marginTop:26}
});
