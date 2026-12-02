import { request } from './client'

/** Claves de los ajustes de la plataforma que cambia el operador. */
export type SettingKey =
  | 'bookingFeePercent'
  | 'cancellationFreeHours'
  | 'cancellationLateFeePercent'
  | 'payoutDelayHours'
  | 'pricingCostPerKmCents'
  | 'pricingMarginPercent'
  | 'pricingMinimumCents'
  | 'trackingRetentionDays'

/**
 * Un ajuste: el valor vigente, el de la configuración del servidor (`defaultValue`), el rango y
 * si admite decimales. `updatedAt` es `null` mientras el operador no lo haya cambiado.
 */
export interface PlatformSetting {
  key: SettingKey
  value: number
  defaultValue: number
  min: number
  max: number
  decimal: boolean
  updatedAt: string | null
}

export interface PlatformSettings {
  settings: PlatformSetting[]
}

export const getPlatformSettings = () => request<PlatformSettings>('/api/operator/settings')

/** Cambia los ajustes indicados; `null` vuelve al valor por defecto. */
export const updatePlatformSettings = (values: Partial<Record<SettingKey, number | null>>) =>
  request<PlatformSettings>('/api/operator/settings', {
    method: 'PUT',
    body: JSON.stringify({ values }),
  })
