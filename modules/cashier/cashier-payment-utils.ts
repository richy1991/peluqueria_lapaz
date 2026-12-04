export type PaymentLine = { id: string; method: string; amount: string };

export function isPaymentSplitValid(total: number, payments: PaymentLine[]) {
  const assigned = payments.reduce((sum, line) => sum + (line.amount.trim() === "" && payments.length === 1 ? total : Number(line.amount) || 0), 0);
  return Math.abs(assigned - total) < 0.005;
}
