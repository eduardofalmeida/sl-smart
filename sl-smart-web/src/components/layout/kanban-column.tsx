import type * as React from 'react'
import { EmptyState } from '@/components/feedback/empty-state'
import { cn } from '@/lib/utils'

export function KanbanColumn({
  title,
  count,
  empty,
  children,
  className,
}: {
  title: string
  count: number
  empty: string
  children: React.ReactNode
  className?: string
}) {
  return (
    <section className={cn('flex min-h-0 min-w-[16rem] flex-1 flex-col gap-2 rounded-lg border bg-muted/30 p-3', className)}>
      <h2 className="flex items-center justify-between gap-2 text-sm font-semibold">
        <span className="truncate">{title}</span>
        <span className="rounded-full bg-card px-2 py-0.5 text-xs font-medium text-muted-foreground tabular-nums">{count}</span>
      </h2>
      <div className="flex min-h-0 flex-1 flex-col gap-2 overflow-y-auto">
        {count === 0 ? <EmptyState title={empty} className="py-6" /> : children}
      </div>
    </section>
  )
}
