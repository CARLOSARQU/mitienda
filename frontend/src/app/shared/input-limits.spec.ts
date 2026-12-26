import { MAX_NINE_DIGIT_MESSAGE, MAX_NINE_DIGIT_VALUE, exceedsNineDigits } from './input-limits';

describe('input-limits', () => {
  it('exposes the maximum nine-digit value', () => {
    expect(MAX_NINE_DIGIT_VALUE).toBe(999_999_999);
  });

  it('rejects values whose integer part has more than nine digits', () => {
    expect(exceedsNineDigits(1_000_000_000)).toBe(true);
    expect(exceedsNineDigits(-1_000_000_000)).toBe(true);
    expect(exceedsNineDigits(12_345_678_901.5)).toBe(true);
  });

  it('accepts values with up to nine integer digits', () => {
    expect(exceedsNineDigits(0)).toBe(false);
    expect(exceedsNineDigits(999_999_999)).toBe(false);
    expect(exceedsNineDigits(999_999_999.99)).toBe(false);
    expect(exceedsNineDigits(-999_999_999.99)).toBe(false);
  });

  it('ignores empty and non-finite values', () => {
    expect(exceedsNineDigits(null)).toBe(false);
    expect(exceedsNineDigits(undefined)).toBe(false);
    expect(exceedsNineDigits(Number.NaN)).toBe(false);
    expect(exceedsNineDigits(Number.POSITIVE_INFINITY)).toBe(false);
    expect(exceedsNineDigits(Number.NEGATIVE_INFINITY)).toBe(false);
  });

  it('provides a Spanish message for the amount limit', () => {
    expect(MAX_NINE_DIGIT_MESSAGE).toBe('El monto admite hasta 9 dígitos.');
  });
});
