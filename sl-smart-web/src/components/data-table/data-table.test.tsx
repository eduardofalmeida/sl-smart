import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ColumnDef } from '@tanstack/react-table'
import { describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/test/render'
import { DataTable } from './data-table'

interface Row {
  id: string
  name: string
}

const columns: ColumnDef<Row, unknown>[] = [{ accessorKey: 'name', header: 'Nome' }]

describe('DataTable', () => {
  it('renderiza linhas e controla a paginação do servidor', async () => {
    const onPageChange = vi.fn()
    renderWithProviders(
      <DataTable
        columns={columns}
        data={[{ id: '1', name: 'Cerveja' }]}
        getRowId={(row) => row.id}
        emptyTitle="Vazio"
        pagination={{ page: 0, pageSize: 10, totalElements: 25, onPageChange }}
      />,
    )

    expect(screen.getByRole('cell', { name: 'Cerveja' })).toBeInTheDocument()
    expect(screen.getByText('Página 1 de 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Próxima' }))
    expect(onPageChange).toHaveBeenCalledWith(1)
  })

  it('desabilita "Próxima" na última página', () => {
    renderWithProviders(
      <DataTable
        columns={columns}
        data={[{ id: '1', name: 'Vinho' }]}
        getRowId={(row) => row.id}
        emptyTitle="Vazio"
        pagination={{ page: 2, pageSize: 10, totalElements: 25, onPageChange: vi.fn() }}
      />,
    )

    expect(screen.getByRole('button', { name: 'Próxima' })).toBeDisabled()
  })

  it('exibe estado vazio sem paginação quando não há registros', () => {
    renderWithProviders(
      <DataTable
        columns={columns}
        data={[]}
        getRowId={(row) => row.id}
        emptyTitle="Nenhum produto"
        emptyDescription="Cadastre o primeiro produto"
        pagination={{ page: 0, pageSize: 10, totalElements: 0, onPageChange: vi.fn() }}
      />,
    )

    expect(screen.getByText('Nenhum produto')).toBeInTheDocument()
    expect(screen.queryByText(/Página/)).not.toBeInTheDocument()
  })

  it('exibe esqueleto durante o carregamento', () => {
    const { container } = renderWithProviders(
      <DataTable columns={columns} data={[]} getRowId={(row) => row.id} emptyTitle="Vazio" loading />,
    )

    expect(container.querySelectorAll('.animate-pulse').length).toBeGreaterThan(0)
    expect(screen.queryByText('Vazio')).not.toBeInTheDocument()
  })

  it('ativa a linha pelo teclado quando ela é clicável', async () => {
    const onRowClick = vi.fn()
    renderWithProviders(
      <DataTable
        columns={columns}
        data={[{ id: '1', name: 'Cerveja' }]}
        getRowId={(row) => row.id}
        emptyTitle="Vazio"
        onRowClick={onRowClick}
      />,
    )

    const row = screen.getByRole('row', { name: 'Cerveja' })
    row.focus()
    await userEvent.keyboard('{Enter}')
    expect(onRowClick).toHaveBeenCalledWith({ id: '1', name: 'Cerveja' })
  })
})
