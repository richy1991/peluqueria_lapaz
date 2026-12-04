export type SettlementLine = {
  id: string;
  name: string;
  base_amount: number;
  rate_percent: number;
  amount: number;
  created_at: string;
};

export type SettlementExpense = {
  id: string;
  concept: string;
  amount: number;
  status: "pending" | "approved" | "rejected" | "deducted" | "reimbursed";
  notes: string | null;
  created_at: string;
};

export type SettlementPayout = {
  id: string;
  status: "approved" | "paid" | "canceled";
  commission_amount: number;
  incentive_amount: number;
  deduction_amount: number;
  reimbursement_amount: number;
  total_amount: number;
  includes_accumulated_incentives: boolean;
  paid_at: string | null;
};

export type SettlementDetail = {
  barber: { id: string; name: string };
  work_date: string;
  payout: SettlementPayout | null;
  services: SettlementLine[];
  new_services: SettlementLine[];
  new_commission_total: number;
  incentives: SettlementLine[];
  expenses: SettlementExpense[];
  commission_total: number;
  incentive_total: number;
  deduction_total: number;
  daily_total: number;
  total_with_incentives: number;
  remaining_incentive_total: number;
};

export type SettlementHistory = {
  id: string;
  period_start: string;
  commission_amount: number;
  incentive_amount: number;
  deduction_amount: number;
  total_amount: number;
  status: string;
  paid_at: string | null;
  includes_accumulated_incentives: boolean;
};
