import * as React from 'react'
import { act, fireEvent, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/test/render'
import { FilterBar } from './filter-bar'

function Harness({ onSearch }: { onSearch: (value: string) => void }) {
  const [search, setSearch] = React.useState('')
  return (
    <FilterBar
      search={search}
      onSearchChange={(value) => {
        setSearch(value)
        onSearch(value)
      }}
      onClear={() => setSearch('')}
      debounceMs={300}
    />
  )
}

describe('FilterBar', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  it('propaga a busca uma única vez após o intervalo de debounce', () => {
    const onSearch = vi.fn()
    renderWithProviders(<Harness onSearch={onSearch} />)
    const input = screen.getByRole('searchbox', { name: 'Buscar' })

    fireEvent.change(input, { target: { value: 'vi' } })
    fireEvent.change(input, { target: { value: 'vinho' } })
    act(() => vi.advanceTimersByTime(299))
    expect(onSearch).not.toHaveBeenCalled()

    act(() => vi.advanceTimersByTime(1))
    expect(onSearch).toHaveBeenCalledTimes(1)
    expect(onSearch).toHaveBeenCalledWith('vinho')
  })

  it('limpar filtros descarta a busca pendente e zera o campo', () => {
    const onSearch = vi.fn()
    renderWithProviders(<Harness onSearch={onSearch} />)
    const input = screen.getByRole('searchbox', { name: 'Buscar' })

    fireEvent.change(input, { target: { value: 'cerveja' } })
    act(() => vi.advanceTimersByTime(300))
    fireEvent.change(input, { target: { value: 'cerveja artesanal' } })
    fireEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }))
    act(() => vi.advanceTimersByTime(1000))

    expect(onSearch).toHaveBeenCalledTimes(1)
    expect(input).toHaveValue('')
  })
})
