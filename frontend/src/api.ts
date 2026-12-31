import createClient from 'openapi-fetch'
import type { components, paths } from './generated/schema'

export type Schema = components['schemas']
export type Profile = Schema['Profile']
export type Item = Schema['CaseSummary']
export type Detail = Schema['CaseDetail']
export type Status = Schema['Status']

const client = createClient<paths>()
const header = (id: string) => ({ 'X-Profile': id })

async function checked<T>(request: Promise<{ data?: T, error?: Schema['Problem'], response: Response }>) {
  const { data, error, response } = await request
  if (!response.ok || !data) {
    throw Object.assign(new Error(error?.message || 'Kunne ikke fullføre. Prøv igjen.'), {
      status: response.status, uncertain: response.status >= 500
    })
  }
  return data
}

export const api = {
  session: () => checked(client.GET('/api/session')),
  login: (fodselsnummer:string) => checked(client.POST('/api/session',{body:{fodselsnummer}})),
  draft: (id:string) => checked(client.GET('/api/draft',{ params:{header:header(id)} })),
  saveDraft: (id:string,body:Schema['Draft']) => checked(client.PUT('/api/draft',{params:{header:header(id)},body})),
  discard: async(id:string,version:number) => {
    const result = await client.DELETE('/api/draft',{params:{header:header(id),query:{version}}})
    if(!result.response.ok)throw new Error(result.error?.message || 'Kunne ikke slette utkastet.')
  },
  switchTo: (profileId: string) => checked(client.POST('/api/session', {body: {profileId}})),
  list: () => checked(client.GET('/api/cases')),
  detail: (id: string) => checked(client.GET('/api/cases/{id}', {params:{path:{id}}})),
  contact: (id: string) => checked(client.GET('/api/cases/{id}/contact', {params:{path:{id}}})),
  record: (profile: Profile, id: string, body: Schema['NewEvent']) =>
    checked(client.POST('/api/cases/{id}/events', {params: {path:{id}, header:header(profile.id)}, body})),
  submit: (profile: Profile, form: Schema['Application'], images: File[], version: number) =>
    checked(client.POST('/api/applications', {
      params: {header:{...header(profile.id),'X-Draft-Version':version}}, body:form,
      bodySerializer: body => {
        const parts = new FormData()
        parts.append('application', new Blob([JSON.stringify(body)], {type:'application/json'}))
        for (const file of images) parts.append('images',file)
        return parts
      }
    }))
}

export const labels: Record<Status,string> = {
  RECEIVED: 'Mottatt', IN_REVIEW: 'Under behandling',
  AWAITING_REPLY: 'Venter på svar', REPLIED: 'Svar mottatt'
}
export const amount = (value: number, locale='nb-NO') => value.toLocaleString(locale) + (locale==='en-GB'?' NOK':' kr')
export const date = (value: string, time = false, locale='nb-NO') => new Date(value).toLocaleString(locale, {
  day:'numeric', month:'short', year:'numeric', timeZone:'Europe/Oslo',
  ...(time ? {hour:'2-digit',minute:'2-digit'} : {})
})
export const initials = (name: string) => name.split(' ').map(x=>x.charAt(0)).join('')
export const message = (err:unknown) => err instanceof Error ? err.message : 'Uventet feil. Prøv igjen.'
