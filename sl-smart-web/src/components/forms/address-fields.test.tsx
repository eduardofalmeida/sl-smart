import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { useForm } from 'react-hook-form'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { Form } from '@/components/ui/form'
import { apiClient } from '@/lib/api/client'
import { renderWithProviders } from '@/test/render'
import { AddressFields } from './address-fields'

function Harness() {
  const form = useForm({
    defaultValues: {
      address: { street: '', number: '', complement: '', district: '', city: '', state: '', zipCode: '' },
    },
  })
  return (
    <Form {...form}>
      <AddressFields />
    </Form>
  )
}

describe('endereço com CEP', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
  })

  afterEach(() => api.restore())

  it('preenche logradouro, bairro, cidade e UF ao completar o CEP', async () => {
    api.onGet('/public/cep/01310100').reply(200, {
      zipCode: '01310-100',
      street: 'Avenida Paulista',
      complement: 'lado par',
      district: 'Bela Vista',
      city: 'São Paulo',
      state: 'SP',
    })
    renderWithProviders(<Harness />)
    const ui = userEvent.setup()

    await ui.type(screen.getByLabelText('CEP'), '01310100')

    expect(screen.getByLabelText('CEP')).toHaveValue('01310-100')
    expect(await screen.findByDisplayValue('Avenida Paulista')).toBeInTheDocument()
    expect(screen.getByLabelText('Bairro')).toHaveValue('Bela Vista')
    expect(screen.getByLabelText('Cidade')).toHaveValue('São Paulo')
    expect(screen.getByLabelText('Complemento')).toHaveValue('lado par')
    expect(screen.getByRole('combobox', { name: 'UF' })).toHaveTextContent('SP')
  })
})
