import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { toast } from 'sonner'
import i18n from '@/i18n'
import { ApiError } from '@/lib/api/api-error'

/**
 * Mostra junto aos campos os erros de validação devolvidos pela API (`details[].field`).
 * `fieldMap` traduz nomes do backend para nomes do formulário quando diferem (ex.: `company.document`).
 * @return `true` se ao menos um erro foi associado a um campo do formulário
 */
export function applyServerErrors<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  fields: readonly string[],
  fieldMap: Record<string, string> = {},
): boolean {
  const apiError = ApiError.from(error)
  let applied = false
  for (const detail of apiError.details) {
    if (!detail.field) continue
    const mapped = fieldMap[detail.field] ?? detail.field
    const name = toFormPath(mapped)
    if (isKnownField(name, fields) || isKnownField(mapped, fields)) {
      setError(name as Path<T>, { type: 'server', message: detail.message })
      applied = true
    }
  }
  return applied
}

/** `variants[0].salePrice` (Bean Validation) → `variants.0.salePrice` (react-hook-form). */
function toFormPath(field: string): string {
  return field.replace(/\[(\d+)\]/g, '.$1')
}

function isKnownField(name: string, fields: readonly string[]): boolean {
  return fields.some((field) => name === field || name.startsWith(`${field}.`) || name.startsWith(`${field}[`))
}

/**
 * Erro de envio de formulário: associa aos campos o que for possível e mostra o restante em toast.
 * Conflito de versão recebe orientação específica (recarregar antes de salvar novamente).
 */
export function reportFormError<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  fields: readonly string[],
  fieldMap: Record<string, string> = {},
): void {
  if (applyServerErrors(error, setError, fields, fieldMap)) return
  const apiError = ApiError.from(error)
  if (apiError.code === 'CONCURRENT_MODIFICATION') {
    toast.error(i18n.t('errors.concurrentModification'))
    return
  }
  toast.error(apiError.message)
}

export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
export const PHONE_PATTERN = /^$|^\+?[0-9 ()-]{8,20}$/
export const ZIP_PATTERN = /^$|^\d{5}-?\d{3}$/
export const COLOR_PATTERN = /^$|^#[0-9a-fA-F]{6}$/
export const SLUG_PATTERN = /^$|^[a-z0-9]+(-[a-z0-9]+)*$/
export const UF_LIST = [
  'AC', 'AL', 'AP', 'AM', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MT', 'MS', 'MG', 'PA',
  'PB', 'PR', 'PE', 'PI', 'RJ', 'RN', 'RS', 'RO', 'RR', 'SC', 'SP', 'SE', 'TO',
] as const

/** Mesma política do backend (PasswordPolicy): 10 a 128 caracteres, com letras e números. */
export function passwordProblem(password: string): 'length' | 'composition' | null {
  if (password.length < 10 || password.length > 128) return 'length'
  if (!/\p{L}/u.test(password) || !/\d/.test(password)) return 'composition'
  return null
}
