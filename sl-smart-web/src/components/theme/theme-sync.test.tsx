import { act, render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { useUiStore } from '@/stores/ui-store'
import { resolveIsDark } from './theme'
import { ThemeSync } from './theme-sync'

describe('tema', () => {
  it('resolve a preferência considerando o sistema', () => {
    expect(resolveIsDark('dark', false)).toBe(true)
    expect(resolveIsDark('light', true)).toBe(false)
    expect(resolveIsDark('system', true)).toBe(true)
    expect(resolveIsDark('system', false)).toBe(false)
  })

  it('aplica e remove a classe dark no documento', () => {
    useUiStore.setState({ theme: 'dark' })
    render(<ThemeSync />)
    expect(document.documentElement).toHaveClass('dark')

    act(() => useUiStore.getState().setTheme('light'))
    expect(document.documentElement).not.toHaveClass('dark')
  })
})
