import { useEffect, useState, useRef } from 'react'
import { createRoot } from 'react-dom/client'
import { ArrowLeftRight, Building2, Check, ChevronDown, ChevronRight, CircleCheck, Clock3,
  FilePlus2, FolderOpen, Inbox, MailCheck, MessageSquareMore, RefreshCw, Search, X } from 'lucide-react'
import '@fontsource-variable/dm-sans'
import '@fontsource-variable/source-serif-4'
import { api, amount, date, initials, labels, message } from './api'
import type { Profile, Schema, Status, Item } from './api'
import Landscape from './Landscape'
import {Portal,Login} from './Portal'
import {Language,useText} from './language'
import CaseView from './CaseView'
import './styles.css'

function go(page = '') {
  window.location.hash = page
  window.scrollTo(0, 0)
}

function Header({session, change, language, select, login}:{
  language:string|null, select:(value:string)=>void, login:boolean, session:Schema['Session'], change:(id:string)=>void}) {
  const t=useText()
  const modal = useRef<HTMLDialogElement>(null)
  const {active,profiles} = session
  const officer = active.role === 'OFFICER'
  return <header><div className="wrap top">
    <a className="brand" href="#">
      <svg viewBox="0 0 40 40" fill="none" stroke="currentColor" strokeWidth="3.8" strokeLinejoin="round">
        <path d="M3 17 20 3l17 14v18H24V22h-8v13H3z"/>
        <path stroke="#d69239" d="M12 16.5 20 10l8 6.5"/>
      </svg>Startlån
    </a>
    <span className="product">{language ? t('Søknadsportal','Application portal') : 'Saksbehandling'}</span>
    <span className="demo">Demo</span>
    <div className="spacer"/>
    {language && <select className="lang" aria-label="Språk / Language" value={language}
      onChange={e=>select(e.target.value)}>
      <option value="nb">Norsk</option><option value="en">English</option>
    </select>}
    {!login && <button className="role" onClick={()=>modal.current?.showModal()} aria-label={t('Bytt profil, ','Switch profile, ') + active.name}>
      <span className="avatar">{initials(active.name)}</span>
      <span>{active.name}<small>{officer?'Saksbehandler':t('Innbygger','Resident')}</small></span>
      <ChevronDown size={17}/>
    </button>}
    <dialog ref={modal} className="profiles" aria-labelledby="choose">
      <div className="row"><h2 id="choose">{t('Bytt demoprofil','Switch demo profile')}</h2>
        <button className="icon" aria-label={t('Lukk','Close')} onClick={()=>modal.current?.close()}><X/></button></div>
      <p>{t('Bruk bare oppdiktede opplysninger. Profilen gjelder alle faner i samme nettleser.','Use fictional data only. Your profile applies to all tabs in this browser.')}</p>
      {(['OFFICER','APPLICANT'] as const).map(role=><section key={role}>
        <h3>{role==='OFFICER'?t('Saksbehandlere','Case officers'):t('Innbyggere','Residents')}</h3>
        {profiles.filter(p=>p.role===role).map(p=><button className="person" key={p.id} onClick={()=>{
          modal.current?.close()
          if(p.id !== active.id) change(p.id)
        }}><span className="avatar">{initials(p.name)}</span>
          {p.name}<small>{p.municipality}</small>{active.id===p.id && <Check size={18}/>}</button>)}
      </section>)}
    </dialog>
  </div></header>
}

const icons = {RECEIVED:Inbox, IN_REVIEW:FolderOpen, AWAITING_REPLY:Clock3, REPLIED:MailCheck}

function Overview({active}:{active:Profile}) {
  const [items,setItems] = useState<Item[]>([])
  const [status,filter] = useState<Status|''>('')
  const [query,setQuery] = useState('')
  const [sort,setSort] = useState('new')
  const [error,setError] = useState('')
  const [busy,setBusy] = useState(true)
  const [version,refresh] = useState(0)
  useEffect(()=>{
    let live=true
    setBusy(true)
    api.list().then(rows=>{if(live){ setItems(rows);setError('') }})
      .catch(err=>{if(live)setError(message(err))}).finally(()=>{if(live)setBusy(false)})
    return ()=>{live=false}
  },[version])
  const visible = items.filter(i=>(!status || i.status===status) &&
    (i.id+' '+i.applicantName).toLowerCase().includes(query.trim().toLowerCase()))
  if(sort==='old')visible.reverse()
  if(sort==='amount')visible.sort((a,b)=>b.requested-a.requested)
  return <>
    <section className="hero">
      <Landscape/>
      <div className="heroText">
        <div className="eyebrow"><Building2 size={18}/>{active.municipality} kommune</div>
        <h1>Saksoversikt</h1>
        <button className="link" onClick={()=>go('portal')}><ArrowLeftRight size={16}/>Gå til søknadsportalen</button>
      </div>
    </section>
    <div className="stats">
      {(Object.keys(labels) as Status[]).map(key=>{
        const Icon=icons[key]
        return <button key={key} className={'tile '+key} aria-pressed={key===status}
          onClick={()=>filter(status===key?'':key)}>
          <span className="statIcon"><Icon size={22}/></span>
          <span>{labels[key]}</span>
          <strong>{busy?'–':items.filter(i=>i.status===key).length}</strong>
        </button>
      })}
    </div>
    <section className="tableCard panel">
      <div className="tools">
        <div className="row"><h2>{status?labels[status]:'Alle saker'}</h2>
          <span className="total">{visible.length}</span>
          {status&&<button className="icon" aria-label="Fjern statusfilter" onClick={()=>filter('')}><X size={17}/></button>}
        </div>
        <label className="field search"><Search size={18}/><input type="search" placeholder="Søk på navn eller saksnummer" aria-label="Søk på navn eller saksnummer" value={query} onChange={e=>setQuery(e.target.value)}/></label>
        <label className="field sort"><select aria-label="Sorter saker" value={sort} onChange={e=>setSort(e.target.value)}>
          <option value="new">Nyeste først</option><option value="old">Eldste først</option><option value="amount">Høyeste beløp</option>
        </select><ChevronDown size={16}/></label>
        <button className="icon reload" title="Oppdater listen" aria-label="Oppdater listen" disabled={busy} onClick={()=>refresh(v=>v+1)}><RefreshCw size={17}/></button>
      </div>
      {error?<p className="error" role="alert">{error}</p>:visible.length>0?
        <table><thead><tr><th>Søker</th><th>Saksnummer</th><th>Mottatt</th><th>Omsøkt beløp</th><th>Status</th><th aria-label="Åpne"/></tr></thead>
          <tbody>{visible.map((item,i)=><tr key={item.id} onClick={()=>go(item.id)}>
            <td><a href={'#'+item.id}><span className={'avatar tone'+(i%5)}>{initials(item.applicantName)}</span>{item.applicantName}</a></td>
            <td>{item.id}</td><td>{date(item.submittedAt)}</td><td>{amount(item.requested)}</td>
            <td><span className={'badge '+item.status}>{labels[item.status]}</span></td>
            <td><ChevronRight size={18}/></td>
          </tr>)}</tbody>
        </table>: <div className="empty">{busy?'Henter oversikt …':'Ingen saker matcher søket.'}</div>}
    </section>
  </>
}

function Receipt({id}:{id:string}) {
  const t=useText()
  const [registered,setRegistered]=useState(false)
  const [attempt,recheck]=useState(0)
  const [waiting,setWaiting]=useState(true)
  useEffect(()=>{
    let live=true, timer=0, count=0
    setWaiting(true)
    const poll=async()=>{
      try { await api.detail(id); if(live)setRegistered(true) }
      catch {
        if(!live)return
        if(++count<12)timer=window.setTimeout(poll,1000)
        else setWaiting(false)
      }
    }
    void poll()
    return ()=>{live=false;clearTimeout(timer)}
  },[id,attempt])
  return <section className="panel receipt" aria-live="polite">
    {registered?<CircleCheck size={48}/>:<FilePlus2 size={48}/>}
    <h1>{registered?t('Søknaden er registrert','Application registered'):t('Søknaden er sendt','Application sent')}</h1>
    <p>{registered?t('Kommunen har registrert saken. Du kan følge med og svare på spørsmål i portalen.','Your municipality has registered the case. You can track it and answer questions here.'):
      t('Søknaden ligger i kø hos mottaket. Du trenger ikke sende den på nytt.','Your application was queued for registration. You do not need to send it again.')}</p>
    <strong>{id}</strong>
    {registered?<button className="primary" onClick={()=>go(id)}><MessageSquareMore size={18}/>{t('Se saken','View case')}</button>:
      <button className="secondary" disabled={waiting} onClick={()=>recheck(n=>n+1)}>{waiting?t('Sjekker status …','Checking status …'):t('Sjekk status','Check status')}</button>}
    <a href="#">{t('Til oversikten','My applications')}</a>
  </section>
}

function App() {
  const [session,setSession]=useState<Schema['Session']>()
  const [error,setError]=useState('')
  const [page,setPage]=useState(location.hash.slice(1))
  useEffect(()=>{
    const update=()=>{setPage(location.hash.slice(1));window.scrollTo(0,0)}
    const sync=()=>api.session().then(s=>{setSession(s);setError('')}).catch(e=>setError(message(e)))
    void sync()
    window.addEventListener('hashchange',update)
    window.addEventListener('focus',sync)
    return ()=>{window.removeEventListener('hashchange',update);window.removeEventListener('focus',sync)}
  },[])
  const [language, setLanguage]=useState(()=>localStorage.getItem('startlaan-lang')==='en'?'en':'nb')
  const portal=page==='portal'||session?.active.role==='APPLICANT'
  const locale=portal?language:'nb'
  useEffect(()=>{
    document.documentElement.lang=locale
    document.title=(page.startsWith('SL-')?page:portal?
      (locale==='en'?'Application portal':'Søknadsportal'):'Saksoversikt')+' · Startlån'
  },[locale,page,portal])
  async function change(id:string, target=''){
    try {
      const profile=session?.profiles.find(p=>p.id===id)
      const s=profile?.fodselsnummer?await api.login(profile.fodselsnummer):await api.switchTo(id)
      setSession(s)
      go(target)
    } catch(err){setError(message(err))}
  }
  if(error)return <div role="alert" className="empty">{locale==='en'?'Could not load your profile.':error}
    <button className="secondary" onClick={()=>location.reload()}>{locale==='en'?'Try again':'Prøv igjen'}</button></div>
  if(!session)return <p className="empty">{locale==='en'?'Loading profile …':'Henter profil …'}</p>
  const {active,profiles}=session
  const officer=profiles.find(p=>p.role==='OFFICER' && p.municipality===active.municipality)!
  return <Language.Provider value={locale}>
    <Header session={session} change={change} login={page==='portal'} language={portal?language:null}
      select={value=>{localStorage.setItem('startlaan-lang',value);setLanguage(value)}}/>
    <main className="wrap" key={active.id}>
      {page==='portal'?<Login profiles={profiles} choose={change}/>:
        /^sendt\/SL-\d+-\d+$/.test(page) && portal?<Receipt key={page} id={page.split('/')[1]}/>:
        /^SL-\d+-\d+$/.test(page)?<CaseView id={page} key={page} profile={active} change={id=>change(id,page)} profiles={profiles}/>:
        portal?<Portal key={page==='ny'?'wizard':'portal'} active={active} officer={officer} change={change} edit={page==='ny'}/>:
        <Overview active={active}/>}
    </main>
    <footer className="wrap">Startlån · {locale==='en'?'Local demo. Use fictional data only.':'Lokalt øvingsmiljø. Bruk bare fiktive opplysninger.'}</footer>
  </Language.Provider>
}

createRoot(document.getElementById('root')!).render(<App/>)
