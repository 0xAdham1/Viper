# Changelog

## Unreleased — first-release preparation

- Stream attack combinations and runtime files; bound request and UI queues.
- Isolate run state, share rate limits across workers, and add pause/resume.
- Retain in-flight outcomes after Stop, attempted requests, errors, and attempt counts; no retries by default.
- Distinguish completed, failed, cancelled-before-send and uncertain results.
- Split configuration into Request, Payloads and Options; edit actual connection destination independently of Host.
- Batch table events, clear inspectors on selection changes, and export in background.
- Add editable metadata-based hide rules, active-rule removal, hidden counts and all/visible CSV snapshots.
- Add loopback fixtures, lifecycle and regression tests, performance probes and reproducible archive settings.
- Document unverified Burp checks, memory/storage limits and the missing license decision.
