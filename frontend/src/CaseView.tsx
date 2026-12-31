import {useEffect, useState} from 'react'
import {ArrowLeft, ArrowLeftRight, Check, FileText, LockKeyhole, Mail, MessageSquare, Phone, Send, X} from 'lucide-react'
import {amount, api, date} from './api'
import type {Detail, Profile, Schema} from './api'
import {statusLabel, useText} from './language'

type Props = {id:string,profile:Profile,change:(id:string)=>void,profiles:Profile[]}
type EventType = Schema['NewEvent']['type']
type Draft = {type:Exclude<EventType,'REVIEW_STARTED'>,text:string}

function failure(err:unknown) {
  return err && typeof err==='object' && 'status' in err && typeof err.status==='number' ? err.status : 0
}

export default function CaseView({id,profile,change,profiles}:Props) {
  const t=useText()
  const locale=t('nb-NO','en-GB')
  const [item,setItem]=useState<Detail>()
  const [contact,setContact]=useState<Schema['Contact']|null>()
  const [draft,setDraft]=useState<Draft>()
  const [busy,setBusy]=useState(false)
  const [error,setError]=useState<number>()
  const [image,open]=useState('')
  const officer=profile.role==='OFFICER'
  function loadContact(){
    setContact(undefined)
    api.contact(id).then(setContact).catch(()=>setContact(null))
  }
  function load(){
    setBusy(true)
    setError(undefined)
    api.detail(id).then(setItem).catch(err=>{
      if(failure(err)===403||failure(err)===404)setItem(undefined)
      setError(failure(err))
    }).finally(()=>setBusy(false))
  }
  useEffect(()=>{
    load()
    if(officer)loadContact()
  },[id,officer,profile.id])
  const problem=error===undefined?null:
    error===400?t('Kontroller teksten og prøv igjen.','Check the message and try again.'):
    error===403?t('Kontroller at du bruker riktig profil.','Check that you are using the right profile.'):
    error===404?t('Fant ikke saken for denne profilen.','This case is unavailable for this profile.'):
    error===409?t('Saken har endret seg. Les siste versjon før du sender på nytt.',
      'This case has changed. Read the latest version before sending again.'):
    t('Kunne ikke fullføre. Kontroller saken før du prøver igjen.',
      'The request could not be completed. Check the case before trying again.')
  const back=<a className="link back" href="#"><ArrowLeft size={17}/>{officer?t('Saksoversikt','Cases'):t('Mine søknader','My applications')}</a>
  const alert=problem&&<div className="error" role="alert">{problem}{' '}
    <button className="link" disabled={busy} onClick={load}>{t('Hent siste versjon','Load latest version')}</button></div>
  if(!item)return <>{back}<div className="panel empty">{alert||t('Henter saken …','Loading case …')}</div></>
  const {applicantName,household:h,finances:f,status,journal,version}=item
  const ages=h.childAges.join(', ')
  const canAsk=status==='IN_REVIEW'||status==='REPLIED'
  const other=profiles.find(p=>p.municipality===item.municipality &&
    (officer?p.role==='APPLICANT'&&p.name===applicantName:p.role==='OFFICER'))

  // A refresh may change which actions are available. Keep the original audience with the text.
  const type=draft?.type??(officer?(canAsk?'QUESTION':'INTERNAL_NOTE'):'REPLY')
  const text=draft?.text??''
  const note=type==='INTERNAL_NOTE'
  const allowed=officer?(note||(type==='QUESTION'&&canAsk)):(type==='REPLY'&&status==='AWAITING_REPLY')
  const canSend=allowed&&!!text.trim()&&!busy&&error!==409
  const activities={
    SUBMITTED:t('Mottatt','Received'),REVIEW_STARTED:t('Behandling','Review started'),
    INTERNAL_NOTE:t('Internt notat','Internal note'),QUESTION:t('Spørsmål til søker','Question for applicant'),
    REPLY:t('Svar fra søker','Applicant’s reply')
  }

  async function send(kind:EventType){
    if(busy||(kind!=='REVIEW_STARTED'&&(!canSend||kind!==type)))return
    setBusy(true)
    setError(undefined)
    try {
      const changed=await api.record(profile,id,{type:kind,text:kind==='REVIEW_STARTED'?'':text.trim(),version})
      setItem(changed)
      if(kind!=='REVIEW_STARTED')setDraft(undefined)
    }catch(e){setError(failure(e))}
    finally{setBusy(false)}
  }

  return <>
    {back}
    <div className="caseTitle">
      <div><div className="eyebrow">{item.municipality} {t('kommune','municipality')} · {id}</div>
        <h1>{officer?applicantName:t('Søknad om startlån','Start loan application')}</h1></div>
      <span className={'badge '+status}>{statusLabel(status,t)}</span>
      {other&&<button className="secondary" disabled={busy} onClick={()=>change(other.id)}><ArrowLeftRight size={16}/>
        {officer?t('Åpne portalen som ','Open the portal as ')+applicantName:t('Bytt til saksbehandler','Switch to caseworker')}</button>}
    </div>
    <div className="columns">
      <section className="panel facts">
        <h2>{t('Søknaden','Application')}</h2>
        <div className="loan"><span>{t('Omsøkt beløp','Amount requested')}</span><strong>{amount(f.requested,locale)}</strong></div>
        {officer&&<><h3>{t('Kontaktinformasjon','Contact details')}</h3>
          {contact?<div className="contact"><span><Phone size={16}/>{contact.telefon}</span><span><Mail size={16}/>{contact.epost}</span></div>:
          contact===null?<p>{t('Kontaktinformasjon er utilgjengelig.','Contact details are unavailable.')} <button className="link" onClick={loadContact}>{t('Prøv igjen','Try again')}</button></p>:t('Henter …','Loading …')}</>}
        <h3>{t('Husstand','Household')}</h3>
        <dl>
          <dt>{t('Voksne','Adults')}</dt><dd>{h.adults}</dd>
          <dt>{t('Barn','Children')}</dt><dd>{h.children}{ages&&t(' ('+ages+' år)',' (aged '+ages+')')}</dd>
          <dt>{t('Bosituasjon','Housing situation')}</dt><dd>{h.housing}</dd>
          {h.address&&<><dt>{t('Adresse','Address')}</dt><dd>{h.address}</dd></>}
        </dl>
        <h3>{t('Økonomi','Finances')}</h3>
        <dl><dt>{t('Nettoinntekt per måned','Monthly net income')}</dt><dd>{amount(f.income,locale)}</dd>
          <dt>{t('Utgifter per måned','Monthly expenses')}</dt><dd>{amount(f.expenses,locale)}</dd>
          <dt>{t('Samlet gjeld','Total debt')}</dt><dd>{amount(f.debt,locale)}</dd>
          <dt>{t('Oppsparte midler','Savings')}</dt><dd>{amount(f.savings,locale)}</dd></dl>
        <h3>{t('Begrunnelse','Reason for applying')}</h3><p>{item.motivation}</p>
        {item.extraInformation&&<><h3>{t('Tilleggsopplysninger','Additional information')}</h3><p>{item.extraInformation}</p></>}
        {item.pictures.length>0&&<><h3>{t('Vedlegg','Attachments')}</h3><div className="pictures">{item.pictures.map(p=>{
          const src='/api/cases/'+id+'/pictures/'+p.index
          return <button key={p.index} onClick={()=>open(src)}><img src={src} alt={t('Vis bilde ','View image ')+(p.index+1)}/></button>
        })}</div></>}
      </section>
      <section className="panel history">
        <h2>{officer?t('Journal og dialog','Case log and messages'):t('Meldinger og historikk','Messages and history')}</h2>
        {officer&&status==='RECEIVED'&&<button className="primary" disabled={busy||error===409} onClick={()=>send('REVIEW_STARTED')}>
          <Check size={18}/>{t('Start behandling','Start review')}</button>}
        {officer&&status==='AWAITING_REPLY'&&<p>{t('Søker har fått et spørsmål. Du kan skrive interne notater mens du venter.',
          'The applicant has been sent a question. You can add internal notes while you wait.')}</p>}
        {alert}
        {(allowed||draft)&&<form className="editor" onSubmit={e=>{e.preventDefault();void send(type)}}>
          {officer&&canAsk&&<div className="tabs">
            <button type="button" aria-pressed={!note} disabled={busy||!!text} onClick={()=>setDraft({type:'QUESTION',text:''})}>{t('Spør søker','Ask applicant')}</button>
            <button type="button" aria-pressed={note} disabled={busy||!!text} onClick={()=>setDraft({type:'INTERNAL_NOTE',text:''})}>{t('Internt notat','Internal note')}</button>
          </div>}
          <label>{note?t('Kun synlig for saksbehandlere i kommunen','Visible only to caseworkers in the municipality'):
            officer?t('Melding til ','Message to ')+applicantName:t('Ditt svar til kommunen','Your reply to the municipality')}
            <textarea maxLength={2000} required disabled={busy} readOnly={!allowed}
              placeholder={note?t('Skriv et internt notat …','Write an internal note …'):t('Skriv en melding …','Write a message …')}
              value={text} onChange={e=>setDraft({type,text:e.target.value})}/>
          </label>
          {text&&canAsk&&officer&&<small>{t('Tøm teksten før du bytter mottaker.','Clear your text before changing the recipient.')}</small>}
          {allowed?<button className="primary" disabled={!canSend}>{note?<LockKeyhole size={16}/>:<Send size={16}/>}
            {note?t('Lagre notat','Save note'):officer?t('Send spørsmål','Send question'):t('Send svar','Send reply')}</button>:
            <div role="status">{t('Saken har endret seg. Meldingen kan ikke sendes.','The case has changed. This message cannot be sent.')}{' '}
              <button type="button" className="link" onClick={()=>setDraft(undefined)}>{t('Forkast utkast','Discard draft')}</button></div>}
        </form>}
        <ol className="timeline">{[...journal].reverse().map((entry,i)=>{
          const Icon=entry.type==='INTERNAL_NOTE'?LockKeyhole:entry.type==='QUESTION'||entry.type==='REPLY'?MessageSquare:FileText
          const body=entry.type==='SUBMITTED'?t(entry.text,'Application received.'):
            entry.type==='REVIEW_STARTED'?t(entry.text,'Case review started.'):entry.text
          return <li key={journal.length-i} className={entry.type}>
            <span><Icon size={17}/></span><div>
              <strong>{activities[entry.type]}</strong>
              <small>{entry.author} · {date(entry.at,true,locale)}</small>
              <p>{body}</p>
            </div>
          </li>
        })}</ol>
      </section>
    </div>
    {image&&<dialog className="lightbox" ref={el=>{if(el&&!el.open)el.showModal()}} onClose={()=>open('')}>
      <button className="icon" onClick={()=>open('')} aria-label={t('Lukk bilde','Close image')}><X/></button>
      <img src={image} alt={t('Vedlegg til søknaden','Application attachment')}/>
    </dialog>}
  </>
}
