export const MAX_NINE_DIGIT_VALUE = 999_999_999;

export const MAX_NINE_DIGIT_MESSAGE = 'El monto admite hasta 9 dígitos.';

const NINE_DIGIT_LIMIT = 1_000_000_000;

export function exceedsNineDigits(value: number | null | undefined): boolean {
  return (
    typeof value === 'number' &&
    Number.isFinite(value) &&
    Math.trunc(Math.abs(value)) >= NINE_DIGIT_LIMIT
  );
}
