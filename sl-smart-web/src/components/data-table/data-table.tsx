import type * as React from 'react'
import { flexRender, getCoreRowModel, useReactTable, type ColumnDef } from '@tanstack/react-table'
import { EmptyState } from '@/components/feedback/empty-state'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { useMediaQuery } from '@/lib/use-media-query'
import { cn } from '@/lib/utils'
import { DataTablePagination } from './data-table-pagination'

declare module '@tanstack/react-table' {
  // eslint-disable-next-line @typescript-eslint/no-unused-vars
  interface ColumnMeta<TData, TValue> {
    /** Esconde a coluna até o breakpoint. No tablet ficam só as colunas que decidem a tarefa. */
    hideBelow?: 'lg' | 'xl'
  }
}

function columnVisibility(meta: unknown) {
  if (!meta || typeof meta !== 'object' || !('hideBelow' in meta)) return undefined
  const hideBelow = (meta as { hideBelow?: string }).hideBelow
  if (hideBelow === 'lg') return 'hidden lg:table-cell'
  if (hideBelow === 'xl') return 'hidden xl:table-cell'
  return undefined
}

export interface DataTablePageState {
  page: number
  pageSize: number
  totalElements: number
  onPageChange: (page: number) => void
  onPageSizeChange?: (size: number) => void
}

interface DataTableProps<TData> {
  columns: ColumnDef<TData, unknown>[]
  data: TData[]
  /** Identificador estável da linha (ex.: UUID do registro). */
  getRowId: (row: TData) => string
  loading?: boolean
  emptyTitle: string
  emptyDescription?: string
  emptyAction?: React.ReactNode
  /** Paginação no servidor. Listas do SL Smart são SEMPRE paginadas pela API. */
  pagination?: DataTablePageState
  /** Renderização alternativa em cards para telas pequenas. */
  renderMobileCard?: (row: TData) => React.ReactNode
  onRowClick?: (row: TData) => void
  /** Classe extra por linha, por exemplo destaque de estoque crítico. */
  getRowClassName?: (row: TData) => string | undefined
  className?: string
}

const SKELETON_ROWS = 5

export function DataTable<TData>({
  columns,
  data,
  getRowId,
  loading = false,
  emptyTitle,
  emptyDescription,
  emptyAction,
  pagination,
  renderMobileCard,
  onRowClick,
  getRowClassName,
  className,
}: DataTableProps<TData>) {
  const table = useReactTable({
    data,
    columns,
    getRowId: (row) => getRowId(row),
    getCoreRowModel: getCoreRowModel(),
    manualPagination: true,
  })

  const rows = table.getRowModel().rows
  const isEmpty = !loading && rows.length === 0
  const phone = useMediaQuery('(max-width: 767px)')
  const showCards = Boolean(renderMobileCard) && phone

  return (
    <div className={cn('overflow-hidden rounded-lg border bg-card', className)}>
      {showCards ? null : (
      <div>
        <Table>
          <TableHeader>
            {table.getHeaderGroups().map((headerGroup) => (
              <TableRow key={headerGroup.id} className="hover:bg-transparent">
                {headerGroup.headers.map((header) => (
                  <TableHead key={header.id} className={columnVisibility(header.column.columnDef.meta)}>
                    {header.isPlaceholder ? null : flexRender(header.column.columnDef.header, header.getContext())}
                  </TableHead>
                ))}
              </TableRow>
            ))}
          </TableHeader>
          <TableBody>
            {loading &&
              Array.from({ length: SKELETON_ROWS }, (_, index) => (
                <TableRow key={`skeleton-${index}`} aria-hidden="true">
                  {columns.map((_, columnIndex) => (
                    <TableCell key={columnIndex}>
                      <Skeleton className="h-4 w-full max-w-40" />
                    </TableCell>
                  ))}
                </TableRow>
              ))}
            {!loading &&
              rows.map((row) => (
                <TableRow
                  key={row.id}
                  tabIndex={onRowClick ? 0 : undefined}
                  onClick={onRowClick ? () => onRowClick(row.original) : undefined}
                  onKeyDown={
                    onRowClick
                      ? (event) => {
                          if (event.target !== event.currentTarget) return
                          if (event.key !== 'Enter' && event.key !== ' ') return
                          event.preventDefault()
                          onRowClick(row.original)
                        }
                      : undefined
                  }
                  className={cn(
                    onRowClick && 'cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring',
                    getRowClassName?.(row.original),
                  )}
                >
                  {row.getVisibleCells().map((cell) => (
                    <TableCell key={cell.id} className={columnVisibility(cell.column.columnDef.meta)}>
                      {flexRender(cell.column.columnDef.cell, cell.getContext())}
                    </TableCell>
                  ))}
                </TableRow>
              ))}
          </TableBody>
        </Table>
      </div>
      )}

      {showCards && renderMobileCard ? (
        <ul className="divide-y">
          {loading &&
            Array.from({ length: SKELETON_ROWS }, (_, index) => (
              <li key={`skeleton-${index}`} className="p-4" aria-hidden="true">
                <Skeleton className="mb-2 h-4 w-2/3" />
                <Skeleton className="h-3 w-1/3" />
              </li>
            ))}
          {!loading &&
            rows.map((row) => (
              <li key={row.id}>
                {onRowClick ? (
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => onRowClick(row.original)}
                    onKeyDown={(event) => {
                      if (event.target !== event.currentTarget) return
                      if (event.key !== 'Enter' && event.key !== ' ') return
                      event.preventDefault()
                      onRowClick(row.original)
                    }}
                    className="cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
                  >
                    {renderMobileCard(row.original)}
                  </div>
                ) : (
                  renderMobileCard(row.original)
                )}
              </li>
            )          )}
        </ul>
      ) : null}

      {isEmpty && <EmptyState title={emptyTitle} description={emptyDescription} action={emptyAction} />}

      {pagination && !isEmpty && (
        <div className="border-t px-3">
          <DataTablePagination {...pagination} />
        </div>
      )}
    </div>
  )
}
