import { toast } from 'sonner'
import { ApiError } from '@/lib/api/api-error'

/** Erro de API no toast padrão. O texto de sucesso continua na feature. */
export function toastApiError(error: unknown) {
  toast.error(ApiError.from(error).message)
}
