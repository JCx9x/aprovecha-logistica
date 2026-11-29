/**
 * Datos de ejemplo para las pantallas del MVP mientras no existe la API de viajes, cargas y
 * emparejamiento. Reflejan las maquetas de docs/diseno/. Empresas y personas ficticias.
 * Unidades como en la BD: metros, kg, m³, céntimos de euro y minutos.
 *
 * TODO(E3/E4): sustituir por llamadas a src/api/ cuando existan los endpoints.
 */

export const TRAILER_PALLETS = 33

export interface Company {
  name: string
  verified: boolean
}

export const myCompany: Company = { name: 'Transportes Ejemplo S.L.', verified: true }

export interface Leg {
  from: string
  to: string
  freePallets: number
  distanceM: number
  durationMin: number
  freeKg: number
  freeM3: number
  freeLinearM: number
  potentialCents: number
  status: 'in_transit' | 'next' | 'scheduled'
}

export interface Trip {
  id: string
  ref: string
  vehicle: string
  plate: string
  driver: string
  departure: string
  legs: Leg[]
}

export const activeTrip: Trip = {
  id: 'demo',
  ref: 'ESP-4409',
  vehicle: 'Iveco Stralis 460',
  plate: '4820-LBC',
  driver: 'Manuel R.',
  departure: 'Hoy, 08:30',
  legs: [
    {
      from: 'Albacete',
      to: 'Córdoba',
      freePallets: 12,
      distanceM: 215_000,
      durationMin: 160,
      freeKg: 7200,
      freeM3: 28.8,
      freeLinearM: 4.8,
      potentialCents: 32000,
      status: 'in_transit',
    },
    {
      from: 'Córdoba',
      to: 'Sevilla',
      freePallets: 8,
      distanceM: 140_000,
      durationMin: 95,
      freeKg: 4800,
      freeM3: 19.2,
      freeLinearM: 3.2,
      potentialCents: 24000,
      status: 'next',
    },
    {
      from: 'Sevilla',
      to: 'Cádiz',
      freePallets: 12,
      distanceM: 122_000,
      durationMin: 80,
      freeKg: 6900,
      freeM3: 28.8,
      freeLinearM: 4.8,
      potentialCents: 28000,
      status: 'scheduled',
    },
  ],
}

export const legStatusLabel: Record<Leg['status'], string> = {
  in_transit: 'En tránsito',
  next: 'Siguiente',
  scheduled: 'Programado',
}

export interface Opportunity {
  id: string
  ref: string
  legLabel: string
  origin: string
  destination: string
  window: string
  urgent?: boolean
  pallets: number
  palletType: string
  weightKg: number
  volumeM3: number
  goods: string
  detourM: number
  detourMin: number
  priceCents: number
  pricePerPalletCents: number
  tags: string[]
  highlight?: string
}

export const opportunities: Opportunity[] = [
  {
    id: 'CO-4820',
    ref: 'FL-8921',
    legLabel: 'Albacete → Córdoba',
    origin: 'Valdepeñas (Ciudad Real)',
    destination: 'Córdoba (Pol. Las Quemadas)',
    window: 'Mañana, 08:30 - 11:00 h',
    pallets: 4,
    palletType: 'europeos (EPAL)',
    weightKg: 2400,
    volumeM3: 7.2,
    goods: 'Alimentación seca no perecedera',
    detourM: 14_000,
    detourMin: 18,
    priceCents: 28000,
    pricePerPalletCents: 7000,
    tags: ['Carga trasera', 'Albarán e-CMR', 'Pago a 48 h'],
    highlight: 'Óptima coincidencia 98 %',
  },
  {
    id: 'CO-4821',
    ref: 'FL-8919',
    legLabel: 'Córdoba → Sevilla',
    origin: 'Manzanares',
    destination: 'Sevilla (ZAL Puerto)',
    window: 'Hoy, recogida hasta 18:00 h',
    urgent: true,
    pallets: 6,
    palletType: 'estándar',
    weightKg: 3800,
    volumeM3: 11,
    goods: 'Paquetería industrial y piezas',
    detourM: 22_000,
    detourMin: 25,
    priceCents: 42000,
    pricePerPalletCents: 7000,
    tags: ['Carga lateral / muelle', 'ADR: no'],
    highlight: 'Tramo largo rentable',
  },
  {
    id: 'CO-4822',
    ref: 'FL-8902',
    legLabel: 'Sevilla → Cádiz',
    origin: 'Écija (Sevilla)',
    destination: 'Jerez de la Frontera (Cádiz)',
    window: 'Pasado mañana, 09:00 h',
    pallets: 2,
    palletType: 'europeos',
    weightKg: 1100,
    volumeM3: 3.6,
    goods: 'Envases y embalajes de cartón',
    detourM: 8_000,
    detourMin: 11,
    priceCents: 16500,
    pricePerPalletCents: 8250,
    tags: ['Apilable (1 nivel)', 'Flexibilidad horaria ±2 h'],
    highlight: 'Recogida rápida',
  },
]

export interface ConfirmedLoad {
  ref: string
  route: string
  pallets: number
  weightKg: number
  goods: string
  milestones: { label: string; done: boolean }[]
  shipper: string
  status: string
}

export const confirmedLoads: ConfirmedLoad[] = [
  {
    ref: 'FL-881',
    route: 'Valdepeñas → Córdoba',
    pallets: 4,
    weightKg: 2400,
    goods: 'Alimentación seca no perecedera (conservas en cajas sobre palé flejado). No apilable.',
    milestones: [
      { label: 'Recogido (09:15 h): Pol. Valdepeñas', done: true },
      { label: 'Entrega estimada (14:30 h): Pol. Las Quemadas, Córdoba', done: false },
    ],
    shipper: 'Conservas Ejemplo S.L.',
    status: 'e-CMR firmado',
  },
  {
    ref: 'FL-874',
    route: 'Albacete → Sevilla (ZAL Puerto)',
    pallets: 11,
    weightKg: 6500,
    goods: 'Componentes industriales en europalés con film retráctil.',
    milestones: [
      { label: 'Cargado (07:45 h): Pol. Campollano, Albacete', done: true },
      { label: 'Entrega (hoy, 17:15 h): ZAL Sevilla', done: false },
    ],
    shipper: 'Mecanizados Ejemplo S.A.',
    status: 'A bordo desde Albacete',
  },
  {
    ref: 'FL-862',
    route: 'Albacete → Cádiz (Zona Franca)',
    pallets: 6,
    weightKg: 3800,
    goods: 'Envases y embalajes de cartón ondulado. Estiba frontal con cantoneras.',
    milestones: [
      { label: 'Cargado (08:10 h): Albacete', done: true },
      { label: 'Entrega prevista: mañana, 08:30 h (Zona Franca Cádiz)', done: false },
    ],
    shipper: 'Embalajes Ejemplo S.L.',
    status: 'Destino final de ruta',
  },
]

/** Posiciones de palé del tráiler (3 filas × 11 columnas) para el tramo 1: 21 ocupadas. */
export const trailerSlots = Array.from({ length: TRAILER_PALLETS }, (_, i) => {
  const n = i + 1
  const load = n <= 6 ? 'FL-862' : n <= 18 ? 'FL-874' : n <= 21 ? 'FL-881' : null
  return { n, load }
})

export interface ChatMessage {
  mine: boolean
  text: string
  time: string
}

export const matchChat: ChatMessage[] = [
  {
    mine: false,
    text: 'Buenos días. La carga de conservas está preparada en el muelle 3 con transpaleta a pie de vehículo. ¿Podrías presentarte sobre las 11:30 h?',
    time: '09:45',
  },
  {
    mine: true,
    text: 'Hola, voy por el P.K. 194 de la A-4. Llego a las 11:45 h sin problema. Llevo hueco holgado para 4 palés en la lona trasera.',
    time: '09:48',
  },
  {
    mine: false,
    text: 'Perfecto. Te reservamos el muelle 3 en cuanto confirmes aquí la oferta de 280 €.',
    time: '09:50',
  },
]

export const operationSteps = [
  { label: 'Confirmada', detail: '09:52 h', state: 'done' },
  { label: 'Pagada', detail: '09:55 h', state: 'done' },
  { label: 'Recogida', detail: '11:45 h · Muelle 3', state: 'done' },
  { label: 'En tránsito', detail: 'En curso', state: 'current' },
  { label: 'Entregada', detail: 'Pendiente', state: 'pending' },
] as const
