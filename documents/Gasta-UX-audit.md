# Gasta interaction audit

31 December 2026 · Unreleased changes following 0.20.5

## Scope and method

Reviewed the Android screen families, shared controls, guide and widget
entry points. Traced sheet hosts, dismissal callbacks, draft guards,
editor and review routes, action labels and icon descriptions. Checked
representative journeys on HOT 70 with synthetic records. This is a
source-level inventory with targeted device checks. It does not certify
every possible ledger state, screen size or screen reader interaction.

## Which window should stay open?

| Interaction | Decision | Reason |
| --- | --- | --- |
| Details → edit → review | Keep one sheet. Return one step on a downward swipe, handle tap, outside tap or Back. | The parent is still useful and a dismissed edit should leave it in view. |
| Sheet → temporary picker | Keep the form behind the picker. Finish selection as the child closes. | The field, scroll position and unsaved values belong to the form. |
| Options → separate task | Close the options when launching the task. Return to the page on exit. | Reopening a list of commands after cancelling a standalone task adds a step. |
| Scrollable sheet | Scroll the body to its top before pulling down. A short pull springs back. | Reading a long list should not accidentally dismiss it. |
| Unsaved edits | Ask before discarding the current draft. Leave it intact on Keep editing. | A gesture has the same consequences as an explicit exit. |
| Date, time, discard and system prompts | Keep their own dialog or system window. | A focused decision has a separate cancel path and may own the keyboard. |
| Yesterday’s summary | Keep a centered dialog with totals and a budget action. | History already contains the individual transactions. |

### Implementation map

- **App sheets.** The shared host in `design/Surfaces.kt` owns insets,
  the handle, guard and exit. `PanelStep` supplies the current content,
  return action and scroll identity. Use this path for a new child
  inside a workflow. The transition, drag and exit code already handles
  the movement. No additional animation timer is needed.
- **Existing examples.** Expense details, split payments, budget
  cancellation, account settings and transfer review use this pattern.
  Keep the pickers for accounts, categories, people and icons as children
  over the form. A linked receipt has its own interaction history.
- **Aligned in this change.** Bill edit and archive review, group expense
  edit, settlement from a list of pairs, older note entry removal, preset
  editing from details, History budget review, loan classification and
  schedule removal, and Analytics exact amounts → detail. A direct chart
  tap or a directly selected settlement pair skips the unused list.
- **Widgets.** The other Material sheet host is in
  `widget/FloatingExpense.kt`. It shares the exit and handle behavior.
  Keep its translucent activity, keyboard and launcher return path.
  Launcher widget layouts and configuration screens have separate
  lifecycles. They do not need another bottom sheet.
- **Other boundaries.** Keep standalone account, loan and group commands,
  the welcome guide, Android notification permission, folder and file
  pickers and whole-ledger replacement in their own flows.

## Destructive actions

Use a named header menu for occasional changes to a saved item. Keep
the consequence and a specific verb visible in the review. Color alone
cannot explain whether money moves.

| Surface | Result |
| --- | --- |
| Edit category | Category options contains Reclassify previous expenses, Archive and Delete. Save pending edits first. Existing history checks remain. |
| Expense and other receipts | Use Expense options or Transaction options. Undo payment, repayment, offset and settlement still show the financial impact. Routine same-day expense deletion retains its immediate Undo. Keep Go back beside Confirm, stacking for large text or longer cash instructions. |
| Bills | Bill options groups Edit and Archive. Archive now requires a review. Keep the primary payment action visible and respect earlier unpaid items. |
| Loans | Schedule options asks before removing future dates and shows the outstanding balance. Keep grouping, forgiveness and write-off decisions named and reviewed. |
| Group expenses and credits | Move removal beside Edit in the header menu where permitted. Preserve linked payment choices and member impact. Group archive remains reversible through Group options. |
| Money Notes | Keep Archive beside Edit and the confirmed trash action in the header. Older activity uses Entry options and a review. In-use contributions stay protected. |
| Account settings | Keep archive, restore and unused account removal in the management sheet. Show consequences and check account history before removal. |
| Presets | Keep the header trash action and its confirmation. Removing a pin only changes Quick Add placement. |
| Budget and recovery | Keep explicit cancel, restore and reset reviews. Retain blocked states, amount changes and backup warnings. |
| In-progress forms | Keep Remove source, Remove person, member and breakdown row controls near the draft row. Clearing a filter, amount or suggestion is local. Preserve immediate Undo for a just-recorded Quick Add. |

## Text and icons

| Area | Decision |
| --- | --- |
| Home, Manual Entry and Quick Add | Morph the existing close button into a handle. Keep the large restore target and accessible action. Label Save expense with the amount. Shorten empty search feedback. Keep the long-press review action available to accessibility services. |
| Budget, transfers and accounts | Center the labeled swap icon between From and To. Keep both fields visible. From offers Combine balances. To offers Use several accounts, New account and, for one account source, Outside Gasta. Pick one balance again to exit a split. Keep balance previews, exclusions, return-transfer warnings and carry-over amounts. |
| Activity, History and receipts | Remove the second category label below the purchase heading. Keep payment sources, personal share, date, account and correction consequences. Retain text for selected filters and reset actions. |
| Analytics and insights | Keep the five tab names and period controls. Swipes change one section at a time without changing the date. Shorten the empty People hint. Keep definitions, comparison periods and uncertainty on estimates. |
| Payments and loans | Use a chevron next to Left to pay with the accessible name View breakdown. The whole summary opens it. Keep pending counts, due rules and installment locks. Explain scheduling on new bills only. |
| Groups and notes | Shorten the balance sign explanation. Keep paid-by, share, owed and linked-transaction language where a symbol could imply the wrong direction. |
| Categories, presets and suggestions | Give menus the name of the item they affect. A check accepts a suggestion, an X dismisses it and a plus creates something. Keep a dedicated list of note suggestions tappable without per-row buttons. |
| Settings, appearance and reminders | Keep named appearance choices and a visual preview. Remove the reminder save action and extra pre-permission sheet. Retain the denied state, system settings route, notification privacy choice and timing limits. |
| Backups, personalization and first use | Retain privacy, unencrypted file and replacement warnings. Keep controls for personalization explicit. Update the guide for tab gestures, category actions and automatic reminder saving. |
| Widgets and shared controls | Keep spoken names for standalone icons and textual amounts. Keep Back, drag handles and taps available alongside gestures. Preserve clear loading, empty, unavailable, validation and retry states. |

## Verification

- All 272 unit tests passed. Debug and release lint reported no issues.
- The HOT 70 light and dark runs each passed 66 distinct test methods.
  Selected methods ran again after changes, including the Analytics
  swipe, category options and loan schedule checks. Permission testing
  included both responses to the Android notification prompt.
- The device checks covered draft protection, outside taps, cancelled
  drags, one-step Back, widget shortcuts, transfer balances, payment
  reversal, delayed reads, large forms and tab navigation. All financial
  scenarios used disposable records.
- Only the Debug preview was updated. The official ARM64 app stayed in
  place. The disposable app and its test runner were removed.

## Follow-up recommendations

1. Check discoverability of the swap arrows, reorder handles and balance
   visibility with first-time users and TalkBack. Consider short tooltips
   where the spoken action is helpful but the drawing is ambiguous.
2. In older linked records, consider moving **Unlink transaction** into
   Transaction options if it competes with the original receipt. Keep
   the explanation of whether the money movement remains.
3. Standardize the literal plus prefixes on Add member, Add source,
   Add expense and Pin preset with the shared plus artwork. Retain the
   verb and object when several creation actions share a screen.
4. Recheck long labels and large currency values at maximum text size
   on a narrower phone. Preserve the full action wording when wrapping
   is safer than replacing it with an unfamiliar icon.

## Loading and navigation review

### When to show progress

| Situation | Decision and reason |
| --- | --- |
| Money Notes archive, restore and pin, group archive and restore | Keep the current view until the write succeeds. Return through the existing navigation motion. A thin progress line appears after 200 ms for slower saves. Keep errors visible and prevent double submissions. Only verified flag changes can skip financial replay. |
| History, Analytics, Payments and Loans opening without data | Reserve three rows immediately, then show neutral placeholders after 160 ms. The pulse runs at most three times. Respect disabled animation and power saving. Give screen readers a loading label. Show the real empty state only after reading. |
| Day, month or filter changes, account statements, history searches and subsequent pages | Keep the last complete set of dates, amounts and rows together until the next set is ready. Use the delayed progress line and keep retry available. Never pair old figures with a newly selected period. |
| Account carousel | Keep the existing neighboring card previews and account-specific activity. Avoid blanking the card between swipes. Preserve the separate card-to-statement reveal. |
| Group activity, activity log and Analytics contribution receipts | Keep local status and retry. Consider delayed rows for a measured slow first list load. Avoid stacking a spinner and a progress line for the same request. |
| Account history checks, reminders, category reclassification, budget cancellation, closed-day allocations and spending insights | Keep a short description of what is being checked. Avoid showing controls that look usable before the checks finish. |
| Opening receipts, recorded payment lookup, loan offsets, group expense shares and linked payment details | Keep the status inside the sheet. Preserve the parent and return to it on dismissal. Keep optional form suggestions out of the critical path. |
| Creating, editing or deleting financial records, archiving accounts or categories | Keep the delayed saving dialog for longer writes. These operations may affect later balances or require validation. Acknowledge success only after the ledger accepts the change. |
| Backup, verification, restore and replacement | Keep explicit progress, operation names, safety checks and failure messages. File access can take an unpredictable amount of time. Avoid fake percentages. |
| App startup and widget setup | Keep startup feedback and retry if the ledger is unavailable. Keep the small setup indicator in the widget configuration window. Leave launcher widgets static. |

### Where motion helps

- Accounts and App Menu destinations rise slightly over Home. On Back,
  the outgoing page lowers as Home reappears. Settings and other Home
  shortcuts travel half as far in 160 ms. Dock launches take 220 ms.
  Both return in 150 ms. Deeper pages use their own timing.
- Keep directional slides for deeper pages and sibling swipes for tabs.
  Keep interactive Back tied to the gesture, including cancellation.
  Direct statement launches use a fade. A sheet launched over a parent
  supplies its own entrance so two surfaces do not move at once.
- Manual Entry and Quick Add share one animated dock. The handle grows
  back into the dock when switching tabs. Returning to Manual Entry
  leaves it expanded and keeps the draft.
- Keep the bird on Home and the existing opening sequence. If a long
  backup merits a reward, a small optional greeting after verification
  could work beside the success message. Never hold the result for it.
  Avoid moving the bird onto financial forms, error messages, routine
  list reads or screen transitions. Let an active flight finish once.

### What takes time on HOT 70

A Debug test opened each destination from Home, returned, then repeated
the circuit. The disposable ledger contained 751 entries, including 500
extra purchases on one day and 55 extra loans. Each run started with a
fresh ledger. The route probe read the day and loans four times before
navigating. The first visit measures the first UI opening in this test,
not a cold application or disk start.

- **Storage** — Reading the week's marks and decoding today's postings
  took 108–203 ms in the first matched baseline run. Loading loan history took
  26–43 ms. These include Kotlin work as well as database access. There
  was no evidence here that a new index or a schema change was needed.
- **Rendering** — History already uses a lazy list but reads all pages
  of the day for exact totals. On days with a full Home log (40 rows),
  opening the App Menu starts one background page of up to 500 entries
  unless Battery Saver is on. This can read an unused page if another
  destination is selected. Otherwise start on a direct History tap.
  Continue in batches of 250 from the last posting. Calculate the
  summary off the UI thread and avoid copying unfiltered lists. Reuse
  at most one completed day of up to 750 rows.
- **Refresh** — Payments and Loans can share the same loan history.
  Only reuse a result for the same dashboard. Invalidate on ledger
  changes, a new budget day or replacement, including an equal revision.
  Preserve the retry path for failed reads.
- **Frames** — Long frames also appeared on small lists and Back. A
  single query does not explain all stalls. Test clock synchronization,
  first composition and window rendering all contribute. Frame callbacks
  can cross action boundaries. The measurements do not isolate individual
  recompositions or predict signed Release frame rates.

A separate three-year Room test wrote 4,384 purchases, reopened Home
in 16 ms, aggregated 36 months in 906 ms, corrected the oldest purchase
in 948 ms and searched the full purchase history by category in 784 ms.
These are individual operations on test records. Large corrections
still need visible progress and full validation.

### HOT 70 navigation measurements

The table compares medians in milliseconds across three runs per build.
Each cell shows the baseline followed by the revised Debug build.
Timings start at the action and end when a target label appears and the
Compose test settles. They include test synchronization and animation.
Menu selection timings exclude opening the menu. On both builds
the test also explicitly waited for the menu to settle before selecting.
These are directional comparisons on one phone. Small differences can
come from device load and test timing.

| Destination | First opening | Repeat opening | First return Home | Repeat return Home |
| --- | ---: | ---: | ---: | ---: |
| Settings | 431 → 464 | 330 → 312 | 694 → 712 | 480 → 513 |
| Accounts | 679 → 712 | 429 → 414 | 697 → 744 | 497 → 511 |
| History | 778 → 723 | 559 → 479 | 629 → 644 | 497 → 479 |
| Analytics | 709 → 692 | 480 → 544 | 612 → 629 | 463 → 479 |
| Payments | 545 → 506 | 393 → 357 | 529 → 547 | 446 → 479 |
| Loans | 660 → 582 | 479 → 459 | 547 → 567 | 431 → 464 |
| Groups | 443 → 412 | 378 → 346 | 497 → 514 | 431 → 430 |
| Money Notes | 431 → 410 | 361 → 329 | 480 → 496 | 430 → 463 |

Opening the menu before History measured 370 → 373 ms on first use
and 256 → 254 ms on repeat. The first History read improved with one
page prepared while the menu was open. A tap-only trial took 873 ms
on its first History opening. Repeat Analytics was 64 ms slower in the
final comparison. Several Home returns also took longer to settle,
including the first return from Accounts (+47 ms). Keep these paths
on the list for Release profiling before tuning the motion again.

In Money Notes, Archive measured 730 → 366 ms and Restore 698 → 381 ms.
These include returning to the list. The original operation could replay
the entire ledger for a single flag. Preserving the journal while avoiding
that replay removed the need for a blocking spinner on these changes.

### Fresh launches and report reuse on HOT 70

These measurements compare the last preview (7c94076) with the
0.21.0 changes. Both builds used a separate test package with the same
751 synthetic entries, including 500 extra purchases in one day and
55 extra loans. The Release test used ARM64, R8 and resource shrinking
with the test identity and signature. Timing markers stayed out of
the personal Debug and signed Release APKs.

Each column shows the median in milliseconds before and after the
changes. Android reported the time to the initial frame for each cold
process start. Home measures from activity creation to the first draw
with the dashboard, which can still be behind the launch animation.
These two measurements start at different times. Other rows start
at the navigation callback and end at the first draw with the target
content, including recent activity for Accounts and totals for History.
They exclude opening the menu and do not wait for animations to settle.
The earlier navigation table used a different timing method.

| Destination | Debug first | Debug repeat | Release first | Release repeat |
| --- | ---: | ---: | ---: | ---: |
| Cold launch | 704 → 713 | — | 387 → 389 | — |
| Home content | 989 → 996 | — | 296 → 258 | — |
| Manual Entry | 424 → 429 | 199 → 218 | 132 → 120 | 59 → 65 |
| Accounts | 387 → 396 | 199 → 228 | 106 → 112 | 80 → 70 |
| Analytics | 497 → 358 | 357 → 107 | 140 → 95 | 100 → 35 |
| History | 292 → 296 | 303 → 313 | 103 → 103 | 86 → 87 |
| Loans | 174 → 151 | 71 → 70 | 57 → 50 | 23 → 23 |
| Payments | 83 → 85 | 64 → 63 | 31 → 31 | 25 → 28 |
| Groups | 88 → 93 | — | 29 → 32 | — |
| Money Notes | 81 → 83 | — | 30 → 25 | — |
| Settings | 79 → 85 | — | 36 → 33 | — |

After a fresh launch, the test opened the nine destinations in table
order, returning Home after each. It then repeated the first six in
the same process. Each column uses the first three complete runs.
An incomplete route was excluded whenever an expected draw was missing.
The phone was tested in light mode with separate functional checks in
dark mode. Small differences can reflect device load, installation
order and Android compilation. These samples cannot isolate the
effect of the bundled baseline profile.

The baseline Debug benchmark missed the first Analytics draw on attempts
two and four. Those runs were excluded, so the baseline may understate
long waits. All other configurations completed the first three routes.

**Where the time changed**

- First Analytics content arrived 139 ms sooner in Debug and 45 ms
  sooner in Release. On repeat the savings were 250 and 65 ms.
  Summary reads only the selected period and retains up to three
  reports until the dashboard changes. Spending comparisons still
  require the previous period on their first use.
- Accounts can show saved activity with the card and avoid a second
  read on return. The first draw still includes composing the deck
  and list. Repeat Accounts cost 29 ms more in Debug and 10 ms less
  in Release. First visits took 9 and 6 ms longer respectively.
  Repeat Manual Entry also took 19 and 6 ms longer. These samples
  show mixed results across the rest of the app.
- First Loans draws improved by 23 ms in Debug and 7 ms in Release.
  Payments follows Loans in this route, so it can reuse loan history
  in both versions. History and cold starts were close to baseline.
- Across each entire route, the median 95th-percentile frame duration
  reported by Android fell from 93 to 85 ms in Debug and from 32 to
  29 ms in Release. The median share of frames Android marked as
  janky rose from 0.94% to 1.11% in Debug and fell from 0.29% to
  0.14% in Release. These are whole-window measurements that include
  Home, menu animation and idle time between actions.

**Separate profile experiment**

The APK contains one DEX file. The build merged 67 app-owned rules
for launch, Home and commonly visited screens into the existing
baseline profile. No separate startup layout profile was added.

Android already reported `speed-profile` for the disposable Release
app after the matched tests. It then accepted the packaged profile
and completed a requested recompilation with the same setting.
Over three more complete routes, median cold start was 359 ms. Home
content measured 287 ms. First visits to Manual Entry, Accounts,
Analytics, History and Loans took 59, 60, 69, 80 and 32 ms. Repeat
visits took 46, 50, 26, 60 and 20 ms. The 95th-percentile frame
duration was 26 ms. Android could also use profiles learned on earlier
runs. No compilation commands were applied to either personal app.

A separate Debug stress test on the same phone wrote 4,384 purchases
across three years. Reading Home after reopening the database took
13 ms. Aggregating all 36 months took 1,005 ms, correcting the oldest
purchase 1,021 ms and searching all purchases by category 831 ms.
These are single operations on a different ledger. The full-history
cost remains relevant for large searches and corrections.
