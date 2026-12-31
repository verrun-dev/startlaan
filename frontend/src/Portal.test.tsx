// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { api, type Profile, type Schema } from './api'
import { Language } from './language'
import { Portal } from './Portal'

const resident: Profile = { id: 'applicant-1', name: 'Nora Berg', municipality: 'Trondheim', role: 'APPLICANT' }
const officer: Profile = { id: 'officer-trondheim', name: 'Kari Lie', municipality: 'Trondheim', role: 'OFFICER' }

afterEach(() => {
  cleanup()
  history.replaceState(null, '', '/')
  vi.useRealTimers()
  vi.restoreAllMocks()
})

function portal(language = 'nb') {
  return <Language.Provider value={language}>
    <Portal active={resident} officer={officer} change={vi.fn()} edit />
  </Language.Provider>
}

async function openDraft(draft: Schema['Draft'] = { version: 0, step: 0, fields: {}, images: [] }) {
  vi.spyOn(api, 'draft').mockResolvedValue(draft)
  vi.spyOn(api, 'list').mockResolvedValue([])
  const save = vi.spyOn(api, 'saveDraft').mockImplementation(async (_, data) => ({
    ...data, version: data.version + 1,
  }))
  const submit = vi.spyOn(api, 'submit').mockRejectedValue(new Error('Unexpected submission'))
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  history.replaceState(null, '', '/#ny')
  const { rerender } = render(portal())
  await screen.findByRole('heading', { name: 'Søknad om startlån' })
  return { save, submit, rerender }
}

test('resumes the saved step and closes with the version returned by autosave', async () => {
  const fields = { housing: 'Leier', income: '30000' }
  const { save } = await openDraft({ version: 4, step: 1, fields, images: [] })
  expect(api.draft).toHaveBeenCalledWith(resident.id)
  screen.getByRole('heading', { name: 'Økonomi' })
  const income = screen.getByRole<HTMLInputElement>('textbox', { name: 'Nettoinntekt per måned' })
  expect(income.value).toBe(fields.income)
  expect(save).not.toHaveBeenCalled()

  vi.useFakeTimers()
  fireEvent.change(income, { target: { value: '32000' } })
  expect(screen.getByRole('status').textContent).toBe('Ulagrede endringer')
  await act(async () => { await vi.runOnlyPendingTimersAsync() })
  expect(save).toHaveBeenCalledExactlyOnceWith(resident.id, {
    version: 4, step: 1, fields: expect.objectContaining({ housing: 'Leier', income: '32000' }), images: [],
  })
  expect(screen.getByRole('status').textContent).toMatch(/^Utkast lagret kl\./)
  vi.useRealTimers()

  fireEvent.change(income, { target: { value: '34000' } })
  fireEvent.click(screen.getByRole('button', { name: 'Lagre og lukk' }))
  await waitFor(() => expect(location.hash).toBe(''))
  expect(save).toHaveBeenCalledTimes(2)
  expect(save).toHaveBeenLastCalledWith(resident.id, {
    version: 5, step: 1, fields: expect.objectContaining({ housing: 'Leier', income: '34000' }), images: [],
  })
})

test('retains unsaved household details and child ages when switching language', async () => {
  const { rerender } = await openDraft()
  fireEvent.change(screen.getByLabelText('Hvordan bor du i dag?'), { target: { value: 'Leier hybel' } })
  fireEvent.change(screen.getByLabelText('Antall barn under 18 år'), { target: { value: '1' } })
  fireEvent.change(screen.getByLabelText('Barn 1'), { target: { value: '6' } })

  rerender(portal('en'))
  screen.getByRole('heading', { name: 'Household' })
  expect(screen.getByLabelText<HTMLInputElement>('What is your current housing situation?').value).toBe('Leier hybel')
  expect(screen.getByLabelText<HTMLInputElement>('Number of children under 18').value).toBe('1')
  expect(screen.getByLabelText<HTMLInputElement>('Child 1').value).toBe('6')
  expect(screen.getByRole('status').textContent).toBe('Unsaved changes')
  expect(api.draft).toHaveBeenCalledOnce()
})

test('keeps the applicant on the household step and focuses an invalid child age', async () => {
  const { submit } = await openDraft()
  fireEvent.change(screen.getByLabelText('Hvordan bor du i dag?'), { target: { value: 'Leier' } })
  fireEvent.change(screen.getByLabelText('Antall barn under 18 år'), { target: { value: '1' } })
  const age = screen.getByLabelText('Barn 1')
  fireEvent.change(age, { target: { value: '18' } })
  fireEvent.click(screen.getByRole('button', { name: 'Neste' }))

  screen.getByRole('heading', { name: 'Husstand' })
  expect(screen.getByRole('alert').textContent).toBe('Kontroller de markerte feltene.')
  expect(age.getAttribute('aria-invalid')).toBe('true')
  expect(document.activeElement).toBe(age)
  expect(submit).not.toHaveBeenCalled()
})

test('locks the form after a version conflict and only allows leaving without saving', async () => {
  const { save, submit } = await openDraft({ version: 2, step: 0, fields: {}, images: [] })
  save.mockRejectedValueOnce(Object.assign(new Error('Conflict'), { status: 409 }))
  const housing = screen.getByLabelText('Hvordan bor du i dag?')
  fireEvent.change(housing, { target: { value: 'Leier' } })
  fireEvent.click(screen.getByRole('button', { name: 'Lagre og lukk' }))

  expect((await screen.findByRole('alert')).textContent).toContain('Utkastet er endret i en annen fane.')
  expect(housing.matches(':disabled')).toBe(true)
  expect(screen.getByRole('button', { name: 'Neste' }).matches(':disabled')).toBe(true)
  expect(screen.queryByRole('button', { name: 'Lagre og lukk' })).toBeNull()
  expect(screen.queryByRole('button', { name: 'Prøv å lagre på nytt' })).toBeNull()
  expect(location.hash).toBe('#ny')
  fireEvent.click(screen.getByRole('button', { name: 'Forlat uten å lagre endringer' }))
  expect(location.hash).toBe('')
  expect(save).toHaveBeenCalledOnce()
  expect(submit).not.toHaveBeenCalled()
})
