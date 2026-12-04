# Working with Claude Code on this project

## One-time setup
1. Install Claude Code and sign in (`claude` in a terminal).
2. Put this folder at e.g. `~/work/bhairavi`, then:
   `cd ~/work/bhairavi && git init && git add . && git commit -m "docs: PRD, TRD, CLAUDE.md"`
3. Create a private GitHub repo and push.
4. Start Claude Code in the repo root: `claude`. It reads `CLAUDE.md` automatically.

## How to run each session
- One session per task group (for example "Week 2: investors + ReturnCalculator").
- Start in plan mode (Shift+Tab), ask it to read the relevant PRD IDs and TRD sections,
  review the plan, then let it build.
- Ask it to run `./mvnw verify` and the web/mobile checks before you accept the work.
- Commit after each working step. Use `/clear` between unrelated tasks to keep context small.
- When Claude Code asks a business question, answer it and add the answer to the PRD/TRD.

## Prompt order (one file per week; Week 1 is ready)
| Week | Prompt | Focus |
| --- | --- | --- |
| 1 | week-01-foundation.md | Repo, CI, Docker, identity, audit, settings, web shell, mobile login |
| 2 | (ask Claude to draft from TRD week 2) | Investors, ReturnCalculator, numbering, investments, cheques |
| 3 | | Note PDF (Marathi), payouts + reminders, notifications, tasks + TAT, employees |
| 4 | | Attendance (mobile), reports, hardening, deploy to Lightsail |
| 5–7 | | R2: approvals, leave, visitors, wallet (port from FinDesk), import, dashboard |
| 8–11 | | R3: statements + AI, bill book, Tally, GST invoices, reports |

Tip: for the wallet in R2, point Claude Code at your FinDesk project
(`~/work/findesk-ai/src/features/wallet` and `docs/phase-2-plan.md`) and ask it to port the screens
and logic into `web/src/features/wallet` and the backend `wallet` module.
