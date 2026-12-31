import { useEffect, useState } from 'react'
import { ArrowLeft, ArrowLeftRight, ArrowRight, Building2, ChevronRight, FilePenLine, LogIn, Plus, Trash2 } from 'lucide-react'
import { api, amount, date, initials } from './api'
import type {Profile, Schema, Item} from './api'
import {statusLabel, useText} from './language'
import Landscape from './Landscape'
import Wizard from './Wizard'

export function Login({profiles,choose}:{profiles:Profile[],choose:(id:string)=>void}) {
  const t=useText()
  const [town,setTown]=useState('Trondheim')
  return <div className="login">
    <section className="hero">
      <Landscape/>
      <div className="heroText">
        <div className="eyebrow"><LogIn size={18}/>{t('Simulert innlogging','Demo sign-in')}</div>
        <h1>{t('Søk om startlån','Apply for a start loan')}</h1>
        <p>{t('Velg en testbruker. Bruk kun fiktive data.','Choose a demo user. Only use fictional data.')}</p>
      </div>
    </section>
    <div className="towns">
      {profiles.filter(p=>p.role==='OFFICER').map(p=>
        <button key={p.id} aria-pressed={p.municipality===town} onClick={()=>setTown(p.municipality)}>
          <Building2 size={17}/>{p.municipality}
        </button>)}
    </div>
    <div className="residents">
      {profiles.filter(p=>p.role==='APPLICANT' && p.municipality===town).map(p=>
        <button key={p.id} className="panel person" onClick={()=>choose(p.id)}>
          <span className="avatar">{initials(p.name)}</span>
          <span>{t('Logg inn som','Sign in as')} {p.name}
            <small>{t('Fiktivt fødselsnr.','Demo ID')} {p.fodselsnummer}</small>
          </span>
          <ChevronRight size={18}/>
        </button>)}
    </div>
    <a href="#" className="link switchBack"><ArrowLeft size={16}/>{t('Tilbake','Back')}</a>
  </div>
}

export function Portal({active,officer,change,edit}:{
  active:Profile,officer:Profile,change:(id:string)=>void,edit:boolean
}) {
  const t=useText()
  const locale=t('nb-NO','en-GB')
  const [draft,setDraft]=useState<Schema['Draft']>()
  const [items,setItems]=useState<Item[]>([])
  const [error,setError]=useState(false)
  const [retry,refresh]=useState(0)
  useEffect(()=>{
    let live=true
    setError(false)
    Promise.all([api.draft(active.id),api.list()]).then(([form,rows])=>{
      if(live){setDraft(form);setItems(rows)}
    }).catch(()=>{if(live)setError(true)})
    return ()=>{live=false}
  },[active.id,retry])
  if(error)return <div className="empty" role="alert">
    <p>{t('Kunne ikke hente utkastet. Kontroller aktiv profil.','Could not load your draft. Check your active profile.')}</p>
    <button className="secondary" onClick={()=>refresh(v=>v+1)}>{t('Prøv igjen','Try again')}</button>
  </div>
  if(!draft)return <p className="empty">{t('Henter søknader …','Loading applications …')}</p>
  if(edit)return <Wizard profile={active} initialDraft={draft} onSave={d=>api.saveDraft(active.id,d)}
    onCancel={()=>{location.hash='';window.scrollTo(0,0)}} onSubmit={async(form,files,version)=>{
      const result=await api.submit(active,form,files,version)
      location.hash='sendt/'+result.id
    }}/>
  const discard=async()=>{
    if(!window.confirm(t('Slette det lagrede utkastet med alle vedlegg?','Delete the saved draft and all its attachments?')))return
    try{
      await api.discard(active.id,draft.version)
      refresh(v=>v+1)
    }catch{setError(true)}
  }
  return <>
    <section className="hero">
      <Landscape/>
      <div className="heroText">
        <div className="eyebrow"><Building2 size={18}/>{active.municipality} {t('kommune','municipality')}</div>
        <h1>{t('Mine søknader','My applications')}</h1>
        <a className="primary" href="#ny">{draft.version ? <><FilePenLine size={17}/>{t('Fortsett utkast','Continue draft')}</>:
          <><Plus size={18}/>{t('Ny søknad','New application')}</>}</a>
      </div>
    </section>
    {draft.version>0&&<div className="draft panel row">
      <div><h3>{t('Lagret utkast','Saved draft')} · {t('Steg','Step')} {draft.step+1} {t('av','of')} 4</h3>
        {draft.updatedAt&&<small>{date(draft.updatedAt,true,locale)}</small>}</div>
      <button className="secondary" onClick={discard}><Trash2 size={15}/>{t('Slett utkast','Delete draft')}</button>
    </div>}
    <section className="panel tableCard">
      <div className="tools"><h2>{t('Innsendte søknader','Submitted applications')}</h2><span className="total">{items.length}</span></div>
      {items.map(i=><a className="myCase" key={i.id} href={'#'+i.id}>
        <div><strong>{i.id}</strong><small>{date(i.submittedAt,false,locale)}</small></div>
        <span>{amount(i.requested,locale)}</span><span className={'badge '+i.status}>{statusLabel(i.status,t)}</span>
        <ChevronRight size={18}/>
      </a>)}
      {!items.length&&<p className="empty">{t('Ingen innsendte søknader ennå.','No applications submitted yet.')}</p>}
    </section>
    <button className="link switchBack" onClick={()=>change(officer.id)}>
      <ArrowLeftRight size={16}/>{t('Gå til saksbehandling i','Open the case desk in')} {officer.municipality}
    </button>
    <a href="#portal" className="link switchBack">{t('Bytt innbygger','Switch resident')}<ArrowRight size={16}/></a>
  </>
}
