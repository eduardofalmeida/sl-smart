import type * as React from 'react'

/** Linha de lista no celular: título, dados que decidem a tarefa e a ação. */
export function RecordCard({
  title,
  children,
  action,
}: {
  title: React.ReactNode
  children?: React.ReactNode
  action?: React.ReactNode
}) {
  return (
    <div className="flex items-start justify-between gap-3 p-4">
      <div className="flex min-w-0 flex-col gap-1">
        <span className="font-medium">{title}</span>
        {children ? <div className="flex flex-col gap-1 text-sm text-muted-foreground">{children}</div> : null}
      </div>
      {action}
    </div>
  )
}
