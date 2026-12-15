import * as React from 'react'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/api-error'
import { renderWithProviders } from '@/test/render'
import { ConfirmDialog } from './confirm-dialog'

function Harness({ onConfirm }: { onConfirm: () => void | Promise<void> }) {
  const [open, setOpen] = React.useState(true)
  return (
    <>
      <span data-testid="state">{open ? 'aberto' : 'fechado'}</span>
      <ConfirmDialog
        open={open}
        onOpenChange={setOpen}
        title="Cancelar venda?"
        description="A operação será auditada."
        confirmLabel="Cancelar venda"
        destructive
        onConfirm={onConfirm}
      />
    </>
  )
}

describe('ConfirmDialog', () => {
  it('executa a ação e fecha após sucesso', async () => {
    const onConfirm = vi.fn().mockResolvedValue(undefined)
    renderWithProviders(<Harness onConfirm={onConfirm} />)

    expect(screen.getByRole('alertdialog', { name: 'Cancelar venda?' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar venda' }))

    expect(onConfirm).toHaveBeenCalledTimes(1)
    await waitFor(() => expect(screen.getByTestId('state')).toHaveTextContent('fechado'))
  })

  it('permanece aberto e exibe a mensagem da API quando a ação falha', async () => {
    const onConfirm = vi.fn().mockRejectedValue(
      new ApiError({ message: 'Caixa fechado.', status: 422, code: 'BUSINESS_RULE_VIOLATION' }),
    )
    renderWithProviders(<Harness onConfirm={onConfirm} />)

    await userEvent.click(screen.getByRole('button', { name: 'Cancelar venda' }))

    expect(await screen.findByText('Caixa fechado.')).toBeInTheDocument()
    expect(screen.getByTestId('state')).toHaveTextContent('aberto')
    expect(screen.getByRole('button', { name: 'Cancelar venda' })).toBeEnabled()
  })

  it('fecha sem executar ao cancelar', async () => {
    const onConfirm = vi.fn()
    renderWithProviders(<Harness onConfirm={onConfirm} />)

    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(onConfirm).not.toHaveBeenCalled()
    expect(screen.getByTestId('state')).toHaveTextContent('fechado')
  })
})
