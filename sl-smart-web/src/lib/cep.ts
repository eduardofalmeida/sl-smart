import { apiClient } from '@/lib/api/client'

export interface CepAddress {
  zipCode: string
  street: string
  complement: string
  district: string
  city: string
  state: string
}

export function lookupCep(zip: string): Promise<CepAddress> {
  const digits = zip.replace(/\D/g, '')
  return apiClient.get<CepAddress>(`/public/cep/${digits}`).then((response) => response.data)
}
