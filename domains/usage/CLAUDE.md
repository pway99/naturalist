# Usage Domain

The identification budget: an append-only `UsageEvent` log counted against editable
`UsageCounter` rules, plus the `UsageAlert`s raised when a global rule nears or meets its limit.

## Invariants

- **An alert's period names a window of its scope.** A `DAILY` alert's `period` is
  `daily-<yyyy-MM-dd>`, a `MONTHLY` one's is `monthly-<yyyy-MM>`: the UTC date or month the alert was
  raised in. `UsageWindows.alertPeriod` writes them, and `UsageAlert.invariants()` declares the pairing
  as `periodMatchesScope`. The period is part of the dedup key `(counter, scope, kind, period)`, so a
  period of the wrong shape would dedup against the wrong window.
- **An alert is emailed once, unless the email does not go out.** `UsageCommand.claimUnsentAlerts`
  marks each alert it returns `emailed=true`; the app's `AlertDispatchJob` emails them and gives a
  failed one back with `UsageCommand.releaseClaim`, so the next tick retries it. A release is a plain
  update of the stored alert, so no repository method or schema serves it alone.
