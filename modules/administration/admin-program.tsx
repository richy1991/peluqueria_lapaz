"use client";

import {FormEvent,useState} from "react";
import type {ReactNode} from "react";
import {useRouter} from "next/navigation";
import {BadgeDollarSign,Gift,Landmark,Percent} from "lucide-react";
import {createClient} from "@/lib/supabase/client";
import {DashboardModal} from "@/components/dashboard-modal";
import { clearFormErrors, dispatchDashboardError, dispatchDashboardSuccess, reportFormError } from "@/lib/form-feedback";

type Row=Record<string,unknown>&{id?:string};
type Props={settings:Row|null;rewards:Row[];promotions:Row[];expenses:Row[];payouts:Row[];barbers:Row[];products:Row[];services:Row[]};

export function AdminProgram({settings,rewards,promotions,barbers,services}:Props){
 const router=useRouter();const[busy,setBusy]=useState(false);const[error,setError]=useState("");const[rewardType,setRewardType]=useState("percent_discount");
 function fail(message:string){setError(message);dispatchDashboardError(message);}
 function finish(success:string){setError("");dispatchDashboardSuccess(success);router.refresh();}
 async function rpc(name:string,args:Row,success:string,form?:HTMLFormElement,preferredField?:string){if(form)clearFormErrors(form);setBusy(true);setError("");try{const{error}=await createClient().rpc(name,args);if(error)return fail(reportFormError(form,error,preferredField));finish(success);}catch(reason){fail(reportFormError(form,reason,preferredField));}finally{setBusy(false);}}
 async function update(table:string,payload:Row,match:{column:string;value:unknown},success:string,form?:HTMLFormElement,preferredField?:string){if(form)clearFormErrors(form);setBusy(true);setError("");try{const{error}=await createClient().from(table).update(payload).eq(match.column,match.value);if(error)return fail(reportFormError(form,error,preferredField));finish(success);}catch(reason){fail(reportFormError(form,reason,preferredField));}finally{setBusy(false);}}
 async function loyalty(e:FormEvent<HTMLFormElement>){e.preventDefault();const form=e.currentTarget;const f=new FormData(form);await update("loyalty_settings",{service_points:Number(f.get("service_points")),referral_referrer_points:Number(f.get("referral_referrer_points")),points_expiry_months:Number(f.get("points_expiry_months")),updated_at:new Date().toISOString()},{column:"id",value:true},"Reglas de fidelización actualizadas.",form);}
 async function addReward(e:FormEvent<HTMLFormElement>){e.preventDefault();const form=e.currentTarget;clearFormErrors(form);const f=new FormData(form);setBusy(true);try{const{error}=await createClient().from("rewards").insert({name:String(f.get("name")),description:String(f.get("description")??""),points_cost:Number(f.get("points_cost")),reward_type:String(f.get("reward_type")),reward_value:Number(f.get("reward_value")),max_discount:Number(f.get("max_discount"))||null,service_id:String(f.get("service_id")??"")||null,starts_at:String(f.get("starts_at")||"")||null,ends_at:String(f.get("ends_at")||"")||null,usage_limit:Number(f.get("usage_limit"))||null,active:true});if(error)return fail(reportFormError(form,error,"name"));finish("Recompensa creada.");}catch(reason){fail(reportFormError(form,reason,"name"));}finally{setBusy(false);}}
 async function addPromotion(e:FormEvent<HTMLFormElement>){e.preventDefault();const form=e.currentTarget;clearFormErrors(form);const f=new FormData(form);setBusy(true);try{const{error}=await createClient().from("promotions").insert({name:String(f.get("name")),code:String(f.get("code")).trim().toUpperCase(),description:String(f.get("description")??""),discount_type:String(f.get("discount_type")),discount_value:Number(f.get("discount_value")),service_id:String(f.get("service_id")??"")||null,max_discount:null,starts_at:String(f.get("starts_at")||"")||null,ends_at:String(f.get("ends_at")||"")||null,usage_limit:null,active:true});if(error)return fail(reportFormError(form,error,"code"));finish("Promoción creada.");}catch(reason){fail(reportFormError(form,reason,"code"));}finally{setBusy(false);}}
 async function adjustPoints(e:FormEvent<HTMLFormElement>){e.preventDefault();const form=e.currentTarget;const f=new FormData(form);await rpc("admin_adjust_barber_loyalty",{target_email:String(f.get("email")),target_barber_id:String(f.get("barber_id")),point_delta:Number(f.get("points")),adjustment_reason:String(f.get("reason"))},"Saldo con el peluquero ajustado con trazabilidad.",form,"email");}
 async function rates(e:FormEvent<HTMLFormElement>){e.preventDefault();const form=e.currentTarget;const f=new FormData(form);await update("barber_profiles",{commission_percent:Number(f.get("percent"))},{column:"id",value:String(f.get("target_id"))},"Comisión de servicios actualizada.",form,"percent");}
 return <div className="admin-panel program-panel">
  <div className="admin-title"><Landmark/><div><p>CAJA Y FIDELIZACIÓN</p><h1>Programa comercial</h1></div></div>
  {error&&<p className="admin-error">{error}</p>}
  <div className="program-layout">
   <div className="program-column">
    <ProgramCard className="program-card-rules" icon={<Gift/>} title="Reglas de puntos" stat={`${String(settings?.service_points??10)} pts/servicio`}>
     <div className="program-rule-summary">
      <div><span>Por servicio</span><strong>{String(settings?.service_points??10)} puntos</strong></div>
      <div><span>Por referido</span><strong>{String(settings?.referral_referrer_points??10)} puntos</strong></div>
      <div><span>Vencimiento</span><strong>{String(settings?.points_expiry_months??12)} meses</strong></div>
     </div>
     <DashboardModal title="Configurar fidelización" description="Los puntos se generan por servicios y por referir nuevos usuarios. También puedes configurar su vencimiento." triggerLabel="Editar reglas" triggerIcon={<Gift/>} size="large">
      <form className="admin-form" onSubmit={loyalty}>
       <label>Puntos por servicio<input name="service_points" type="number" min="0" defaultValue={Number(settings?.service_points??10)}/></label>
       <label>Puntos por referir a un usuario nuevo<input name="referral_referrer_points" type="number" min="0" defaultValue={Number(settings?.referral_referrer_points??10)}/></label>
       <label>Vencimiento de puntos (meses)<input name="points_expiry_months" type="number" min="1" defaultValue={Number(settings?.points_expiry_months??12)}/></label>
       <button type="submit" className="button button-dark wide" disabled={busy}>Guardar reglas</button>
      </form>
     </DashboardModal>
    </ProgramCard>

    <ProgramCard className="program-card-promotions" icon={<Percent/>} title="Promociones manuales" stat={`${promotions.filter(p=>p.active).length} activas`}>
     <DashboardModal title="Nueva promoción" description="Configura el beneficio y su periodo de vigencia." triggerLabel="Crear promoción" triggerIcon={<Percent/>} size="large">
      <form className="admin-form" onSubmit={addPromotion}>
       <label>Nombre<input name="name" required/></label><label>Código<input name="code" required placeholder="LEGEND20"/></label>
       <label>Servicio aplicable<select name="service_id"><option value="">Todos los servicios</option>{services.map(service=><option key={String(service.id)} value={String(service.id)}>{String(service.name)} · Bs {String(service.price)}</option>)}</select></label>
       <label>Tipo<select name="discount_type"><option value="percent">Porcentaje</option><option value="fixed">Monto fijo</option></select></label>
       <label>Valor<input name="discount_value" type="number" min="0.5" step="0.5" required/></label><label>Inicio<input name="starts_at" type="datetime-local"/></label><label>Fin<input name="ends_at" type="datetime-local"/></label>
       <label className="wide">Descripción<input name="description"/></label><button type="submit" className="button button-dark wide" disabled={busy}>Crear promoción</button>
      </form>
     </DashboardModal>
     {promotions.length ? <div className="admin-list">{promotions.map(p=><article key={String(p.id)}><div><strong>{String(p.name)} · {String(p.code)}</strong><span>{p.services ? `${String((p.services as Row).name)} · ` : ""}{p.active?"activa":"inactiva"}{p.starts_at ? ` · desde ${new Date(String(p.starts_at)).toLocaleDateString("es-BO")}` : ""}{p.ends_at ? ` · hasta ${new Date(String(p.ends_at)).toLocaleDateString("es-BO")}` : ""}</span></div><button type="button" onClick={()=>update("promotions",{active:!p.active},{column:"id",value:p.id},"Promoción actualizada.")}>{p.active?"Desactivar":"Activar"}</button></article>)}</div> : <div className="program-empty"><strong>Sin promociones creadas</strong><span>Las promociones aparecerán aquí para que puedas revisar y cambiar su estado.</span></div>}
    </ProgramCard>

    <ProgramCard className="program-card-finance" icon={<BadgeDollarSign/>} title="Control financiero" stat="Auditable">
     <p className="program-card-help">Los ajustes de puntos y las comisiones se guardan en el registro del equipo.</p>
     <div className="dash-action-stack">
      <DashboardModal title="Ajustar puntos con peluquero" description="El saldo del cliente queda asociado al profesional elegido." triggerLabel="Ajustar puntos" variant="secondary">
       <form className="admin-form" onSubmit={adjustPoints}><label>Correo<input name="email" type="email" required/></label><label>Peluquero<select name="barber_id" required>{barbers.map(b=><option key={String(b.id)} value={String(b.id)}>{String(b.display_name)}</option>)}</select></label><label>Puntos (+ o -)<input name="points" type="number" required/></label><label>Motivo<input name="reason" required/></label><button type="submit" className="button button-dark wide" disabled={busy}>Registrar ajuste</button></form>
      </DashboardModal>
      <DashboardModal title="Comisión de servicios" triggerLabel="Editar comisión de servicios" variant="secondary">
       <form className="admin-form" onSubmit={rates}><label>Peluquero<select name="target_id">{barbers.map(b=><option key={String(b.id)} value={String(b.id)}>{String(b.display_name)}</option>)}</select></label><label>Porcentaje<input name="percent" type="number" min="0" max="100" step="0.5" defaultValue="50"/></label><button type="submit" className="button button-dark wide" disabled={busy}>Actualizar</button></form>
      </DashboardModal>
     </div>
    </ProgramCard>
   </div>

   <div className="program-column">
    <ProgramCard className="program-card-rewards" icon={<Gift/>} title="Recompensas" stat={`${rewards.filter(r=>r.active).length} activas`}>
     <DashboardModal title="Nueva recompensa" description="Caja solo mostrará esta recompensa cuando el saldo, peluquero y servicio sean compatibles." triggerLabel="Crear recompensa" triggerIcon={<Gift/>} size="large">
      <form className="admin-form" onSubmit={addReward}>
       <label>Nombre<input name="name" required/></label><label>Costo en puntos<input name="points_cost" type="number" min="1" required/></label>
       <label className="wide">Descripción<input name="description"/></label>
       <label>Tipo<select name="reward_type" value={rewardType} onChange={event=>setRewardType(event.target.value)}><option value="percent_discount">Descuento porcentual</option><option value="fixed_discount">Descuento fijo</option></select></label>
       <label>{rewardType==="percent_discount"?"Porcentaje":"Monto Bs"}<input name="reward_value" type="number" min="0.5" max={rewardType==="percent_discount"?100:undefined} step="0.5" required/></label>
       {rewardType==="percent_discount"&&<label>Tope máximo Bs<input name="max_discount" type="number" min="0.5" step="0.5" required/></label>}
       <label>Servicio elegible<select name="service_id"><option value="">Todos los servicios</option>{services.map(service=><option key={String(service.id)} value={String(service.id)}>{String(service.name)} · Bs {String(service.price)}</option>)}</select></label>
       <label>Límite total de usos<input name="usage_limit" type="number" min="1"/></label><label>Inicio<input name="starts_at" type="datetime-local"/></label><label>Fin<input name="ends_at" type="datetime-local"/></label>
       <button type="submit" className="button button-dark wide" disabled={busy}>Crear recompensa</button>
      </form>
     </DashboardModal>
     {rewards.length ? <div className="admin-list">{rewards.map(r=><article key={String(r.id)}><div><strong>{String(r.name)}</strong><span>{String(r.points_cost)} puntos · {String(r.usage_count??0)} usos · {r.active?"activa":"inactiva"}</span></div><button type="button" onClick={()=>update("rewards",{active:!r.active},{column:"id",value:r.id},"Recompensa actualizada.")}>{r.active?"Desactivar":"Activar"}</button></article>)}</div> : <div className="program-empty"><strong>Sin recompensas creadas</strong><span>Crea opciones que tus clientes puedan canjear con sus puntos.</span></div>}
    </ProgramCard>

    <ProgramCard className="program-card-incentive" icon={<BadgeDollarSign/>} title="Incentivo por productos" stat="Bs 5 por unidad">
     <div className="program-incentive-summary"><strong>Bs 5</strong><span>por cada unidad vendida</span></div>
     <p className="program-card-help">El incentivo se asigna al peluquero asociado a la venta, sin depender del precio del producto.</p>
    </ProgramCard>
   </div>
  </div>
 </div>;
}

function ProgramCard({icon,title,stat,children,className=""}:{icon:ReactNode;title:string;stat:string;children:ReactNode;className?:string}){return <section className={`program-card ${className}`}><header><div className="portal-title">{icon}<h2>{title}</h2></div><span>{stat}</span></header>{children}</section>}
