import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ArrowLeft, ArrowRight, Check, ImagePlus, Info, LoaderCircle, Pencil, Send, X } from 'lucide-react'
import type { components } from './generated/schema'
import './wizard.css'

type Schema = components['schemas']
type Props = {
  profile: Schema['Profile']
  onCancel: () => void
  onSubmit: (data: Schema['Application'], images: File[]) => Promise<void>
}

const steps = ['Husstand', 'Økonomi', 'Om søknaden', 'Oppsummering']
const amounts = {
  income: 'Nettoinntekt per måned',
  expenses: 'Utgifter per måned',
  debt: 'Samlet gjeld',
  savings: 'Oppsparte midler',
  requested: 'Hvor mye vil du låne?',
}
const amountKeys = Object.keys(amounts) as Array<keyof typeof amounts>
const initial = {
  address: '', housing: '', adults: '1', children: '0', ages: [] as string[],
  income: '', expenses: '', debt: '', savings: '', requested: '',
  motivation: '', extraInformation: '',
}
type Draft = typeof initial
type Errors = Record<string, string>

function example(): Draft {
  return {
    address: 'Eksempelveien 14', housing: 'Leier leilighet', adults: '1', children: '2', ages: ['6', '11'],
    income: '39000', expenses: '24500', debt: '120000', savings: '75000', requested: '2150000',
    motivation: 'Vi ønsker en fast bolig i nærheten av skolen etter flere korte leieforhold.',
    extraInformation: '',
  }
}

function number(value: string) {
  const digits = value.replace(/\s/g, '')
  return /^\d+$/.test(digits) ? Number(digits) : NaN
}

function ages(draft: Draft) {
  const count = number(draft.children)
  return Array.from({ length: count <= 30 ? count : 0 }, (_, i) => draft.ages[i] ?? '')
}

function validate(draft: Draft, step: number): Errors {
  const errors: Errors = {}
  if (step === 0) {
    if (!draft.housing.trim()) errors.housing = 'Beskriv hvordan du bor i dag.'
    const adults = number(draft.adults)
    const children = number(draft.children)
    if (!(adults >= 1 && adults <= 20)) errors.adults = 'Oppgi 1–20 voksne.'
    if (!(children >= 0 && children <= 30)) errors.children = 'Oppgi 0–30 barn.'
    const values = ages(draft)
    if (values.some(age => age.trim())) {
      values.forEach((age, i) => {
        if (!(number(age) <= 17)) errors['age-' + i] = 'Oppgi 0–17 år for hvert barn eller la alle aldersfeltene stå tomme.'
      })
    }
  }
  if (step === 1) {
    for (const key of amountKeys) {
      const amount = number(draft[key])
      const min = key === 'requested' ? 1 : 0
      if (!(amount >= min && amount <= 999999999)) {
        errors[key] = 'Oppgi et helt beløp fra ' + min + ' til 999 999 999 kr.'
      }
    }
  }
  if (step === 2 && !draft.motivation.trim()) errors.motivation = 'Fortell kort hvorfor du søker startlån.'
  return errors
}

function application(draft: Draft): Schema['Application'] {
  return {
    household: {
      address: draft.address.trim(), housing: draft.housing.trim(),
      adults: number(draft.adults), children: number(draft.children),
      childAges: ages(draft).filter(age => age.trim()).map(number),
    },
    finances: {
      income: number(draft.income), expenses: number(draft.expenses), debt: number(draft.debt),
      savings: number(draft.savings), requested: number(draft.requested),
    },
    motivation: draft.motivation.trim(),
    extraInformation: draft.extraInformation.trim(),
  }
}

function Preview({ file, remove }: { file: File; remove?: () => void }) {
  const [url, setUrl] = useState('')
  useEffect(() => {
    const src = URL.createObjectURL(file)
    setUrl(src)
    return () => URL.revokeObjectURL(src)
  }, [file])
  return <li>
    {url && <img src={url} alt="" />}
    <span>{file.name}</span>
    {remove && <button type="button" aria-label={'Fjern ' + file.name} onClick={remove}><X size={18} /></button>}
  </li>
}

export default function Wizard({ profile, onCancel, onSubmit }: Props) {
  const [draft, setDraft] = useState(initial)
  const [step, setStep] = useState(0)
  const [checked, setChecked] = useState(false)
  const [photos, setPhotos] = useState<File[]>([])
  const [photoError, setPhotoError] = useState('')
  const [error, setError] = useState('')
  const [uncertain, setUncertain] = useState(false)
  const [busy, setBusy] = useState(false)
  const sending = useRef(false)
  const heading = useRef<HTMLHeadingElement>(null)
  const form = useRef<HTMLFormElement>(null)
  const errors = checked ? validate(draft, step) : {}
  const last = step === steps.length - 1

  function go(next: number) {
    setError('')
    setChecked(false)
    setStep(next)
    requestAnimationFrame(() => {
      heading.current?.focus({ preventScroll: true })
      form.current?.scrollIntoView({ block: 'start' })
    })
  }

  function addPhotos(files: File[]) {
    if (photos.length + files.length > 3) return setPhotoError('Velg høyst tre bilder til sammen.')
    if (files.some(f => !['image/jpeg', 'image/png'].includes(f.type))) return setPhotoError('Velg PNG eller JPEG.')
    if (files.some(f => !f.size || f.size > 1048576)) return setPhotoError('Velg bilder som ikke er tomme og er på høyst 1 MiB hver.')
    setPhotoError('')
    setPhotos([...photos, ...files])
  }

  async function proceed(event: FormEvent) {
    event.preventDefault()
    if (sending.current || uncertain) return
    setChecked(true)
    const first = Object.keys(validate(draft, step))[0]
    if (first) {
      form.current?.querySelector<HTMLElement>('#sl-' + first)?.focus()
      return
    }
    if (step === 2 && photoError) {
      form.current?.querySelector<HTMLElement>('#sl-images')?.focus()
      return
    }
    if (!last) return go(step + 1)
    sending.current = true
    setBusy(true)
    setError('')
    try {
      await onSubmit(application(draft), photos)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Innsendingen kunne ikke bekreftes.')
      setUncertain(e instanceof TypeError || !(e instanceof Error) || ('uncertain' in e && e.uncertain === true))
      sending.current = false
      setBusy(false)
    }
  }

  function field(key: Exclude<keyof Draft, 'ages'>, title: string, options: {
    numeric?: boolean; max?: number; placeholder?: string; large?: boolean; optional?: boolean
  } = {}) {
    const props = {
      id: 'sl-' + key,
      name: key,
      value: draft[key],
      maxLength: options.max,
      placeholder: options.placeholder,
      required: !options.optional,
      'aria-invalid': Boolean(errors[key]),
      'aria-describedby': errors[key] ? 'error-' + key : undefined,
    }
    const update = (value: string) => setDraft({ ...draft, [key]: value })
    return <div className="w-field" key={key}>
      <label htmlFor={props.id}>{title}{options.optional && <small> (valgfritt)</small>}</label>
      {options.large ? <>
        <textarea {...props} rows={4} onChange={e => update(e.target.value)} />
        <small className="w-counter">{draft[key].length} / {options.max}</small>
      </> : <div className="w-input">
        <input {...props} inputMode={options.numeric ? 'numeric' : 'text'} onChange={e => update(e.target.value)} />
        {key in amounts && <span>kr</span>}
      </div>}
      {errors[key] && <span className="w-error" id={'error-' + key}>{errors[key]}</span>}
    </div>
  }

  const previews = photos.length > 0 && <ul className="w-previews">
    {photos.map((file, i) => <Preview file={file} key={i} remove={last ? undefined : () => {
      setPhotos(photos.filter((_, j) => j !== i))
      setPhotoError('')
    }} />)}
  </ul>

  function edit(index: number) {
    return <div className="w-row">
      <h3>{steps[index]}</h3>
      {!uncertain && <button type="button" disabled={busy} className="w-link" onClick={() => go(index)}
        aria-label={'Endre ' + steps[index].toLowerCase()}><Pencil size={14} /> Endre</button>}
    </div>
  }

  return <form className="wizard" ref={form} onSubmit={proceed} noValidate autoComplete="off">
    <div className="w-row">
      <div>
        <h1>Søknad om startlån</h1>
        <p>{profile.name} · {profile.municipality}</p>
      </div>
      {!uncertain && <button type="button" className="w-link" disabled={busy} onClick={onCancel}>Avbryt</button>}
    </div>
    <ol className="w-steps" aria-label="Fremdrift">
      {steps.map((title, index) => <li key={title} aria-current={step === index ? 'step' : undefined}
        className={index <= step ? 'w-active' : ''}>
        <b>{index < step ? <Check size={16} aria-label="Fullført" /> : index + 1}</b>
        <span>{title}</span>
      </li>)}
    </ol>
    <div className="w-card">
      <h2 ref={heading} tabIndex={-1}>{steps[step]}</h2>
      {step === 0 && <>
        <div className="w-notice"><Info size={18} /> Bruk bare oppdiktede opplysninger og bilder i øvingsmiljøet.
          {draft === initial && <button className="w-link" type="button" onClick={() => setDraft(example())}>Fyll inn eksempel</button>}
        </div>
        {field('address', 'Nåværende adresse', { max: 200, optional: true })}
        {field('housing', 'Hvordan bor du i dag?', { max: 100, placeholder: 'For eksempel i leid leilighet' })}
        <div className="w-grid">
          {field('adults', 'Antall voksne', { numeric: true })}
          {field('children', 'Antall barn under 18 år', { numeric: true })}
        </div>
        {ages(draft).length > 0 && <fieldset>
          <legend>Barnas alder <small>(valgfritt)</small></legend>
          <div className="w-ages">{ages(draft).map((age, i) => {
            const key = 'age-' + i
            return <div key={i} className="w-field">
              <label htmlFor={'sl-' + key}>Barn {i + 1}</label>
              <div className="w-input">
                <input id={'sl-' + key} inputMode="numeric" value={age} aria-invalid={Boolean(errors[key])}
                  aria-describedby={errors[key] ? 'w-age-error' : undefined} onChange={e => {
                    const updated = [...draft.ages]
                    updated[i] = e.target.value
                    setDraft({ ...draft, ages: updated })
                  }} />
                <span>år</span>
              </div>
            </div>
          })}</div>
          <span id="w-age-error" className="w-error">{Object.entries(errors).find(([key]) => key.startsWith('age-'))?.[1]}</span>
        </fieldset>}
      </>}
      {step === 1 && <>
        <p>Oppgi beløp for hele husstanden i hele kroner. Skriv 0 der det er aktuelt.</p>
        <div className="w-grid">{amountKeys.map(key => field(key, amounts[key], { numeric: true }))}</div>
      </>}
      {step === 2 && <>
        {field('motivation', 'Hvorfor søker du startlån?', { large: true, max: 2000 })}
        {field('extraInformation', 'Tilleggsopplysninger', { large: true, max: 3000, optional: true })}
        <div className="w-field">
          <label htmlFor="sl-images">Bilder <small>(valgfritt)</small></label>
          <p id="w-file-description">Inntil tre PNG- eller JPEG-bilder på maks 1 MiB hver. Bruk bare testbilder.</p>
          {previews}
          {photos.length < 3 && <label className="w-file">
            <ImagePlus size={19} /> Legg til bilder
            <input type="file" id="sl-images" accept="image/jpeg,image/png" multiple aria-describedby="w-file-description"
              onChange={e => { addPhotos(Array.from(e.target.files ?? [])); e.target.value = '' }} />
          </label>}
          {photoError && <div className="w-row">
            <span role="alert" className="w-error">{photoError} Ingen nye bilder ble lagt til.</span>
            <button type="button" className="w-link" onClick={() => setPhotoError('')}>Fortsett uten disse</button>
          </div>}
        </div>
      </>}
      {last && <>
        <p>Se over opplysningene før du sender søknaden.</p>
        {edit(0)}
        <dl>
          <dt>Adresse</dt><dd>{draft.address.trim() || 'Ikke oppgitt'}</dd>
          <dt>Bosituasjon</dt><dd>{draft.housing}</dd>
          <dt>Voksne</dt><dd>{number(draft.adults)}</dd>
          <dt>Barn</dt><dd>{number(draft.children)}</dd>
          {ages(draft).some(a => a.trim()) && <><dt>Barnas alder</dt><dd>{ages(draft).join(', ')} år</dd></>}
        </dl>
        {edit(1)}
        <dl>{amountKeys.map(key => <div key={key}>
          <dt>{key === 'requested' ? 'Søknadsbeløp' : amounts[key]}</dt>
          <dd>{number(draft[key]).toLocaleString('nb-NO')} kr</dd>
        </div>)}</dl>
        {edit(2)}
        <div className="w-review">
          <strong>Begrunnelse</strong><p>{draft.motivation}</p>
          {draft.extraInformation.trim() && <><strong>Tilleggsopplysninger</strong><p>{draft.extraInformation}</p></>}
          {previews}
        </div>
      </>}
      {Object.keys(errors).length > 0 && <p role="alert" className="w-error">Kontroller de markerte feltene.</p>}
      {error && <div role="alert" className="w-error">{error}
        {uncertain && <p>Gå tilbake til oversikten og sjekk om søknaden er registrert før du prøver på nytt.</p>}
      </div>}
      <div className="w-row w-actions">
        {uncertain ? <button type="button" className="w-primary" onClick={onCancel}>Til oversikten</button> : <>
          {step > 0 && <button type="button" className="w-link" disabled={busy} onClick={() => go(step - 1)}>
            <ArrowLeft size={17} /> Tilbake
          </button>}
          <button type="submit" className="w-primary" disabled={busy}>
            {busy ? <><LoaderCircle size={17} /> Sender …</> : last ? <>Send søknad <Send size={17} /></>
              : <>{step === 2 ? 'Se oppsummering' : 'Neste'} <ArrowRight size={17} /></>}
          </button>
        </>}
      </div>
    </div>
  </form>
}
