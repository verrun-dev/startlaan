import {useEffect, useState} from 'react'
import {ArrowLeft, ArrowLeftRight, Check, FileText, LockKeyhole, Mail, MessageSquare, Phone, Send, X} from 'lucide-react'
import {amount, api, date, labels, message} from './api'
import type {Detail, Profile, Schema} from './api'

type Props = {id:string,profile:Profile,change:(id:string)=>void,profiles:Profile[]}
type EventType = Schema['NewEvent']['type']
const activities = {
  SUBMITTED:'Mottatt',REVIEW_STARTED:'Behandling',INTERNAL_NOTE:'Internt notat',
  QUESTION:'Spørsmål til søker', REPLY:'Svar fra søker'
}

export default function CaseView({id,profile,change,profiles}:Props) {
  const [item,setItem]=useState<Detail>()
  const [contact,setContact]=useState<Schema['Contact']|null>()
  const [text,write]=useState('')
  const [note,chooseNote]=useState(false)
  const [busy,setBusy]=useState(false)
  const [error,setError]=useState('')
  const [image,open]=useState('')
  const officer=profile.role==='OFFICER'
  function load(){
    setError('')
    api.detail(id).then(setItem).catch(err=>setError(message(err)))
    if(officer)api.contact(id).then(setContact).catch(()=>setContact(null))
  }
  useEffect(load,[id,officer])
  const back=<a className="link back" href="#"><ArrowLeft size={17}/>{officer?'Saksoversikt':'Mine søknader'}</a>
  if(!item)return <>{back}<div className="panel empty">{error||'Henter saken …'}</div></>
  const {applicantName,household:h,finances:f,status,journal,version}=item
  const canAsk=status==='IN_REVIEW'||status==='REPLIED'
  const other=profiles.find(p=>p.municipality===item.municipality &&
    (officer?p.role==='APPLICANT'&&p.name===applicantName:p.role==='OFFICER'))
  const type:EventType=officer?(note||!canAsk?'INTERNAL_NOTE':'QUESTION'):'REPLY'
  async function send(kind:EventType){
    setBusy(true)
    setError('')
    try {
      const changed=await api.record(profile,id,{type:kind,text:kind==='REVIEW_STARTED'?'':text.trim(),version})
      setItem(changed)
      if(kind!=='REVIEW_STARTED'){write('');chooseNote(false)}
      else if(text)chooseNote(true)
    }catch(e){setError(message(e))}
    finally{setBusy(false)}
  }
  return <>
    {back}
    <div className="caseTitle">
      <div><div className="eyebrow">{item.municipality} kommune · {id}</div>
        <h1>{officer?applicantName:'Søknad om startlån'}</h1></div>
      <span className={'badge '+status}>{labels[status]}</span>
      {other&&<button className="secondary" onClick={()=>change(other.id)}><ArrowLeftRight size={16}/>
        {officer?'Åpne portalen som '+applicantName:'Bytt til saksbehandler'}</button>}
    </div>
    <div className="columns">
      <section className="panel facts">
        <h2>Søknaden</h2>
        <div className="loan"><span>Omsøkt beløp</span><strong>{amount(f.requested)}</strong></div>
        {officer&&<><h3>Kontaktinformasjon</h3>
          {contact?<div className="contact"><span><Phone size={16}/>{contact.telefon}</span><span><Mail size={16}/>{contact.epost}</span></div>:
          contact===null?<p>Kontaktinformasjon er utilgjengelig. <button className="link" onClick={load}>Prøv igjen</button></p>:'Henter …'}</>}
        <h3>Husstand</h3>
        <dl>
          <dt>Voksne</dt><dd>{h.adults}</dd>
          <dt>Barn</dt><dd>{h.children}{h.childAges.length?' ('+h.childAges.join(', ')+' år)':''}</dd>
          <dt>Bosituasjon</dt><dd>{h.housing}</dd>
          {h.address&&<><dt>Adresse</dt><dd>{h.address}</dd></>}
        </dl>
        <h3>Økonomi</h3>
        <dl><dt>Nettoinntekt per måned</dt><dd>{amount(f.income)}</dd>
          <dt>Utgifter per måned</dt><dd>{amount(f.expenses)}</dd>
          <dt>Samlet gjeld</dt><dd>{amount(f.debt)}</dd>
          <dt>Oppsparte midler</dt><dd>{amount(f.savings)}</dd></dl>
        <h3>Begrunnelse</h3><p>{item.motivation}</p>
        {item.extraInformation&&<><h3>Tilleggsopplysninger</h3><p>{item.extraInformation}</p></>}
        {item.pictures.length>0&&<><h3>Vedlegg</h3><div className="pictures">{item.pictures.map(p=>{
          const src='/api/cases/'+id+'/pictures/'+p.index
          return <button key={p.index} onClick={()=>open(src)}><img src={src} alt={'Vis bilde '+(p.index+1)}/></button>
        })}</div></>}
      </section>
      <section className="panel history">
        <h2>{officer?'Journal og dialog':'Meldinger og historikk'}</h2>
        {officer&&status==='RECEIVED'&&<button className="primary" disabled={busy} onClick={()=>send('REVIEW_STARTED')}>
          <Check size={18}/>Start behandling</button>}
        {officer&&status==='AWAITING_REPLY'&&<p>Søker har fått et spørsmål. Du kan skrive interne notater mens du venter.</p>}
        {error&&<div className="error" role="alert">{error} <button className="link" onClick={load}>Hent siste versjon</button></div>}
        {(officer||status==='AWAITING_REPLY')&&<form className="editor" onSubmit={e=>{e.preventDefault();void send(type)}}>
          {officer&&canAsk&&<div className="tabs">
            <button type="button" aria-pressed={!note} disabled={busy} onClick={()=>{if(!text)chooseNote(false)}}>Spør søker</button>
            <button type="button" aria-pressed={note} disabled={busy} onClick={()=>{if(!text)chooseNote(true)}}>Internt notat</button>
          </div>}
          <label>{type==='INTERNAL_NOTE'?'Kun synlig for saksbehandlere i kommunen':officer?'Melding til '+applicantName:'Ditt svar til kommunen'}
            <textarea maxLength={2000} required disabled={busy} placeholder={type==='INTERNAL_NOTE'?'Skriv et internt notat …':'Skriv en melding …'}
              value={text} onChange={e=>write(e.target.value)}/>
          </label>
          {text&&canAsk&&officer&&<small>Tøm teksten før du bytter mottaker.</small>}
          <button className="primary" disabled={!text.trim()||busy}>{type==='INTERNAL_NOTE'?<LockKeyhole size={16}/>:<Send size={16}/>}
            {type==='INTERNAL_NOTE'?'Lagre notat':officer?'Send spørsmål':'Send svar'}</button>
        </form>}
        <ol className="timeline">{[...journal].reverse().map((entry,i)=>{
          const Icon=entry.type==='INTERNAL_NOTE'?LockKeyhole:entry.type==='QUESTION'||entry.type==='REPLY'?MessageSquare:FileText
          return <li key={journal.length-i} className={entry.type}>
            <span><Icon size={17}/></span><div>
              <strong>{activities[entry.type]}</strong>
              <small>{entry.author} · {date(entry.at,true)}</small>
              <p>{entry.text}</p>
            </div>
          </li>
        })}</ol>
      </section>
    </div>
    {image&&<dialog className="lightbox" ref={el=>{if(el&&!el.open)el.showModal()}} onClose={()=>open('')}>
      <button className="icon" onClick={()=>open('')} aria-label="Lukk bilde"><X/></button>
      <img src={image} alt="Vedlegg til søknaden"/>
    </dialog>}
  </>
}
