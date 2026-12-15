import * as React from 'react'
import { cn } from '@/lib/utils'

export const inputBaseClass =
  'flex w-full min-w-0 rounded-md border border-input bg-card px-3 text-sm transition-[border-color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-2 focus-visible:ring-ring/45 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50 aria-invalid:border-destructive aria-invalid:ring-destructive/20'

export const Input = React.forwardRef<HTMLInputElement, React.InputHTMLAttributes<HTMLInputElement>>(
  ({ className, type = 'text', ...props }, ref) => (
    <input
      ref={ref}
      type={type}
      className={cn(
        inputBaseClass,
        'h-10 py-2 file:mr-3 file:border-0 file:bg-transparent file:text-sm file:font-medium',
        className,
      )}
      {...props}
    />
  ),
)
Input.displayName = 'Input'

/** Campo de dinheiro. O "R$" fica fora do valor, que continua sendo o decimal mascarado. */
export const MoneyInput = React.forwardRef<HTMLInputElement, React.InputHTMLAttributes<HTMLInputElement>>(
  ({ className, ...props }, ref) => (
    <div className="relative">
      <span className="pointer-events-none absolute inset-y-0 left-3 flex items-center text-sm text-muted-foreground" aria-hidden="true">
        R$
      </span>
      <Input ref={ref} inputMode="decimal" className={cn('pl-10 tabular-nums', className)} {...props} />
    </div>
  ),
)
MoneyInput.displayName = 'MoneyInput'
