import { useEffect, useState, useRef } from 'react'
import { createRoot } from 'react-dom/client'
import { ArrowLeftRight, Building2, Check, ChevronDown, ChevronRight, CircleCheck, Clock3,
  FilePlus2, FolderOpen, Inbox, MailCheck, MessageSquareMore, Plus, RefreshCw, Search, X } from 'lucide-react'
import '@fontsource-variable/dm-sans'
import '@fontsource-variable/source-serif-4'
import { api, amount, date, initials, labels, message } from './api'
import type { Profile, Schema, Status, Item } from './api'
import Landscape from './Landscape'
import Wizard from './Wizard'
import CaseView from './CaseView'
import './styles.css'

function go(page = '') {
  window.location.hash = page
  window.scrollTo(0, 0)
}

function Header({session, change}:{session:Schema['Session'], change:(id:string)=>void}) {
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
    <span className="product">{officer ? 'Saksbehandling' : 'Søknadsportal'}</span>
    <span className="demo">Demo</span>
    <div className="spacer"/>
    <button className="role" onClick={()=>modal.current?.showModal()} aria-label={'Bytt profil, ' + active.name}>
      <span className="avatar">{initials(active.name)}</span>
      <span>{active.name}<small>{officer?'Saksbehandler':'Innbygger'}</small></span>
      <ChevronDown size={17}/>
    </button>
    <dialog ref={modal} className="profiles" aria-labelledby="choose">
      <div className="row"><h2 id="choose">Bytt demoprofil</h2>
        <button className="icon" aria-label="Lukk" onClick={()=>modal.current?.close()}><X/></button></div>
      <p>Bruk bare oppdiktede opplysninger. Profilen gjelder alle faner i samme nettleser.</p>
      {(['OFFICER','APPLICANT'] as const).map(role=><section key={role}>
        <h3>{role==='OFFICER'?'Saksbehandlere':'Innbyggere'}</h3>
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

function Overview({session,change}:{session:Schema['Session'],change:(id:string)=>void}) {
  const {active} = session
  const officer = active.role === 'OFFICER'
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
  const other = session.profiles.find(p=>p.municipality===active.municipality && p.role!==active.role)!
  return <>
    <section className="hero">
      <Landscape/>
      <div className="heroText">
        <div className="eyebrow"><Building2 size={18}/>{active.municipality} kommune</div>
        <h1>{officer?'Saksoversikt':'Mine søknader'}</h1>
        {officer ? <button className="link" onClick={()=>change(other.id)}><ArrowLeftRight size={16}/>Gå til søknadsportalen</button>
          : <button className="primary" onClick={()=>go('ny')}><Plus size={18}/>Ny søknad</button>}
      </div>
    </section>
    {officer && <div className="stats">
      {(Object.keys(labels) as Status[]).map(key=>{
        const Icon=icons[key]
        return <button key={key} className={'tile '+key} aria-pressed={key===status}
          onClick={()=>filter(status===key?'':key)}>
          <span className="statIcon"><Icon size={22}/></span>
          <span>{labels[key]}</span>
          <strong>{busy?'–':items.filter(i=>i.status===key).length}</strong>
        </button>
      })}
    </div>}
    <section className="tableCard panel">
      <div className="tools">
        <div className="row"><h2>{status?labels[status]:officer?'Alle saker':'Søknader om startlån'}</h2>
          <span className="total">{visible.length}</span>
          {status&&<button className="icon" aria-label="Fjern statusfilter" onClick={()=>filter('')}><X size={17}/></button>}
        </div>
        {officer&&<label className="field search"><Search size={18}/><input type="search" placeholder="Søk på navn eller saksnummer" aria-label="Søk på navn eller saksnummer" value={query} onChange={e=>setQuery(e.target.value)}/></label>}
        <label className="field sort"><select aria-label="Sorter saker" value={sort} onChange={e=>setSort(e.target.value)}>
          <option value="new">Nyeste først</option><option value="old">Eldste først</option><option value="amount">Høyeste beløp</option>
        </select><ChevronDown size={16}/></label>
        <button className="icon reload" title="Oppdater listen" aria-label="Oppdater listen" disabled={busy} onClick={()=>refresh(v=>v+1)}><RefreshCw size={17}/></button>
      </div>
      {error?<p className="error" role="alert">{error}</p>:visible.length>0?
        <table><thead><tr><th>{officer?'Søker':'Kommune'}</th><th>Saksnummer</th><th>Mottatt</th><th>Omsøkt beløp</th><th>Status</th><th aria-label="Åpne"/></tr></thead>
          <tbody>{visible.map((item,i)=><tr key={item.id} onClick={()=>go(item.id)}>
            <td><a href={'#'+item.id}>{officer?<><span className={'avatar tone'+(i%5)}>{initials(item.applicantName)}</span>{item.applicantName}</>:item.municipality}</a></td>
            <td>{item.id}</td><td>{date(item.submittedAt)}</td><td>{amount(item.requested)}</td>
            <td><span className={'badge '+item.status}>{!officer&&item.status==='AWAITING_REPLY'?'Svar ønskes':labels[item.status]}</span></td>
            <td><ChevronRight size={18}/></td>
          </tr>)}</tbody>
        </table>: <div className="empty">{busy?'Henter oversikt …':officer?'Ingen saker matcher søket.':'Ingen søknader ennå.'}</div>}
    </section>
    {!officer&&<button className="link switchBack" onClick={()=>change(other.id)}>
      <ArrowLeftRight size={16}/>Gå til saksbehandling i {active.municipality}</button>}
  </>
}

function Receipt({id}:{id:string}) {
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
    <h1>{registered?'Søknaden er registrert':'Søknaden er sendt'}</h1>
    <p>{registered?'Kommunen har registrert saken. Du kan følge med og svare på spørsmål i portalen.':
      'Søknaden ligger i kø hos mottaket. Du trenger ikke sende den på nytt.'}</p>
    <strong>{id}</strong>
    {registered?<button className="primary" onClick={()=>go(id)}><MessageSquareMore size={18}/>Se saken</button>:
      <button className="secondary" disabled={waiting} onClick={()=>recheck(n=>n+1)}>{waiting?'Sjekker status …':'Sjekk status'}</button>}
    <a href="#">Til oversikten</a>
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
  useEffect(()=>{
    document.title=(page==='ny'?'Ny søknad':page.startsWith('SL-')?page:
      session?.active.role==='APPLICANT'?'Søknadsportal':'Saksoversikt')+' · Startlån'
  },[session,page])
  async function change(id:string){
    try {
      const s = await api.switchTo(id)
      setSession(s)
      go()
    } catch(err){setError(message(err))}
  }
  if(error)return <div role="alert" className="empty">{error} <button className="secondary" onClick={()=>location.reload()}>Prøv igjen</button></div>
  if(!session)return <p className="empty">Henter profil …</p>
  const active:Profile=session.active
  return <>
    <Header session={session} change={change}/>
    <main className="wrap" key={active.id}>
      {page==='ny' && active.role==='APPLICANT'?
        <Wizard profile={active} onCancel={()=>go()} onSubmit={async(form,files)=>{
          const accepted=await api.submit(active,form,files)
          go('sendt/'+accepted.id)
        }}/>:
        /^sendt\/SL-\d+-\d+$/.test(page) && active.role==='APPLICANT'?<Receipt key={page} id={page.split('/')[1]}/>:
        /^SL-\d+-\d+$/.test(page)?<CaseView id={page} key={page} profile={active} change={change} profiles={session.profiles}/>:
        <Overview session={session} change={change}/>}
    </main>
    <footer className="wrap">Startlån · Lokalt øvingsmiljø for Husbanken-caset. Bruk bare fiktive opplysninger.</footer>
  </>
}

createRoot(document.getElementById('root')!).render(<App/>)
