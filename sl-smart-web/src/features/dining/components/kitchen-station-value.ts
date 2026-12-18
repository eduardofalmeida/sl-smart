/** Valor do formulário que significa "sem estação própria" (herda da categoria ou usa a padrão). */
export const NO_STATION = '__inherit__'

export function stationFormValue(code?: string | null) {
  return code ?? NO_STATION
}

export function stationPayload(value: string) {
  return value === NO_STATION ? undefined : value
}
