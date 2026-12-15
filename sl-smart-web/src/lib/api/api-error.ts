import { isAxiosError } from 'axios'

export interface ApiErrorDetail {
  field?: string
  message: string
  code?: string
}

/** Corpo RFC 7807 retornado pela API (ver GlobalExceptionHandler no backend). */
export interface ProblemDetailBody {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  code?: string
  timestamp?: string
  path?: string
  details?: ApiErrorDetail[]
  requestId?: string
  traceId?: string
}

/** Códigos gerados no cliente quando não há resposta utilizável do servidor. */
export const CLIENT_ERROR_CODES = {
  network: 'NETWORK_ERROR',
  timeout: 'TIMEOUT',
  unknown: 'UNKNOWN_ERROR',
} as const

const MESSAGES = {
  network: 'Não foi possível conectar ao servidor. Verifique sua conexão.',
  timeout: 'O servidor demorou para responder. Tente novamente.',
  unknown: 'Ocorreu um erro inesperado.',
} as const

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: ApiErrorDetail[]
  readonly requestId?: string

  constructor(params: { message: string; status: number; code: string; details?: ApiErrorDetail[]; requestId?: string }) {
    super(params.message)
    this.name = 'ApiError'
    this.status = params.status
    this.code = params.code
    this.details = params.details ?? []
    this.requestId = params.requestId
  }

  /** Mensagem do campo informado, para exibir junto ao input correspondente. */
  fieldMessage(field: string): string | undefined {
    return this.details.find((d) => d.field === field)?.message
  }

  static from(error: unknown): ApiError {
    if (error instanceof ApiError) return error

    if (isAxiosError(error)) {
      if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') {
        return new ApiError({ message: MESSAGES.timeout, status: 0, code: CLIENT_ERROR_CODES.timeout })
      }
      const response = error.response
      if (!response) {
        return new ApiError({ message: MESSAGES.network, status: 0, code: CLIENT_ERROR_CODES.network })
      }
      const body = isProblemDetail(response.data) ? response.data : undefined
      const headerRequestId = response.headers?.['x-request-id'] as string | undefined
      return new ApiError({
        message: body?.detail ?? body?.title ?? MESSAGES.unknown,
        status: response.status,
        code: body?.code ?? CLIENT_ERROR_CODES.unknown,
        details: body?.details,
        requestId: body?.requestId ?? headerRequestId,
      })
    }

    return new ApiError({ message: MESSAGES.unknown, status: 0, code: CLIENT_ERROR_CODES.unknown })
  }
}

function isProblemDetail(data: unknown): data is ProblemDetailBody {
  return typeof data === 'object' && data !== null && ('code' in data || 'detail' in data || 'title' in data)
}
