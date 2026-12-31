# Shared task handover

One task, one branch or worktree. Use the existing DECEMBER_ROADMAP.md IDs for product findings instead of creating a parallel issue registry. Update relevant existing research records, such as STEREOVISION_PROGRESS.md, only on the appropriate branch. Use a concise PR/issue comment or an authorized repository note for durable handover; never commit raw private evidence.

- Task / owner / scope and acceptance criteria
- Starting SHA, branch, PR and current HEAD
- Decisions and verified evidence (source paths/symbols, test names)
- Impact analysis: tools actually run, readiness, limitations or fallback
- Changed paths and rationale; competing explanations ruled out
- Exact test command and result; CI for current SHA, not older green runs
- Security/privacy, dependencies/licensing and regression status
- Physical device checks outstanding
- Next action and assigned agent; explicit blockers
- Merge, signing, APK and release status

Research handovers include hypothesis, baseline, one-variable treatment, fixtures and digests, measured quality/performance, adverse results, and accept/reject/defer with justification. Do not merge research or claim production/device verification on synthetic evidence. Record supported interfaces only; keep raw third-party binaries, captures and private logs outside this public repository.
