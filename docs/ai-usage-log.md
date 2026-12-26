# AI usage log (requirement C11)

Tool: Claude (Anthropic). Record every important prompt and every case where the output was wrong or incomplete.

| # | Date | Prompt (short) | What the AI got wrong or left incomplete | How it was found | How it was fixed |
|---|------|----------------|-------------------------------------------|------------------|------------------|
| 1 | 2026-12-20 | Create the multi-module Maven skeleton | Used spring-boot-starter-web, which was renamed spring-boot-starter-webmvc in Spring Boot 4 | Checked the Spring Boot 4 release notes and migration guide | Replaced the starter name in head-office and branch-pos pom.xml |
| 2 | 2026-12 | Build the counter screen | After a sale the browser went to a ;jsessionid address and showed 404 | Running the app on the laptop | Set server.servlet.session.tracking-modes=cookie in both applications |
| 3 | 2026-12-26 | Add reports, returns and recall pages | The new pages had no styling and did not match the counter screen | Looking at the pages in the browser | Applied the counter screen style to the new pages |

Other key prompts:

- 2026-12-20: Asked for the domain model (pack hierarchy, batch states, FEFO strategy) for common-domain.
- 2026-12-20: Asked AI to build the operation log, offline sale, sync client, head-office ledger and system tests. AI wrote them; the tests were mutation-checked (breaking idempotency and the recall rule made them fail).
- 2026-12-21: Asked AI for the Spring layer (H2 store, REST sync, counter screen, head-office dashboard). AI could not run Spring or Maven in its own environment, so only the plain-Java parts were tested there; the Spring parts were checked against hand-written stubs and must be confirmed by running on the laptop.
