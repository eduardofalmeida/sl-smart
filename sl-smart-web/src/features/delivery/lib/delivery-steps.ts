import type { DeliveryStatus } from '../api/delivery-api'

/** Retornos seguros (D-123): só depois do aceite e antes de encerrar. Espelha `DeliveryStatus.previousStep()`. */
export const PREVIOUS_STEP: Partial<Record<DeliveryStatus, DeliveryStatus>> = {
  PREPARING: 'ACCEPTED',
  READY: 'PREPARING',
  DISPATCHED: 'READY',
}
