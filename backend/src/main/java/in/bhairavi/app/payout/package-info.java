/**
 * Payouts (PRD 3.4): one row per scheduled return or maturity, created when an investment is activated; lists by
 * due date; mark paid with date, mode and UTR / cheque ref. Data scope by the investment's creator.
 * Reminders (PAY-04, 05) come with the notification pipeline.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Payouts")
package in.bhairavi.app.payout;
