import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ArrowLeft, ArrowRight, Check, ImagePlus, Info, LoaderCircle, Pencil, Save, Send, X } from 'lucide-react'
import type { components } from './generated/schema'
import { useText } from './language'
import './wizard.css'

type Translate = (nb: string, en: string) => string

type Schema = components['schemas']
type Props = {
  profile: Schema['Profile']
  initialDraft: Schema['Draft']
  onSave: (draft: Schema['Draft']) => Promise<Schema['Draft']>
  onCancel: () => void
  onSubmit: (data: Schema['Application'], images: File[], draftVersion: number) => Promise<void>
}

const amountKeys = ['income', 'expenses', 'debt', 'savings', 'requested'] as const
const stepLabels = (t: Translate) => [
  t('Husstand', 'Household'), t('Økonomi', 'Finances'), t('Om søknaden', 'Application'), t('Oppsummering', 'Summary'),
]
const amountLabels = (t: Translate) => ({
  income: t('Nettoinntekt per måned', 'Monthly net income'),
  expenses: t('Utgifter per måned', 'Monthly expenses'),
  debt: t('Samlet gjeld', 'Total debt'),
  savings: t('Oppsparte midler', 'Savings'),
  requested: t('Hvor mye vil du låne?', 'How much would you like to borrow?'),
})
const initial = {
  address: '', housing: '', adults: '1', children: '0', ages: [] as string[],
  income: '', expenses: '', debt: '', savings: '', requested: '',
  motivation: '', extraInformation: '',
}
type Draft = typeof initial
type Errors = Record<string, string>
type Snapshot = { draft: Draft; step: number; photos: File[] }
type SaveError = { message: string; locked: boolean }

function restore(saved: Schema['Draft'], t: Translate): Snapshot | null {
  if (saved.version === 0) return { draft: initial, step: 0, photos: [] }
  try {
    const draft = { ...initial }
    for (const key of Object.keys(initial) as (keyof Draft)[]) {
      const value = saved.fields[key]
      if (value === undefined) continue
      if (key === 'ages' && Array.isArray(value) && value.every(age => typeof age === 'string')) draft.ages = value
      else if (key !== 'ages' && typeof value === 'string') draft[key] = value
      else return null
    }
    if (saved.images.length > 3) return null
    const photos = saved.images.map(({ base64, contentType }, index) => {
      if (!['image/png', 'image/jpeg'].includes(contentType) || base64.length > 1398104) throw new Error()
      const bytes = Uint8Array.from(atob(base64), ch => ch.charCodeAt(0))
      if (!bytes.length || bytes.length > 1048576) throw new Error()
      const ext = contentType === 'image/png' ? '.png' : '.jpg'
      return new File([bytes], 'image-' + (index + 1) + ext, { type: contentType })
    })
    let step = 0
    while (step < saved.step && step < stepLabels(t).length - 1 && !Object.keys(validate(draft, step, t)).length) step++
    return { draft, step, photos }
  } catch {
    // Never replace a draft with an empty form if an attachment cannot be restored.
    return null
  }
}

function encode(file: File): Promise<Schema['Draft']['images'][number]> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve({ contentType: file.type === 'image/jpeg' ? 'image/jpeg' : 'image/png', base64: String(reader.result).split(',')[1] })
    reader.onerror = reader.onabort = () => reject(new Error('Kunne ikke lese bildet.'))
    reader.readAsDataURL(file)
  })
}

function failedSave(e: unknown): SaveError {
  const status = e instanceof Error && 'status' in e ? e.status : undefined
  return {
    message: status === 409 ? 'Utkastet er endret i en annen fane. Åpne det på nytt fra oversikten.'
      : e instanceof TypeError ? 'Sjekk nettforbindelsen og prøv å lagre på nytt.'
      : e instanceof Error ? e.message : 'Kunne ikke lagre utkastet.',
    locked: status === 409 || status === 403 || status === 401,
  }
}

function useAutosave(snapshot: Snapshot, saved: Schema['Draft'], onSave: Props['onSave'], t: Translate) {
  const version = useRef(saved.version)
  const [acknowledged, setAcknowledged] = useState(snapshot)
  const [updatedAt, setUpdatedAt] = useState(saved.updatedAt)
  const [failure, setFailure] = useState<SaveError | null>(null)
  const [saving, setSaving] = useState(false)
  const paused = useRef(false)
  const active = useRef(true)
  const lastSaved = useRef(snapshot)
  const inFlight = useRef<Promise<void> | null>(null)
  const blocked = useRef<SaveError | null>(null)

  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])

  function stop(reason: SaveError | null) {
    blocked.current = reason
    setFailure(reason)
  }

  async function persist() {
    setSaving(true)
    try {
      const images = await Promise.all(snapshot.photos.map(encode))
      if (!active.current) return
      const result = await onSave({
        version: version.current, step: snapshot.step,
        fields: { ...snapshot.draft, ages: ages(snapshot.draft) }, images,
      })
      version.current = result.version
      lastSaved.current = snapshot
      setAcknowledged(snapshot)
      setUpdatedAt(result.updatedAt ?? new Date().toISOString())
    } catch (e) {
      stop(failedSave(e))
    } finally {
      setSaving(false)
      inFlight.current = null
    }
  }

  // A flush waits for the previous version before sending the latest visible fields.
  async function flush(automatic = false): Promise<number | null> {
    while (inFlight.current) await inFlight.current
    if (!active.current || blocked.current || (automatic && paused.current)) return null
    if (lastSaved.current !== snapshot || version.current === 0) {
      inFlight.current = persist()
      await inFlight.current
    }
    return blocked.current || !active.current ? null : version.current
  }

  useEffect(() => {
    if (acknowledged === snapshot || failure || paused.current || saving) return
    const timer = window.setTimeout(() => { void flush(true) }, 650)
    return () => window.clearTimeout(timer)
  }, [snapshot, acknowledged, failure, saving])

  const time = updatedAt && new Date(updatedAt).toLocaleTimeString(t('nb-NO', 'en-GB'), { hour: '2-digit', minute: '2-digit' })
  const status = failure ? t('Utkastet ble ikke lagret', 'Draft not saved')
    : saving ? t('Lagrer utkast …', 'Saving draft …')
    : acknowledged !== snapshot ? t('Ulagrede endringer', 'Unsaved changes')
    : time ? t('Utkast lagret kl. ', 'Draft saved at ') + time : t('Lagres automatisk', 'Saves automatically')
  return { flush, stop, paused, failure, status }
}

function example(t: Translate): Draft {
  return {
    address: 'Eksempelveien 14', housing: t('Leier leilighet', 'Renting a flat'), adults: '1', children: '2', ages: ['6', '11'],
    income: '39000', expenses: '24500', debt: '120000', savings: '75000', requested: '2150000',
    motivation: t('Vi ønsker en fast bolig i nærheten av skolen etter flere korte leieforhold.',
      'After several short leases, we would like a permanent home near the school.'),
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

function validate(draft: Draft, step: number, t: Translate): Errors {
  const errors: Errors = {}
  if (step === 0) {
    if (!draft.housing.trim()) errors.housing = t('Beskriv hvordan du bor i dag.', 'Describe your current housing.')
    const adults = number(draft.adults)
    const children = number(draft.children)
    if (!(adults >= 1 && adults <= 20)) errors.adults = t('Oppgi 1–20 voksne.', 'Enter 1–20 adults.')
    if (!(children >= 0 && children <= 30)) errors.children = t('Oppgi 0–30 barn.', 'Enter 0–30 children.')
    const values = ages(draft)
    if (values.some(age => age.trim())) {
      values.forEach((age, i) => {
        if (!(number(age) <= 17)) errors['age-' + i] = t('Oppgi 0–17 år for hvert barn eller la alle aldersfeltene stå tomme.', 'Enter an age from 0 to 17 for each child or leave all ages blank.')
      })
    }
  }
  if (step === 1) {
    for (const key of amountKeys) {
      const amount = number(draft[key])
      const min = key === 'requested' ? 1 : 0
      if (!(amount >= min && amount <= 999999999)) {
        errors[key] = t('Oppgi et helt beløp fra ' + min + ' til 999 999 999 kr.',
          'Enter a whole amount from ' + min + ' to 999,999,999 NOK.')
      }
    }
  }
  if (step === 2 && !draft.motivation.trim()) errors.motivation = t('Fortell kort hvorfor du søker startlån.', 'Briefly tell us why you are applying for a start loan.')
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
  const t = useText()
  useEffect(() => {
    const src = URL.createObjectURL(file)
    setUrl(src)
    return () => URL.revokeObjectURL(src)
  }, [file])
  return <li>
    {url && <img src={url} alt="" />}
    <span>{file.name}</span>
    {remove && <button type="button" aria-label={t('Fjern ', 'Remove ') + file.name} onClick={remove}><X size={18} /></button>}
  </li>
}

export default function Wizard(props: Props) {
  const t = useText()
  const [start] = useState(() => restore(props.initialDraft, t))
  if (!start) return <div className="wizard">
    <p role="alert">{t('Utkastet kunne ikke åpnes. Ingen endringer er gjort.',
      'This draft could not be opened. No changes were made.')}</p>
    <button type="button" onClick={props.onCancel}>{t('Til oversikten', 'Back to overview')}</button>
  </div>
  return <ApplicationForm {...props} start={start} />
}

function ApplicationForm({ profile, onCancel, onSubmit, initialDraft, onSave, start }: Props & { start: Snapshot }) {
  const t = useText()
  const steps = stepLabels(t)
  const amounts = amountLabels(t)
  const [snapshot, setSnapshot] = useState(start)
  const { draft, step, photos } = snapshot
  const autosave = useAutosave(snapshot, initialDraft, onSave, t)
  const setDraft = (draft: Draft) => setSnapshot(current => ({ ...current, draft }))
  const setPhotos = (photos: File[]) => setSnapshot(current => ({ ...current, photos }))
  const [checked, setChecked] = useState(false)
  const [photoError, setPhotoError] = useState<'count' | 'type' | 'size' | ''>('')
  const photoMessages = {
    count: t('Velg høyst tre bilder til sammen.', 'Choose up to three images in total.'),
    type: t('Velg PNG eller JPEG.', 'Choose PNG or JPEG images.'),
    size: t('Bildene må være på mellom 1 byte og 1 MiB hver.', 'Images must each be between 1 byte and 1 MiB.'),
  }
  const [error, setError] = useState('')
  const [uncertain, setUncertain] = useState(false)
  const [pending, setPending] = useState<'save' | 'submit' | null>(null)
  const busy = pending !== null
  const heading = useRef<HTMLHeadingElement>(null)
  const form = useRef<HTMLFormElement>(null)
  const errors = checked ? validate(draft, step, t) : {}
  const last = step === steps.length - 1

  async function finish(action: 'save' | 'submit') {
    if (autosave.paused.current || uncertain || autosave.failure) return
    autosave.paused.current = true
    setPending(action)
    setError('')
    const version = await autosave.flush()
    if (version === null) {
      autosave.paused.current = false
      setPending(null)
      return
    }
    if (action === 'save') return onCancel()
    try {
      await onSubmit(application(draft), photos, version)
    } catch (e) {
      const unknown = e instanceof TypeError || !(e instanceof Error) || ('uncertain' in e && e.uncertain === true)
      const failure = failedSave(e)
      if (failure.locked) autosave.stop(failure)
      else setError(!unknown && e instanceof Error ? e.message : 'Innsendingen kunne ikke bekreftes.')
      setUncertain(unknown)
      autosave.paused.current = unknown
      setPending(null)
    }
  }

  function go(next: number) {
    setError('')
    setChecked(false)
    setSnapshot(current => ({ ...current, step: next }))
    requestAnimationFrame(() => {
      heading.current?.focus({ preventScroll: true })
      form.current?.scrollIntoView({ block: 'start' })
    })
  }

  function addPhotos(files: File[]) {
    if (photos.length + files.length > 3) return setPhotoError('count')
    if (files.some(f => !['image/jpeg', 'image/png'].includes(f.type))) return setPhotoError('type')
    if (files.some(f => !f.size || f.size > 1048576)) return setPhotoError('size')
    setPhotoError('')
    setPhotos([...photos, ...files])
  }

  async function proceed(event: FormEvent) {
    event.preventDefault()
    if (autosave.paused.current || uncertain) return
    setChecked(true)
    const first = Object.keys(validate(draft, step, t))[0]
    if (first) {
      form.current?.querySelector<HTMLElement>('#sl-' + first)?.focus()
      return
    }
    if (step === 2 && photoError) {
      form.current?.querySelector<HTMLElement>('#sl-images')?.focus()
      return
    }
    if (!last) return go(step + 1)
    await finish('submit')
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
      <label htmlFor={props.id}>{title}{options.optional && <small> {t('(valgfritt)', '(optional)')}</small>}</label>
      {options.large ? <>
        <textarea {...props} rows={4} onChange={e => update(e.target.value)} />
        <small className="w-counter">{draft[key].length} / {options.max}</small>
      </> : <div className="w-input">
        <input {...props} inputMode={options.numeric ? 'numeric' : 'text'} onChange={e => update(e.target.value)} />
        {key in amounts && <span>{t('kr', 'NOK')}</span>}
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
        aria-label={t('Endre ', 'Edit ') + steps[index].toLowerCase()}><Pencil size={14} /> {t('Endre', 'Edit')}</button>}
    </div>
  }

  return <form className="wizard" ref={form} onSubmit={proceed} noValidate autoComplete="off">
    <div className="w-row">
      <div>
        <h1>{t('Søknad om startlån', 'Start loan application')}</h1>
        <p>{profile.name} · {profile.municipality}</p>
      </div>
      {!uncertain && <div className="w-save">
        {!autosave.failure?.locked && <button type="button" className="w-link" disabled={busy || !!autosave.failure}
          onClick={() => finish('save')}><Save size={17} />{t('Lagre og lukk', 'Save and close')}</button>}
        <small role="status">{autosave.status}</small>
      </div>}
    </div>
    <ol className="w-steps" aria-label={t('Fremdrift', 'Progress')}>
      {steps.map((title, index) => <li key={title} aria-current={step === index ? 'step' : undefined}
        className={index <= step ? 'w-active' : ''}>
        <b>{index < step ? <Check size={16} aria-label={t('Fullført', 'Completed')} /> : index + 1}</b>
        <span>{title}</span>
      </li>)}
    </ol>
    {autosave.failure && <div className="w-failure">
      <p role="alert">{t(autosave.failure.message, autosave.failure.locked
        ? 'Your session or draft has changed. Reopen the draft from the overview.'
        : 'Could not save the draft. Check the details and try saving again.')}</p>
      <div className="w-row">
        {!autosave.failure.locked && <button type="button" className="w-link"
          onClick={() => { autosave.stop(null); void autosave.flush() }}>
          {t('Prøv å lagre på nytt', 'Try saving again')}
        </button>}
        <button type="button" className="w-link" onClick={onCancel}>
          {t('Forlat uten å lagre endringer', 'Leave without saving changes')}
        </button>
      </div>
    </div>}
    <fieldset className="w-card" disabled={busy || autosave.failure?.locked}>
      <h2 ref={heading} tabIndex={-1}>{steps[step]}</h2>
      {step === 0 && <>
        <div className="w-notice"><Info size={18} /> {t('Bruk bare oppdiktede opplysninger og bilder i øvingsmiljøet.', 'Use only fictional details and test images in this demo.')}
          {draft === initial && <button className="w-link" type="button" onClick={() => setDraft(example(t))}>{t('Fyll inn eksempel', 'Fill in example')}</button>}
        </div>
        {field('address', t('Nåværende adresse', 'Current address'), { max: 200, optional: true })}
        {field('housing', t('Hvordan bor du i dag?', 'What is your current housing situation?'), { max: 100, placeholder: t('For eksempel i leid leilighet', 'For example, renting a flat') })}
        <div className="w-grid">
          {field('adults', t('Antall voksne', 'Number of adults'), { numeric: true })}
          {field('children', t('Antall barn under 18 år', 'Number of children under 18'), { numeric: true })}
        </div>
        {ages(draft).length > 0 && <fieldset>
          <legend>{t('Barnas alder', 'Children’s ages')} <small>{t('(valgfritt)', '(optional)')}</small></legend>
          <div className="w-ages">{ages(draft).map((age, i) => {
            const key = 'age-' + i
            return <div key={i} className="w-field">
              <label htmlFor={'sl-' + key}>{t('Barn', 'Child')} {i + 1}</label>
              <div className="w-input">
                <input id={'sl-' + key} inputMode="numeric" value={age} aria-invalid={Boolean(errors[key])}
                  aria-describedby={errors[key] ? 'w-age-error' : undefined} onChange={e => {
                    const updated = ages(draft)
                    updated[i] = e.target.value
                    setDraft({ ...draft, ages: updated })
                  }} />
                <span>{t('år', 'yrs')}</span>
              </div>
            </div>
          })}</div>
          <span id="w-age-error" className="w-error">{Object.entries(errors).find(([key]) => key.startsWith('age-'))?.[1]}</span>
        </fieldset>}
      </>}
      {step === 1 && <>
        <p>{t('Oppgi beløp for hele husstanden i hele kroner. Skriv 0 der det er aktuelt.', 'Enter totals for the whole household in whole Norwegian kroner. Use 0 where appropriate.')}</p>
        <div className="w-grid">{amountKeys.map(key => field(key, amounts[key], { numeric: true }))}</div>
      </>}
      {step === 2 && <>
        {field('motivation', t('Hvorfor søker du startlån?', 'Why are you applying for a start loan?'), { large: true, max: 2000 })}
        {field('extraInformation', t('Tilleggsopplysninger', 'Additional information'), { large: true, max: 3000, optional: true })}
        <div className="w-field">
          <label htmlFor="sl-images">{t('Bilder', 'Images')} <small>{t('(valgfritt)', '(optional)')}</small></label>
          <p id="w-file-description">{t('Inntil tre PNG- eller JPEG-bilder på maks 1 MiB hver. Bruk bare testbilder.', 'Up to three PNG or JPEG images, 1 MiB each. Only use test images.')}</p>
          {previews}
          {photos.length < 3 && <label className="w-file">
            <ImagePlus size={19} /> {t('Legg til bilder', 'Add images')}
            <input type="file" id="sl-images" accept="image/jpeg,image/png" multiple aria-describedby="w-file-description"
              onChange={e => { addPhotos(Array.from(e.target.files ?? [])); e.target.value = '' }} />
          </label>}
          {photoError && <div className="w-row">
            <span role="alert" className="w-error">{photoMessages[photoError]} {t('Ingen nye bilder ble lagt til.', 'No new images were added.')}</span>
            <button type="button" className="w-link" onClick={() => setPhotoError('')}>{t('Fortsett uten disse', 'Continue without these')}</button>
          </div>}
        </div>
      </>}
      {last && <>
        <p>{t('Se over opplysningene før du sender søknaden.', 'Check your details before submitting the application.')}</p>
        {edit(0)}
        <dl>
          <dt>{t('Adresse', 'Address')}</dt><dd>{draft.address.trim() || t('Ikke oppgitt', 'Not provided')}</dd>
          <dt>{t('Bosituasjon', 'Housing')}</dt><dd>{draft.housing}</dd>
          <dt>{t('Voksne', 'Adults')}</dt><dd>{number(draft.adults)}</dd>
          <dt>{t('Barn', 'Children')}</dt><dd>{number(draft.children)}</dd>
          {ages(draft).some(a => a.trim()) && <><dt>{t('Barnas alder', 'Children’s ages')}</dt><dd>{ages(draft).join(', ')} {t('år', 'years')}</dd></>}
        </dl>
        {edit(1)}
        <dl>{amountKeys.map(key => <div key={key}>
          <dt>{key === 'requested' ? t('Søknadsbeløp', 'Loan amount') : amounts[key]}</dt>
          <dd>{number(draft[key]).toLocaleString(t('nb-NO', 'en-GB'))} {t('kr', 'NOK')}</dd>
        </div>)}</dl>
        {edit(2)}
        <div className="w-review">
          <strong>{t('Begrunnelse', 'Reason for applying')}</strong><p>{draft.motivation}</p>
          {draft.extraInformation.trim() && <><strong>{t('Tilleggsopplysninger', 'Additional information')}</strong><p>{draft.extraInformation}</p></>}
          {previews}
        </div>
      </>}
      {Object.keys(errors).length > 0 && <p role="alert" className="w-error">{t('Kontroller de markerte feltene.', 'Please check the marked fields.')}</p>}
      {error && <div role="alert" className="w-error">{t(error, uncertain
        ? 'We could not confirm receipt of your application.'
        : 'Could not submit your application. Check the details and try again.')}
        {uncertain && <p>{t('Gå tilbake til oversikten og sjekk om søknaden er registrert før du prøver på nytt.', 'Return to the overview and check whether your application was received before trying again.')}</p>}
      </div>}
      <div className="w-row w-actions">
        {uncertain ? <button type="button" className="w-primary" onClick={onCancel}>{t('Til oversikten', 'Back to overview')}</button> : <>
          {step > 0 && <button type="button" className="w-link" disabled={busy} onClick={() => go(step - 1)}>
            <ArrowLeft size={17} /> {t('Tilbake', 'Back')}
          </button>}
          <button type="submit" className="w-primary" disabled={busy || (last && !!autosave.failure)}>
            {pending === 'submit' ? <><LoaderCircle size={17} /> {t('Sender …', 'Sending …')}</> : last ? <>{t('Send søknad', 'Submit application')} <Send size={17} /></>
              : <>{step === 2 ? t('Se oppsummering', 'Review application') : t('Neste', 'Next')} <ArrowRight size={17} /></>}
          </button>
        </>}
      </div>
    </fieldset>
  </form>
}
