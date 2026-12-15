/** Página retornada pelas listagens da API (PageResponse no backend; `page` começa em zero). */
export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface PageParams {
  page: number
  size: number
  sort?: string
}

/** Remove parâmetros vazios para não enviar `?search=` ou `status=undefined`. */
export function compactParams(
  params: Record<string, string | number | boolean | undefined | null>,
): Record<string, string | number | boolean> {
  return Object.fromEntries(
    Object.entries(params).filter(
      (entry): entry is [string, string | number | boolean] =>
        entry[1] !== undefined && entry[1] !== null && entry[1] !== '',
    ),
  )
}
