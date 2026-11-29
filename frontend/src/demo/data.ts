/**
 * Datos de ejemplo de las pantallas que aún no tienen API. Hoy solo «Operación en curso», que
 * depende de reservas, seguimiento GPS y e-CMR (E10, E11). Empresas y personas ficticias.
 * Unidades como en la BD: metros, kg, céntimos de euro.
 *
 * TODO(E10/E11): sustituir por llamadas a src/api/ cuando existan los endpoints y borrar.
 */

export const demoOperation = {
  origin: 'Valdepeñas (Ciudad Real)',
  destination: 'Córdoba (Pol. Las Quemadas)',
  pallets: 4,
  weightKg: 2400,
  goods: 'Alimentación seca no perecedera',
  priceCents: 28000,
  vehicle: 'Iveco Stralis 460',
  plate: '4820-LBC',
  driver: 'Manuel R.',
  shipper: 'Conservas Ejemplo S.L.',
}

export const operationSteps = [
  { label: 'Confirmada', detail: '09:52 h', state: 'done' },
  { label: 'Pagada', detail: '09:55 h', state: 'done' },
  { label: 'Recogida', detail: '11:45 h · Muelle 3', state: 'done' },
  { label: 'En tránsito', detail: 'En curso', state: 'current' },
  { label: 'Entregada', detail: 'Pendiente', state: 'pending' },
] as const
