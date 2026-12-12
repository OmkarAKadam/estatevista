export const MAX_PRICE = 1_000_000_000_000;
export const MAX_RATE = 40;
export const MAX_YEARS = 30;

export function estimateEmi({ price, downPayment, rate, years }) {
  if (![price, downPayment, rate, years].every(Number.isFinite) || price <= 0 || price > MAX_PRICE
      || downPayment < 0 || downPayment > price || rate < 0 || rate > MAX_RATE
      || !Number.isInteger(years) || years < 1 || years > MAX_YEARS) return null;

  const principal = price - downPayment;
  const payments = years * 12;
  const monthlyRate = rate / 1200;
  const monthly = monthlyRate ? principal * monthlyRate / -Math.expm1(-payments * Math.log1p(monthlyRate))
    : principal / payments;
  const repayment = monthly * payments;
  return { monthly, principal, interest: Math.max(0, repayment - principal), repayment };
}

export const inr = new Intl.NumberFormat("en-IN", {
  style: "currency", currency: "INR", maximumFractionDigits: 2
});
