import {createContext, useContext} from 'react'
import {labels} from './api'
import type {Status} from './api'

export const Language = createContext('nb')
const nb = (first:string, _other:string) => first
const en = (_first:string, other:string) => other
export function useText() {
  return useContext(Language)==='en' ? en : nb
}
const english: Record<Status,string> = {
  RECEIVED:'Received',IN_REVIEW:'Under review',AWAITING_REPLY:'Awaiting your reply',REPLIED:'Reply received'
}
export const statusLabel=(key:Status, t:typeof nb)=>t(labels[key],english[key])
