import * as React from 'react'
import { cva, type VariantProps } from 'class-variance-authority'
import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react'
import { cn } from '@/lib/utils'

const alertVariants = cva('relative flex gap-3 rounded-lg border p-4 text-sm [&>svg]:mt-0.5 [&>svg]:size-4 [&>svg]:shrink-0', {
  variants: {
    variant: {
      info: 'border-info/30 bg-info-surface [&>svg]:text-info',
      success: 'border-success/30 bg-success-surface [&>svg]:text-success',
      warning: 'border-warning/35 bg-warning-surface [&>svg]:text-warning',
      destructive: 'border-destructive/30 bg-destructive-surface [&>svg]:text-destructive',
    },
  },
  defaultVariants: { variant: 'info' },
})

const ICONS = { info: Info, success: CheckCircle2, warning: AlertTriangle, destructive: XCircle } as const

export interface AlertProps extends React.HTMLAttributes<HTMLDivElement>, VariantProps<typeof alertVariants> {
  title?: string
}

export function Alert({ className, variant, title, children, ...props }: AlertProps) {
  const Icon = ICONS[variant ?? 'info']
  const role = variant === 'destructive' || variant === 'warning' ? 'alert' : 'status'
  return (
    <div role={role} className={cn(alertVariants({ variant }), className)} {...props}>
      <Icon aria-hidden="true" />
      <div className="flex flex-col gap-1">
        {title && <p className="font-semibold leading-tight">{title}</p>}
        {children && <div className="text-muted-foreground">{children}</div>}
      </div>
    </div>
  )
}
