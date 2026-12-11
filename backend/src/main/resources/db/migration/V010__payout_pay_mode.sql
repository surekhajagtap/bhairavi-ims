-- How the return is paid to the investor (PhonePe, UPI, NEFT, cash, cheque), copied from the investment's
-- "Pay returns by" when the payout rows are made, so reminders can say "Pay by PhonePe" (owner, 11 Dec 2026).
ALTER TABLE payout ADD COLUMN pay_mode varchar(10);
UPDATE payout p SET pay_mode = i.payout_mode FROM investment i WHERE i.id = p.investment_id;
