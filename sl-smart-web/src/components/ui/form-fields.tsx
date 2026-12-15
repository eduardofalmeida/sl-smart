import type * as React from 'react'
import { useFormContext } from 'react-hook-form'
import { applyMask, type FieldMask } from '@/lib/format'
import { cn } from '@/lib/utils'
import { Checkbox } from './checkbox'
import { FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage } from './form'
import { Input } from './input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from './select'
import { Textarea } from './textarea'

interface BaseFieldProps {
  /** Caminho do campo no formulário (ex.: `address.city`). */
  name: string
  label: string
  description?: string
  className?: string
}

type TextFieldProps = BaseFieldProps &
  Omit<React.InputHTMLAttributes<HTMLInputElement>, 'name' | 'value' | 'onChange' | 'onBlur' | 'className'> & {
    mask?: FieldMask
    /** Prefixo R$. Padrão: ligado quando a máscara é de dinheiro. */
    currency?: boolean
  }

function inputModeFor(mask: FieldMask | undefined): React.HTMLAttributes<HTMLInputElement>['inputMode'] {
  if (mask === 'money' || mask === 'quantity') return 'decimal'
  if (mask === 'cep' || mask === 'ncm' || mask === 'cest' || mask === 'cfop') return 'numeric'
  if (mask === 'phone') return 'tel'
  return undefined
}

type DateFieldProps = Omit<TextFieldProps, 'mask' | 'type'>

/** Data nativa (`input type="date"`), com o mesmo contrato de rótulo, descrição e erro. */
export function DateField(props: DateFieldProps) {
  return <TextField {...props} type="date" />
}

/** Campo de texto ligado ao formulário do contexto (`<Form>`), com label, descrição e erro acessíveis. */
export function TextField({ name, label, description, className, mask, currency, ...inputProps }: TextFieldProps) {
  const { control } = useFormContext()
  const showCurrency = currency ?? mask === 'money'
  return (
    <FormField
      control={control}
      name={name}
      render={({ field }) => {
        const raw = (field.value as string | undefined) ?? ''
        return (
        <FormItem className={className}>
          <FormLabel>{label}</FormLabel>
          <div className={showCurrency ? 'relative' : undefined}>
            {showCurrency ? (
              <span className="pointer-events-none absolute inset-y-0 left-3 z-10 flex items-center text-sm text-muted-foreground" aria-hidden="true">
                R$
              </span>
            ) : null}
            <FormControl>
              <Input
                inputMode={inputModeFor(mask)}
                {...inputProps}
                {...field}
                className={cn(showCurrency && 'pl-10 tabular-nums')}
                value={mask ? applyMask(mask, raw) : raw}
                onChange={(event) => field.onChange(mask ? applyMask(mask, event.target.value) : event.target.value)}
              />
            </FormControl>
          </div>
          {description && <FormDescription>{description}</FormDescription>}
          <FormMessage />
        </FormItem>
        )
      }}
    />
  )
}

interface SelectFieldProps extends BaseFieldProps {
  options: ReadonlyArray<{ value: string; label: string }>
  placeholder?: string
  disabled?: boolean
  labelAction?: React.ReactNode
}

/** Select ligado ao formulário do contexto. Valor vazio é representado por string vazia. */
export function SelectField({ name, label, description, className, options, placeholder, disabled, labelAction }: SelectFieldProps) {
  const { control } = useFormContext()
  return (
    <FormField
      control={control}
      name={name}
      render={({ field }) => (
        <FormItem className={className}>
          {labelAction ? (
            <div className="flex items-center justify-between gap-2">
              <FormLabel>{label}</FormLabel>
              {labelAction}
            </div>
          ) : (
            <FormLabel>{label}</FormLabel>
          )}
          <Select value={(field.value as string | undefined) || undefined} onValueChange={field.onChange} disabled={disabled}>
            <FormControl>
              <SelectTrigger ref={field.ref} onBlur={field.onBlur}>
                <SelectValue placeholder={placeholder} />
              </SelectTrigger>
            </FormControl>
            <SelectContent>
              {options.map((option) => (
                <SelectItem key={option.value} value={option.value}>
                  {option.label}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          {description && <FormDescription>{description}</FormDescription>}
          <FormMessage />
        </FormItem>
      )}
    />
  )
}

type TextareaFieldProps = BaseFieldProps &
  Omit<React.TextareaHTMLAttributes<HTMLTextAreaElement>, 'name' | 'value' | 'onChange' | 'onBlur' | 'className'>

export function TextareaField({ name, label, description, className, ...textareaProps }: TextareaFieldProps) {
  const { control } = useFormContext()
  return (
    <FormField
      control={control}
      name={name}
      render={({ field }) => (
        <FormItem className={className}>
          <FormLabel>{label}</FormLabel>
          <FormControl>
            <Textarea {...textareaProps} {...field} value={(field.value as string | undefined) ?? ''} />
          </FormControl>
          {description && <FormDescription>{description}</FormDescription>}
          <FormMessage />
        </FormItem>
      )}
    />
  )
}

export function CheckboxField({ name, label, description, className }: BaseFieldProps) {
  const { control } = useFormContext()
  return (
    <FormField
      control={control}
      name={name}
      render={({ field }) => (
        <FormItem className={cn('flex flex-row items-start gap-3 space-y-0', className)}>
          <FormControl>
            <Checkbox
              checked={Boolean(field.value)}
              onCheckedChange={(checked) => field.onChange(checked === true)}
              onBlur={field.onBlur}
              ref={field.ref}
            />
          </FormControl>
          <div className="grid gap-1 leading-none">
            <FormLabel className="font-normal">{label}</FormLabel>
            {description && <FormDescription>{description}</FormDescription>}
            <FormMessage />
          </div>
        </FormItem>
      )}
    />
  )
}
