import { ProductUnit } from './catalog.service';

const UNIT_SHORT_LABELS: Record<ProductUnit, string> = {
  UNIT: '',
  KG: 'kg',
  G: 'g',
  L: 'l',
  ML: 'ml',
};

const UNIT_LONG_LABELS: Record<ProductUnit, string> = {
  UNIT: 'Unidad',
  KG: 'Kilogramo',
  G: 'Gramo',
  L: 'Litro',
  ML: 'Mililitro',
};

const UNIT_STEPS: Record<ProductUnit, number> = {
  UNIT: 1,
  KG: 0.1,
  G: 100,
  L: 0.1,
  ML: 100,
};

export function unitShortLabel(unit: ProductUnit): string {
  return UNIT_SHORT_LABELS[unit] ?? '';
}

export function unitLongLabel(unit: ProductUnit): string {
  return UNIT_LONG_LABELS[unit] ?? UNIT_LONG_LABELS.UNIT;
}

export function unitOptionLabel(unit: ProductUnit): string {
  const short = unitShortLabel(unit);
  const long = unitLongLabel(unit);
  return short === '' ? long : `${long} (${short})`;
}

export function unitStep(unit: ProductUnit): number {
  return UNIT_STEPS[unit] ?? 1;
}

export function unitPriceSuffix(unit: ProductUnit): string {
  const short = unitShortLabel(unit);
  return short === '' ? '' : ` / ${short}`;
}

export function formatQuantity(quantity: number, unit: ProductUnit): string {
  const short = unitShortLabel(unit);
  return short === '' ? `${quantity}` : `${quantity} ${short}`;
}

function roundQuantity(value: number): number {
  return Math.round(value * 1_000_000_000) / 1_000_000_000;
}

export function steppedQuantity(quantity: number, unit: ProductUnit, direction: 1 | -1): number {
  const step = unitStep(unit);
  if (direction === 1) {
    const current = Number.isFinite(quantity) && quantity > 0 ? quantity : 0;
    return roundQuantity(current + step);
  }
  const current = Number.isFinite(quantity) ? quantity : step;
  return roundQuantity(Math.max(step, current - step));
}
