# Permissions (draft for owner review)

Status: **Draft, 4 Dec 2026.** Built into `backend/.../identity/domain/PermissionCatalog.java`. Changing a cell is a one-line code change.

Source: PRD section 2 (roles and capability table) and AUTH-02. Codes follow `MODULE:ACTION`.

## How it works

- The **role** sets the maximum. Each **user** gets their own ticks, which can only narrow the role.
- A new user starts with every permission marked **Yes** for their role ticked.
- **If granted** means the role may hold it, but it starts unticked. The Super Admin (or an Admin with "Set menu rights") ticks it per user. This is how the PRD's "If granted" cells are read.
- **Own / Team / All** is the data scope (PRD: "See investments: Own / Own + team / All"). Team = users whose *reports to* is that manager.
- The Super Admin always has everything.
- Changes to a user's ticks apply at their next token refresh (within 15 minutes) or next login.
- Not covered by codes: login, OTP, refresh and logout are public; `GET /me` is open to any logged-in user.

## Matrix (Release 1)

| Menu | Code | Meaning | Super Admin | Admin | Manager | Employee |
| --- | --- | --- | --- | --- | --- | --- |
| Users | `USER:VIEW` | See users | Yes | If granted | No | No |
| Users | `USER:CREATE` | Create users | Yes | If granted | No | No |
| Users | `USER:EDIT` | Edit users | Yes | If granted | No | No |
| Users | `USER:PERMISSIONS` | Set menu rights | Yes | If granted | No | No |
| Users | `USER:DEACTIVATE` | Deactivate users | Yes | No | No | No |
| Employees | `EMPLOYEE:VIEW` | See employees | Yes | Yes | No | No |
| Employees | `EMPLOYEE:CREATE` | Create employees | Yes | If granted | No | No |
| Employees | `EMPLOYEE:EDIT` | Edit employees | Yes | If granted | No | No |
| Employees | `EMPLOYEE:SALARY_VIEW` | See salaries | Yes | Yes | No | No |
| Investors | `INVESTOR:VIEW` | See investors | Yes (All) | Yes (All) | Yes (Team) | If granted (Own) |
| Investors | `INVESTOR:CREATE` | Create investors | Yes | Yes | Yes | If granted |
| Investors | `INVESTOR:EDIT` | Edit investors | Yes (All) | Yes (All) | Yes (Team) | If granted (Own) |
| Investors | `INVESTOR:DELETE` | Delete investors | Yes | Yes | No | No |
| Investments | `INVESTMENT:VIEW` | See investments | Yes (All) | Yes (All) | Yes (Team) | If granted (Own) |
| Investments | `INVESTMENT:CREATE` | Create investments | Yes | Yes | Yes | If granted |
| Investments | `INVESTMENT:EDIT` | Edit investments | Yes (All) | Yes (All) | Yes (Team) | If granted (Own) |
| Investments | `INVESTMENT:DELETE` | Cancel investments | Yes | Yes | No | No |
| Investments | `INVESTMENT:OVERRIDE_RETURN` | Change calculated return | Yes | Yes | No | No |
| Payouts | `PAYOUT:VIEW` | See payouts | Yes (All) | Yes (All) | Yes (Team) | If granted (Own) |
| Payouts | `PAYOUT:MARK_PAID` | Mark payouts paid | Yes | Yes | If granted | If granted |
| Cheques | `CHEQUE:VIEW` | See cheque register | Yes | Yes | No | No |
| Cheques | `CHEQUE:MANAGE` | Bank accounts and cheque books | Yes | Yes | No | No |
| Cheques | `CHEQUE:ISSUE` | Issue cheque leaves | Yes | Yes | No | No |
| Cheques | `CHEQUE:EDIT` | Change cheque status | Yes | Yes | No | No |
| Cheques | `CHEQUE:EXPORT` | Export cheque register | Yes | Yes | No | No |
| To-dos | `TASK:VIEW` | See to-dos | Yes (All) | Yes (All) | Yes (Team) | Yes (Own) |
| To-dos | `TASK:CREATE` | Create own to-dos | Yes | Yes | Yes | Yes |
| To-dos | `TASK:ASSIGN` | Assign to-dos to others | Yes (All) | Yes (All) | Yes (Team) | No |
| To-dos | `TASK:EDIT` | Update to-dos | Yes (All) | Yes (All) | Yes (Team) | Yes (Own) |
| Attendance | `ATTENDANCE:MARK` | Mark own attendance | Yes | Yes | Yes | Yes |
| Attendance | `ATTENDANCE:VIEW` | See attendance | Yes (All) | Yes (All) | Yes (Team) | Yes (Own) |
| Reports | `REPORT:VIEW` | See reports | Yes (All) | Yes (All) | Yes (Team) | No |
| Settings | `SETTINGS:VIEW` | See settings | Yes | Yes | No | No |
| Settings | `SETTINGS:EDIT` | Change settings and holidays | Yes | No | No | No |
| Activity log | `AUDIT:VIEW` | See activity log | Yes | No | No | No |
| Files | `FILE:UPLOAD` | Upload files | Yes | Yes | Yes | Yes |
| Files | `FILE:VIEW` | Open files | Yes | Yes | Yes | Yes |
| Privacy | `PII:VIEW` | See full Aadhaar / PAN / account numbers | Yes | Yes | No | No |
| Alerts | `NOTIFICATION:VIEW` | Receive and read alerts | Yes | Yes | Yes | Yes |

## Points to confirm

1. **"If granted" = allowed but unticked by default.** The PRD rule says a new user gets "all menus allowed by role, ticked by default". I read the "If granted" cells as allowed but starting unticked. If you want them ticked by default, it's a one-word change per row.
2. **Who can mark a payout paid?** PRD section 2 doesn't say. Draft: Admin and Super Admin by default. Managers and Employees only if granted.
3. **Picking the security cheque.** PRD says Managers and Employees have no access to "Bank accounts, cheque books". Draft: they get no cheque register menu. Choosing the security cheque while creating an investment comes under `INVESTMENT:CREATE`.
4. **Firm details** (name, address, logo, stamp, signature). PRD lists office location, timings, holidays and alert settings as Super Admin only. Draft: all settings are edited by the Super Admin only. Admin can view them.
5. **Reports.** Draft: Admin sees all, Manager sees their team, Employee none (their own attendance is under Attendance).
6. **Employee data scope for to-dos and attendance.** Draft: an Employee sees only their own.
