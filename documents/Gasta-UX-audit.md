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
| Budget, transfers and accounts | Replace Reverse direction with opposing arrows beside To. Name the action for accessibility. Place Use several accounts in From and New account in To. Keep Use one source visible in split mode. Keep balance previews, exclusions, return-transfer warnings and carry-over amounts. |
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
