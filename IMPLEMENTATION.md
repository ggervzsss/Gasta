# Gasta native redesign

Work on `main` started from a clean `da8a2d3061ff4930d43717729e2b3bcd745bb98f`.
Use `git log --reverse --oneline da8a2d3..HEAD` for the authoritative commit list.
The design workspace is the sibling `../Gasta-Design`. Open `Illustrations/index.html`
for interactions, `Gasta-Design.pdf` for the 14 sections and `Design-Audit.html`
for acceptance scenarios. The newer visuals supersede older styling in
[the handoff](HANDOFF.md). Preserve its P01–P16 capabilities and V01–V40 tests.

## Gasta 0.3.1

The Home budget card and the secondary setup sheets use the same form.
An amount typed here adds new cash. To use existing account funds, open
at zero or with carry-over and transfer from that account. Saving or
splitting leftovers uses an existing destination. Masked Home still
requires permission before showing balances. To restore a file, open
Settings → Backup & recovery → Restore from a file.

Date and time forms expose the calendar field immediately. The 4 AM
Manila boundary still applies. The parent sheet keeps its feedback slot
when a child picker takes focus.

The system launch window uses a transparent icon. The signature belongs
to the animated scene. Home keeps the wordmark, travelling mascot and
dock reflections running under sheets and the menu. Opening expense
entry, leaving Home, reduced motion and battery saver suspend the clock.
The dock blurs only its own footprint over scrollable Home activity.

## Gasta 0.3.0

The earlier checkpoints below describe the original design. In 0.3.0, Home and
the daily log show budget activity, spending, transfers, loans and payments.
Account openings stay in statements and History. Budget setup is a single
form. Ordinary edits save directly and simple same-day deletions offer Undo.
Older credits still reconcile, but the refund editors and revision lists
are retired. The underlying journal remains intact.

New .gasta exports use the unencrypted v2 envelope. A checksum detects
corruption, but anyone with the file can read or modify its contents,
including prior versions of deleted entries. Choose private folders and
restore only trusted files. Old v1 files require their original password.
Old daily schedules stay encrypted until the owner selects a folder in
Daily backup. New rollback files are encrypted with a device-protected
secret independent of the daily schedule. They do not survive uninstall.

## Checkpoints

| Phase | Reference folders and scope | Functional coverage | Audit IDs |
|---|---|---|---|
| 0 · design baseline | All 14 final folders and Quick-Add/02-row | P01–16 baseline | 01 design approved, implementation below |
| 1 · foundation verified | Illustrations and First-Launch artwork, typography, controls, surfaces and motion | Shared UI | 20 foundation |
| 2 · Home checkpoint | First-Launch, Home and App-Menu, identity, privacy and routes | P01, P15 | 18 |
| 3 · daily money checkpoint | Budget, Home-Actions and FAB, corrections and carry-overs | P02–07, P09 | 01, 02, 04–06 |
| 4 · accounts and history checkpoint | Accounts and History, statements, transfers and interest | P07–09 | 03, 07, 08 |
| 5 · shared money checkpoint | Loans, Payments, Groups and Money-Notes | P10–13 | 09–13 |
| 6 · reporting and recovery checkpoint | Analytics and Settings, reports, preferences, recovery and alerts | P06, P14–16 | 14–17 |
| 7 · release verified | All screens, connected verification, regressions, performance, accessibility and APKs | P01–16, V01–40 | 19–21 and recheck 01–18 |

## Implementation checks

- [x] 01 Protect reserves, inspect without posting, confirm shortfalls and undo.
- [x] 02 Recover drafts with original time, Manila day choice and stale balances.
- [x] 03 Share the transfer flow, prefill the source and return to the caller.
- [x] 04 Explain blocked cancellation, opening corrections and linked receipts.
- [x] 05 Reconcile late expenses against closed days and later allocations.
- [x] 06 Replace split funding and allocate refunds, including settled shares.
- [x] 07 Preserve archived statements and explain removal blockers.
- [x] 08 Reconcile interest credits against estimates and midnight balances.
- [x] 09 Pick and unlink a specific movement without reversing the original.
- [x] 10 Trace a split-funded installment to one reversible receipt.
- [x] 11 Confirm compatible loans before combining, including namesakes.
- [x] 12 Record dated group refunds separately from purchase corrections.
- [x] 13 Support pinned amount-first notes with optional portions and no personal posting.
- [x] 14 Verify backup, recovery, replacement and safe reset.
- [x] 15 Handle reminder permission, quiet hours, stale targets and drafts.
- [x] 16 Preview historical category changes and enforce the receipt limit.
- [x] 17 Separate principal, interest, gifts, losses and net refunds in reports.
- [x] 18 Separate temporary reveal from permanent unmasking.
- [x] 19 Preserve originating filters, position and receipt identity after a change.
- [x] 20 Verify both themes, accessibility, motion, privacy, IME and Back.
- [x] 21 Exercise stale, interrupted and duplicate submissions, recovery and Undo.

## Baseline evidence

- Debug assembly succeeded. Forced unit suites passed with 64 ledger, 10 storage and 12 app cases, zero skips or failures. Debug APK size was 46,825,393 bytes. No device was connected at baseline. Historical device runs in the handoff do not verify this redesign.
- Preserve exact cents and command validation in `:ledger`. Room schema 2 in `:storage` stores the cursor, intents, audit entries, activity, movements and dependency edges. Keep atomic writes, replay, backup compatibility and stale-command checks when changing models. Exercise old journals on upgrade.
- Navigation currently combines a Navigation 3 stack with transient panels and a draft overlay. The wallet routes to budget options, Quick Add posts at the current time, and menu entries differ from the six approved destinations. Keep navigation and draft state distinct. Retain receipt links across destinations.
- Current group shares divide the total across all members. Notes require portions. Account type lacks a provider identifier. These changes require backward-compatible defaults, replay checks and updated editors.
- Regression focus from HANDOFF lines 711–750 includes day boundaries, reserves and allocation (V03–07, V17–18, V22, V25–27, V39), borrowing, settlement and refunds (V09–11, V19, V21, V23–24, V28–34), reporting (V01, V08, V16, V35–38), statements (V02, V12), recovery, shortcuts, gestures, reminders and interruptions (V13–15, V20, V40).
- The approved reserve row is integrated in `FAB/07-final/fab.html#presets`. The unqualified FAB opens Manual Entry. Budget options uses one row. Shared reserve management is reachable from Budget, Home Actions, First Launch and the App Menu. The earlier approved originals are preserved in `../.gasta-design-history/before-phase0-da8a2d3.tar.gz`.
- Browser checks exercised all 14 destinations and the nine embedded destinations in both themes. Tested holding, keyboard inspection, shortfall, undo, editing, empty balances, custom purposes and reopening reserves. The 106-page reference has 14 linked sections. The offline package contains 38 files.

Phase 0 reference fingerprints (SHA-256)

- Combined PDF `9d11c642010c24e8ad386ddf139f2f86a122000cc1d3b922be0623e0d91ee686`
- Offline package `8638f4816c0deb220f4b863931b10cc940ac69c630e263f83ae27c0f7890fed6`

## Native foundation

- Phase 0 committed as `40ecb64`. Phase 1 artwork and catalog integration committed as `85e76a3`. The 57 catalog images and five bird and wallet variants are Android vector resources. The per-theme cache resolves app appearance independently of device appearance.
- Phase 1 shared controls unify primary buttons, amount fields and sheet presentation. Sheets retain the heading above independently scrollable content. Transaction rows distinguish signed outflows from neutral record-only amounts. The dock uses cached light and edge gradients as a lightweight glass treatment.
- Debug app and instrumentation APK assembly and the three unit test tasks succeeded. Compose warns about the controlled BasicTextField overload. Verify the replacement against decimal editing and caller-driven resets. Two instrumentation launches timed out before executing on the busy API 36 Google image. Repeat on a clean AOSP image and keep connected checks open until verified.

## Home and navigation

- Shared controls committed as `6412487`. On the isolated API 34 AOSP image, IllustrationsTest, SharedComponentsTest and AccessibleHomeTest passed on the Phase 1 build (3/3). No physical device was attached.
- Phase 2 launcher `9642525` and Home/navigation `bd51c07` build successfully. API 34 confirmed four passing tests (large text and menu, tap to skip, drawing day and night at four times, zero motion). ADB disconnected after the third dot. Android TestRunner recorded all four, zero failed and zero ignored. The earlier launch attempt during a concurrent build timed out before Compose attached.
- Flight uses native vectors and a shared animation clock. Source paths and timings come from First-Launch/05-final/artwork and Illustrations/bird-flight.js and bird-delivery.js. The logo, wallet and mascot use measured Home coordinates.
- The user switched all further device work to the wireless Infinix Note 12 (X670, API 33). The disposable emulator was shut down. On the Note 12, existing production, debug, debug test and rebuild packages must stay untouched. Build with `-PgastaDeviceFixture=true` and use `-e disposable GastaVerification` only on the separate `.verification` and `.verification.test` pair. Check the initial package list, verify the APK identity, avoid launcher entries and remove only this pair after testing. Normal debug and release IDs are unchanged.
- Flight `2fd88d6`, Home refinements `a83b51d`, temporary visibility `225cd44`, isolated device target `4bd8970`. Nine tests passed on the X670 in 22.589 seconds, including temporary reveal followed by backgrounding, hiding again on return, retaining form state, sliding to Analytics and releasing outside. Three rendering and menu checks passed again after correcting the clipped dock and early caption reveal. Inspect the 14 native captures in `../Gasta-Design/Android-Verification/Note12/Phase2-Refined/` alongside PDF pages 3–8, 14 and 33. The frames are timed Compose test captures from synthetic ledger data, not a speed measurement.
- Launcher and Home commits are `9642525` and `bd51c07`. The dock correction is `9b31aa1`. Budget opening calculations and year-boundary tests are in `b86a4d0`. Rewording retained the root and every file tree. The recovery bundle and old-to-new mapping are in `../.gasta-design-history/`.
- Home checkpoint includes opening a budget, creating an account from the funding picker and entering Restore directly. Startup errors have retry UI. See the final verification section for injected failures and startup measurements.
- OpeningJourneyTest passed in both themes on the X670. The synthetic ₱1,000 wallet retained ₱500 after funding ₱500. Backing out of review made no changes. Double-tapping and recreating the activity left exactly one funding command. See `../Gasta-Design/Android-Verification/Note12/Opening/` for the 14 captures, including keyboard and sheet positions. The first capture attempt saw only the activity behind the sheet. Guarded window capture after idle fixed this and revealed a total alignment issue.

## Daily budget and Home actions

- First launch and daily funding `72b720e`. After aligning review totals, both X670 runs passed again. TransactionLogTest also passed in light and dark. The fixture used a ₱500 opening, ₱40 decrease, ₱120 purchase and ₱65 transfer. The day retained ₱275, the Expenses filter survived receipt dismissal, and the masked log hid amounts. See `../Gasta-Design/Android-Verification/Note12/Activity/`. The receipt still needs the illustrated presentation on page 30.
- Home log `3f620c5`, daily cash summary `b5af3d3`, reserve plans `4d4087f`. ReserveJourneyTest passed in both themes, including opening details by long press without posting, confirming a ₱5 shortfall, Undo and spending ₱20 of a custom reserve with ₱80 available before and after. Native captures are under `../Gasta-Design/Android-Verification/Note12/Reserve/`. The original capture run was interrupted by device sleep. Later runs verified 12 images before the entry dock changes.
- DailyEntryTest passed after the Quick Add changes, including draft preservation, repeated taps and privacy. FirstDayTest passed after targeting the foreground create action and scrolling to the review action above the keyboard. Both EntryInteractionTest methods passed, including state restoration at 1.5× text size. Verify the updated dock, timestamp editor and all workflows together again during final acceptance.
- Set aside and Quick Add `2cb2660`, persistent dock and calculator `48d0701`. Verified CalculatorJourneyTest in light and dark on X670. The updated ReserveJourneyTest images include the expanded dock. See `../Gasta-Design/Android-Verification/Note12/Calculator/` and `Reserve/` alongside pages 37–42.
- Audit 02 covers saved source balances and time, 03:59 versus 04:00 Manila across New Year, strict local time entry and rejecting future dates. DraftReviewTest passed all three cases. On X670, DailyEntryTest confirmed changed-balance review before posting. TimePanelTest rejected a future date and restored the earlier minute. FirstDayTest and BackInterruptionTest passed together after updating the Clear action to use its spoken label. The year boundary uses a fixed instant and does not change the phone clock.
- Draft recovery `ee1312c` and transfer validation `48dfca5`. Audit 03 shares a sheet between Home, account statements and return transfers. MovementJourneyTest passed in both themes on the X670, covering increase, rejected decrease, corrected decrease, two funded sources, double tap, receipt and an outgoing transfer. The ledger finished with ₱365 available, ₱130 and ₱400 in the two accounts and zero spending. Compare `../Gasta-Design/Android-Verification/Note12/Movement/` to pages 25–28. Pending leftover allocation and replay also passed in MoneyMovementTest.
- Unified Home and account transfers `5e05470`. Audit 04 tests used a ₱20 wallet, ₱100 transfer, ₱15 return, ₱90 withdrawal and later ₱90 deposit. The cancellation was blocked by the earlier ₱70 shortfall. On both Note 12 themes the exact offending receipt opened, the return form required a time and amount, and dismissal preserved the cursor. See `../Gasta-Design/Android-Verification/Note12/Cancellation/`. CancellationTest also covers debts, refunds and reversal of only the affected receipts. Keep budget open was moved above the long activity list after inspecting the first captures.
- Blocked cancellation `cbc0501`. Audit 05 includes both dates when moving a purchase between closed days. RetimedPurchaseTest passed, including an incomplete correction that must leave the cursor unchanged. ClosedDayJourneyTest passed on both Note 12 themes with a missed ₱200 opening and a ₱40 fare against ₱100 previously assigned. See `../Gasta-Design/Android-Verification/Note12/ClosedDays/`. These isolated panel captures use a blank host and fixed dates in Room.
- Closed-day corrections `490d651`. Shared refund planning `01b592f`, receipt controls and revised funding `cc5f9b8`. On the X670 both RefundJourneyTest cases passed in each theme. A ₱100 shared purchase split ₱80 of returned money into ₱48 personal, ₱20 advanced and ₱12 contributed. The ₱20 cleared ₱5 still outstanding and created a ₱15 payable. A second Sam was owed ₱12. The first run used a no-op dismiss callback and timed out while reopening. The corrected run explicitly reopened the purchase, followed the refund back and confirmed ₱20 still refundable. See `../Gasta-Design/Android-Verification/Note12/Refunds/` against page 30. The shared case adds rows for funding, contributors and repayments.
- Edit first regression `ffb26b5`. QuickEditTest on the X670 kept the chosen minute, showed the price change, rejected a ₱1 shortage and used the reserve for the revised fare. ReservePlanTest covers deletion and reusing a preset name. FirstDayTest, TransactionLogTest and CancellationJourneyTest passed again with the new receipt. The unit reports show 79 ledger, 10 storage and 17 app cases, zero failures or skips.
- The daily money checkpoint covers the workflows above. History-specific movement editing, cross-screen return state, additional failure injection and final screenshot verification remain in the later checkpoints. No signed build or full regression pass is implied by this checkpoint.

## Accounts and History

- Daily money checkpoint `7ac14bc`. Account identity `802c92d`, cards and account lifecycle `513acf9`, bank estimates and reconciliation `d5d460c`. Historical movement totals and allocation rules `f29df61` passed the ledger suite including three HistoricalMoneyTest cases.
- AccountIdentityTest verifies old record encoding, provider preservation on replay, nicknames and archive state. AccountsJourneyTest passed all five cases in each Note 12 theme. It covered previous and next looping, a swipe, masking, simple view, reopening the selected GCash statement from View all, saving a ₱250 MariBank account, archive and restore, removal blockers and removal of an unused account. A filtered withdrawal retained ₱975 after a later deposit brought the account to ₱985. See the 26 images in `../Gasta-Design/Android-Verification/Note12/Accounts/` against pages 47–53. The first test matched a background Cash label, then an early screenshot caught an empty field. Returning to card view and awaiting the entered amount fixed both checks.
- InterestJourneyTest passed all three cases per theme. The account received ₱0.99 against a ₱1 estimate, or zero when the existing deposit was selected. Validation, pause and resume passed. See six images in `../Gasta-Design/Android-Verification/Note12/Interest/`. InterestTest separately covers Manila midnight and leap days. FirstDayTest, MovementJourneyTest and OpeningJourneyTest passed on the updated account UI. Removed the isolated device packages and verified the original package list after this batch.
- History `691b7fc`, movement corrections `92be484`, reserve correction `54cb47c` and account-only days `53bd51c`. HistoryJourneyTest passed four cases, MovementCorrectionTest two and RefundJourneyTest three per theme on the Note 12. A December budget decrease reduced savings from ₱80 to ₱65 with today's ₱390 untouched. Moving a ₱60 carry preserved its source. A ₱20 → ₱24 transfer edit retained both versions. The first return from review lost the amount. Moving the state holder inside the sheet fixed it for transfers and expenses.
- Compare the 16 History images with pages 62–70, six MovementCorrections images and the two Refunds/shortfall images in `../Gasta-Design/Android-Verification/Note12/`. The revised ₱65 lunch consumed the original ₱50 hold and required approval for ₱15. FirstDayTest and TransactionLogTest passed after the editor change. The isolated assemblies and all three unit tasks passed.
- Phase 4 checkpoint covers Accounts, History and corrections. Cross-screen return and scroll retention, category history and final verification remain open under findings 16, 19–21. The device fixture remains in use for the shared-money tests.

## Shared money and notes

- Phase 4 checkpoint `3bfeed7`. Finding 09 `429a2dd` uses a single paged query for available and previously linked transfers. Both PaymentLinkTest cases passed per theme. Linking and unlinking the chosen ₱50 debit left ₱350 available and ₱200 outstanding. Undoing a new group credit restored the member’s ₱50 share and reduced cash to ₱500. Compare the eight Note 12 PaymentLinks images. SecondaryFlowTest passed all five cases before the loan changes.
- Installment allocation `cf8a074`, finding 11 `651f5b4`. Both LoansJourneyTest cases passed per theme, including two of three identical names, explicit review, oldest-first principal, individual receipts after separation, a weekly ₱3,000 loan and undoing ₱1,000. New captures wait for Individual loans after a first capture caught the list. Both themes passed again. Compare the Loans folder with pages 54–61.
- Variable billing cycles `2331e62`, finding 10 `01f982e`. Both PaymentJourneyTest cases passed per theme. The same ₱40 and ₱60 receipts opened across both screens and reversing the ₱60 preserved the earlier ₱40. A ₱175.50 bill used two sources and left February unpriced. Undo restored the exact cash and account balances. A test first matched both Set amount controls. The sheet now says Set bill amount. SecondaryFlowTest passed all five cases after the Payments changes. Compare the 16 Payments images with pages 79–86.
- Group shares and merchant returns `1ceca4d`. Four GroupSharesTest cases cover included and excluded members, exact amounts, reversal after settlement, unique personal refund links, legacy rounding and later membership changes.

- Group workflow `a42a12a`. All three GroupsJourneyTest cases passed in both Note 12 themes, including a rejected ₱440 split of ₱450, accepting ₱200 + ₱150 + ₱100 and a ₱30 return after settlement creating a ₱15 payable. Linking a ₱15 personal refund did not duplicate the credit. See the 16 Groups images against pages 87–94.
- Money Notes `8b26291` covers finding 13. Both MoneyNotesTest cases passed, including the old sheet format and zero spending. The first NoteJourneyTest received unexpected keyboard input while saving the amount. Removed both temporary packages and verified the original package list. The later idle-device results follow.

- On the idle Note 12, NoteJourneyTest passed both themes, including a ₱1,800 note split ₱600 and ₱1,200, pinning, search and masking with zero spending. PaymentJourneyTest passed both cases per theme again after the summary alignment. SecondaryFlowTest passed all five cases including archive, restore and delete. Compare the MoneyNotes images with pages 95–99. The comparison identified missing initials and an archive icon for the final polish.

## Analytics, preferences and recovery

- Shared money evidence `2562b4c`. Report accounting `ecfa66a`, shared controls `85afee4`, Settings `ea3e38f` and Analytics `3d4bc36`. ReportDetails tests distinguish net refunds, principal, interest, gifts, losses and budget movements. The first budget test incorrectly separated the opening from its funding claim. It now posts one valid operation.
- Category changes `cb9abf4` retain the affected receipt IDs for History. Recovery `f336cb3` checks the saved backup before reporting success. Reminders `4863141` handle access, already-paid items and open drafts. The isolated build and 130 unit cases passed across ledger (97), storage (10) and app (23).
- On the Note 12 the earlier Settings build passed DeviceJournalTest, DeviceRecoveryTest, FinancialRecoveryTest and LongHistoryTest (six cases, 132.352 s). For 4,384 synthetic purchases, writing took 27,924 ms, reopening and reading Home 7 ms, aggregating 36 months 934 ms and correcting the earliest purchase 819 ms. These single-run timings include an active device. Both isolated packages were removed.

- On the Note 12, SettingsJourneyTest passed in both themes after a terminated dark run was repeated. The revised spacing, theme indicator, paired 24-hour fields and type previews passed again (`757f485`). Payments passed again after alignment (`7058854`). Compare Settings and Payments captures with pages 100–106 and 79–86.
- Finding 17. AnalyticsJourneyTest passed twice per theme. Verify the displayed ₱90 December purchase, ₱30 January refund, ₱60 net week, zero tracked days, linked loan receipts and distinctions between principal, interest, gifts and losses. The original annual capture caught loading. Capturing the Compose root after chart layout (`33a71ac`) produced the completed report. Compare Analytics images with pages 71–78.
- Finding 16. ReclassifyTest passed both cases per theme after using the fixed Keep editing action directly (`d9dc56f`). A stale batch required a new preview. A two-receipt change opened only those receipts and preserved ₱23 of spending. An empty range and 101 matches posted nothing. See CategoryChanges.
- Findings 14–15. RecoveryJourneyTest passed in both themes. A wrong passphrase and a cancelled replacement preserved the empty ledger. Restoring the verified copy recovered ₱1,448 in holdings and ₱52 spending, with two recovery copies after reset and replacement. ReminderJourneyTest passed both themes for timing, quiet hours and declining the pre-prompt. Separate Android permission results are recorded below.

## Verification and release

The reporting and recovery checkpoint is `00a63f0`. Earlier pending checks below are superseded by the later device results.

- Shared money checkpoint `5ca0488`. Finding 19 `a1f8b3b` and finding 21 `02915ba` passed both ReceiptOriginTest and SaveRecoveryTest on the Note 12. One bill among 155 purchases retained both revisions across Home, account reads, Analytics, History and a paid notification. A paused double-tap, pre-write exception, lost response after commit and reopen retained one ₱100 posting.
- Finding 20 `297eb8f`. A compact 320 dp layout with 2× text passed the calculator and Home checks. Keyboard testing required switching the fixture to keyboard input mode before requesting focus. Temporary amount visibility, reduced motion, menu alternatives, both launch themes and mixed plan recreation passed. Recents snapshots are disabled in MainActivity. Accessibility semantics were exercised without changing device accessibility settings.
- Rendering probe `b9fefc9` found slow launch frames in the debug fixture with the device animator scale at 0.5×. A compile command returned success but Android subsequently reported verify rather than speed. One repeat stalled during synthetic scrolling and was stopped. Keep these measurements separate from release timing. The original storage debug lint task passed, but app lint was interrupted.

### Regression map

The P rows in the checkpoint table identify the screens. These are the corresponding handoff scenarios and the main executable checks. A scenario can span a JVM rule, a storage test and a device journey. The map is for traceability, not a claim that every permutation was driven manually.

| Handoff | Evidence |
|---|---|
| V01–02, V08, V12, V16 | ReportsTest, JournalTest, DeviceJournalTest, InterestTest, RollbackMatrixTest, LongHistoryTest, AccountsJourneyTest and AnalyticsJourneyTest |
| V03–07, V17, V22, V25–27, V39 | ClosedDayTest, CorrectionBoundaryTest, JournalTest, ReconciliationTest, BudgetTimeTest, TravelTest, ReserveJourneyTest, ClosedDayJourneyTest and MovementCorrectionTest |
| V09–11, V34 | MoneyTest, BillsTest, SharingTest, SecondaryFlowTest, PaymentJourneyTest, GroupsJourneyTest and NoteJourneyTest |
| V13, V20 | LedgerBackupsTest, FolderAccessTest, BackupAttemptTest, DeliveryTest, ReminderJourneyTest, RecoveryJourneyTest and ReceiptOriginTest |
| V14–15, V18, V40 | EntryInteractionTest, DailyEntryTest, InterruptedDraftTest, SaveRecoveryTest, ProcessBoundaryTest, BackInterruptionTest, FinancialRecoveryTest and DeviceJournalTest |
| V19, V21, V23–24, V28–33 | LoanTest, ReportsTest, FinancialRecoveryTest, RefundJourneyTest, LoansJourneyTest and PaymentLinkTest |
| V35–38 | ReportsTest and AnalyticsJourneyTest |

- Storage `a1d814c`. Following intentional termination immediately before and after the Room commit, a third process passed the retry and single-post assertions. The other ten storage checks passed in 176.605 seconds. The temporary storage instrument was removed.
- Folder access `817e605`. Android granted access only to an empty test folder. After the persisted grant was released, retry and failure preserved the original bytes and last verification time. A second delivery succeeded after access returned. The fixture released access and both encrypted test files and the test directory were removed.

### Native screen review

- Use [the device gallery](../Gasta-Design/Android-Verification/index.html) or its [61-page PDF](../Gasta-Design/Android-Verification/Gasta-Android.pdf) for 30 paired workflows. 240 placements reference 234 distinct synthetic Note 12 screenshots from successive checkpoints. The gallery links to approved pages in the 106-page PDF. Each of the 21 original audit items links to an Android example. Dates, records, status bars, keyboard and Android system surfaces can differ from the prototypes.
- The 275-entry offline package keeps the original 37 unaffected files byte-identical, replaces the audit and includes both PDFs, the device gallery and its images. Verified CRCs, linked image paths, PDF destinations and page count. Recovery copies in `../.gasta-design-history` include `offline-before-android-review.zip`, `before-android-review.html` and `Android-review-a3dcd02.tar.gz`.
- Refreshed the Activity and Cancellation sequences with eight captures from build 9. The original set and package are in `../.gasta-design-history/before-final-receipts`. Compared two Home runs, with 12 identical images out of 14. The other two had small differences around pressed controls in the hidden state. The updated gallery PDF has SHA-256 `a247a3e1a0ac4add6de8debf8265b10f3314b544add35f0621c68de2b73adf85`. The offline package has SHA-256 `f338872885172d1380d69559c973c0b77aa7ca3d8b52891ba4fe8bf114b40e8b`.
- Date selection `21f6659` and notes `d8a1d02`. A real tap moved the February 2028 selection from 28 to 29. The repeatable test enters February 29, confirms the picker and verifies persistence. Drafts `6148116` checks repeated taps against ₱500, ₱485 and ₱400. Reminder permission `fee7774` checks actual Android denial in each theme. The app kept the selected topics and 21:00–07:00 quiet hours.
- Upgrade `c447340`. Install one opt-in APK over another with data intact. The original purchase, earlier version, ₱500 transfer, ₱420 remaining and ₱920 holdings agreed across reads. This did not upgrade the owner's signed installation.
- Startup fault `66077a5`. Retry restored the live Room observer after the first read threw. A subsequent direct Room write updated the balance to ₱123.45. No ledger reset or second write. Both themes passed.
- Architecture review `9fedce4`, `a3dcd02`. Production Kotlin totals 118 app, 31 ledger and seven storage files. Largest app files are Navigation (302 lines), QuickPanel (296) and EntryOverlay (285). Largest ledger and storage files are 209 and 221 lines. No new runtime dependency. Exact amounts and allocation checks stay in ledger, Room and encrypted files in storage. Chart height and progress fractions are visual ratios only. Removed eleven unused vectors. Reused the shared budget accessibility label and avoided a second measurement for every activity amount.

### Display measurements

Use `-PgastaDeviceFixture=true -PgastaProfile=true` for the non-debuggable, unminified measurement target `0d4d087`. Android reported speed compilation. The phone used its existing 0.5× animator setting. The synthetic host launches Home with 40 purchases, then performs six scrolls and six card swipes. Window FrameMetrics measures total frame durations, which can overlap. These are observations on one phone, not signed release guarantees.

| Probe | First flight frame | Host to Home | Flight frames late | Home scroll p50 / p95 | Cards p50 / p95 |
|---|---|---|---|---|---|
| Before row and clock changes | 544 ms | 1,611 ms | 20/28 | 37 / 64 ms | 22 / 61 ms |
| New layout and flight clock | 523 ms | 1,874 ms | 34/41 | 24 / 61 ms | 22 / 54 ms |
| Repeat | 378 ms | 1,801 ms | 47/65 | 37 / 65 ms | 21 / 59 ms |

- The first display frame now precedes flight progress. More flight frames were sampled at the cost of a longer measured transition. Skipping and zero-motion launch still work. First frames are excluded from the deadline counts. Home scroll missed 95/252 and 140/261 deadlines, cards 80/248 and 73/259. There is visible risk of judder. The runs do not establish a sustained frame rate improvement.
- The two updated probes showed two outer Home compositions including arrival, none added during scroll, and zero static frames over one second. Process PSS ranged from 96,232 to 165,752 KiB. Android activity launch events for the previous non-debuggable upgrade and Back tests were 417 ms and 133 ms. They measure Activity display with instrumentation, not database restoration or a signed cold boot.

### Final regression runs

- 130 JVM tests passed across 39 suites with zero errors, failures or skips. The ledger has 97 tests, storage has 10 and the app has 23. The baseline was 86. These totals exclude instrumentation and repeated theme runs.
- The Note 12 completed 11 storage scenarios including the three-process write test. In the app's long-history test, inserting 4,384 synthetic purchases took 23,985 ms. Reopening Home took 33 ms, 36 monthly summaries took 951 ms and correcting the oldest purchase took 789 ms. These are single-run measurements on the test installation.
- For an update test, start FirstDayTest on a fresh fixture. Reinstall the same fixture with data retained, then run UpgradeTest and BackInterruptionTest. For cancellation, the transaction log and reminder entry, give each test an empty fixture. Funding the budget before the first two broke their starting assumption in a combined run. Both then passed separately in light and dark. After a timeout in a grouped run, all five SecondaryFlowTest cases passed on fresh light and dark fixtures.
- Compare [the design reference](../Gasta-Design/Gasta-Design.pdf) with [the Android gallery](../Gasta-Design/Android-Verification/index.html). The gallery includes both full-app captures and isolated panels with synthetic dates and balances. Neither those comparisons nor the regression map guarantee pixel identity across Android versions, font settings or screen sizes.
- All 80 app instrumentation tests in 50 classes have passing Note 12 reports across the isolated runs. This count includes separate permission, rendering and folder checks. Most ran on the version 9 fixture. The non-debuggable rendering run used the post-optimization source before the version bump.
- Reminder delivery `486ad43` passed twice. A one-shot PendingIntent delivered while entering ₱73 waited for closure, opened Analytics, and preserved the saved draft and ledger cursor. This does not measure overnight reminder delivery or backup scheduling under vendor battery restrictions.
- Accessibility `ae928a7` passed with Android automation alone and again with TalkBack bound and touch exploration enabled. The test checked entry points, focused controls, masked labels and all six menu destinations. The test did not assess spoken pronunciation or cover every screen with TalkBack. Verified the original service list and both accessibility flags afterward. The temporary app and instrument were removed and the original Gasta package list matched. Production, debug, debug test and rebuild installations were left intact.

### Gasta 0.2.0 · version code 9

The signed APK embeds revision `6b88e906116a38ead291f945cd2e6a425e23f1b8`. Compared the signed packages before and after committing the version. The app payload matched apart from the revision metadata and signatures. Chose a minor release for the redesign after 0.1.7 (8). The app ID, production signing identity, database version and permission set are unchanged. The new builds and their predecessors are kept under the ignored `dist` folder. This release is ready for owner evaluation. It was not installed over a daily ledger.

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| [Gasta](dist/Gasta-0.2.0-9.apk) | 10,086,865 | `624aba2474c0ce8f8ec37295dc7b24750c25e498f83bcc2e16d05200f15d6a63` |
| [Gasta Debug](dist/development/Gasta-Debug-0.2.0-9.apk) | 49,484,966 | `87e903a7e15fc21c68033ae3bf0aa6884828fe81c23a8e119a4bd504c07e87cb` |

- Offline Gradle tasks covered release and debug assembly, both Android test APKs, all three local test suites, and app and storage lint for both variants. The isolated app tests explicitly opt in to a different Android package. Never direct a destructive connected suite at the ordinary debug or release IDs.
- Android Build Tools 36.0.0 verified the release v3 and debug v2 certificates against the previous fingerprints, both launcher identities and ZIP alignment. Both archives passed CRC checks. The 12 native libraries in each were identical to 0.1.7. Each 64-bit library's load segments support 16 KiB alignment. Neither APK requests INTERNET. System backup is disabled. The signed production APK and matching R8 mapping are archived privately in `~/.local/share/gasta-release-archive/9/`.
- Storage lint reported no issues. App lint reported zero errors and 26 warnings per variant. Nineteen concern vector dimensions for full illustrations, including flight layers whose intrinsic sizes determine placement. The animation caches rasterized layers at a capped density. The remaining warnings cover target SDK 36, four Compose naming or parameter conventions and two optional KTX substitutions. Kotlin also flagged the value-based BasicTextField overload. Kept its synchronous editing contract for caller-driven changes and resets. No new warning suppressions.
- The signed APK is 853,308 bytes larger than 0.1.7. The main performance concern is the rate of missed deadlines during launch and movement on the Note 12. See the measurements above. This evidence covers one physical device and separate builds for UI verification, rendering and distribution.

### Commit index

The original `da8a2d3` is unchanged. This index lists the work through the packaged source revision. The local commit containing this index is the release checkpoint. Use `git log -1 --format='%h %s' --grep='Gasta 0.2.0'` to resolve it.

<details>
<summary>Implementation commits in chronological order</summary>

- `40ecb64` docs(design): map approved screens to the implementation and test plan
- `85e76a3` feat(design): centralize Gasta illustrations and the bird mascot
- `6412487` feat(ui): share typography, controls and transaction styling
- `9642525` feat(launcher): adopt the bird across adaptive and themed icons
- `bd51c07` feat(home): connect the daily budget, entry dock and app menu
- `2fd88d6` feat(launch): animate the bird and wallet into the Home layout
- `a83b51d` fix(home): improve empty-state readability and menu selection
- `225cd44` feat(privacy): limit temporary amount visibility to the current task
- `4bd8970` test(android): isolate on-device verification from existing installs
- `9b31aa1` fix(launch): keep the full dock visible during wallet delivery
- `b86a4d0` feat(ledger): preview savings and funding before opening a budget
- `765733f` docs(progress): refresh revision links after rewording the redesign history
- `72b720e` feat(budget): guide first-time setup and review daily funding
- `3f620c5` feat(home): filter daily transactions and revisit receipts in place
- `b5af3d3` feat(ledger): separate daily cash movements from personal spending
- `4d4087f` feat(ledger): quote spending against custom and linked reserves
- `2cb2660` feat(quick-add): spend set-aside money before using available cash
- `48d0701` feat(entry): edit expense calculations and keep the dock within reach
- `ee1312c` feat(entry): review interrupted drafts across budget days
- `48dfca5` feat(ledger): validate transfers before funding a daily budget
- `5e05470` feat(transfers): review money movements from Home and Accounts
- `cbc0501` feat(budget): trace blocked cancellations to the affected receipts
- `490d651` feat(history): reconcile both dates when moving a closed-day purchase
- `01b592f` fix(refunds): allocate shared refunds against the remaining amounts
- `cc5f9b8` feat(receipts): review shared refunds and trace the original purchase
- `ffb26b5` test(quick-add): keep the chosen minute when reviewing a repriced preset
- `7ac14bc` docs(budget): record daily spending and correction verification
- `802c92d` feat(accounts): retain the institution independently of the nickname
- `513acf9` feat(accounts): browse provider cards and preserve account statements
- `d5d460c` feat(interest): reconcile estimated earnings against bank credits
- `f29df61` feat(ledger): reconcile historical budget movements and daily totals
- `9cd25b8` docs(accounts): record statement and interest verification
- `691b7fc` feat(history): browse budget weeks and search across dates
- `92be484` feat(receipts): correct transfers and redirect carried balances
- `54cb47c` fix(receipts): account for reserved cash when correcting a purchase
- `53bd51c` fix(history): open the current budget from account-only activity
- `3bfeed7` docs(history): record account and correction verification
- `429a2dd` feat(payments): distinguish recorded transfers and preview unlinking
- `cf8a074` feat(ledger): trace installment principal to payment receipts
- `651f5b4` feat(loans): review namesakes before combining repayments
- `2331e62` feat(bills): keep variable amounts scoped to one due date
- `01f982e` feat(payments): share installment receipts across Loans and Payments
- `1ceca4d` feat(groups): retain participant shares and dated merchant refunds
- `a42a12a` feat(groups): split individual expenses and review settlement changes
- `8b26291` feat(notes): save standalone amounts and optional contributions
- `ecfa66a` feat(ledger): reconcile budget and loan reporting with receipts
- `85afee4` refactor(design): share activity controls and date formatting
- `ea3e38f` feat(settings): organize appearance, presets and interaction feedback
- `3d4bc36` feat(analytics): trace spending, budget use and loan amounts to receipts
- `cb9abf4` feat(categories): review historical changes and reopen affected receipts
- `f336cb3` feat(recovery): verify local backups and guide ledger replacement
- `4863141` feat(reminders): explain notification access and resolve due items
- `2562b4c` docs(shared-money): record payment and settlement regression results
- `a7c5df7` docs(verification): trace reporting and recovery checks to their builds
- `a1f8b3b` fix(activity): retain receipt pages and scroll position across corrections
- `02915ba` fix(saves): verify ambiguous writes before offering another attempt
- `5ca0488` docs(shared-money): confirm note isolation and payment reversals
- `b9fefc9` test(rendering): measure splash, ledger scrolling and card swipes
- `d9dc56f` test(categories): exercise cancellation from the pinned review action
- `297eb8f` fix(accessibility): keep large amounts readable and protect task previews
- `33a71ac` test(analytics): capture the annual chart after the report is ready
- `757f485` fix(settings): align preference spacing and theme controls with the design
- `7058854` fix(payments): align filters with the first due group and clarify month selection
- `00a63f0` test(recovery): verify restore previews and report consistency
- `a1d814c` test(storage): exercise interrupted writes across Note 12 processes
- `817e605` test(backups): document the isolated folder permission check
- `c447340` test(upgrade): follow the pinned preset view after reinstalling
- `21f6659` feat(dates): choose transaction and due dates from a shared calendar
- `d8a1d02` feat(notes): review target dates and contributions in the editor
- `fee7774` test(reminders): check notification denial on a physical device
- `6148116` test(entry): follow drafts through balance changes and double taps
- `0d4d087` test(performance): sample non-debuggable rendering on the Note 12
- `66077a5` fix(startup): resume live ledger updates after a failed opening read
- `9fedce4` refactor(design): remove unused category glyphs and reuse the budget label
- `a3dcd02` perf(home): measure activity amounts once and reuse flight artwork
- `c5f22ae` docs(verification): link Android captures to the audit and regression map
- `486ad43` test(reminders): preserve an unfinished expense across a reminder tap
- `ae928a7` test(accessibility): verify Home privacy and menu actions through Android
- `6b88e90` chore(build): advance the Android version for the redesigned app

</details>

## Bank cards after 0.2.0

Classic's `data/Accounts.kt` has 14 categories. Gasta now covers its ten banks,
two e-wallets, Cash Savings (Cash wallet) and Other (Other bank or Other e-wallet).
The picker shows full bank names to distinguish abbreviations. The issuer controls
the face, thumbnail and statement colors. The nickname remains independent.

Each issuer gets one representative illustration, even where several networks
or editions exist. The colors below are Gasta choices for the statement header
and actions. They are approximate and do not specify official brand colors.
The network marks are decorative. The app stores no card credentials and
downloads no artwork. Portrait faces rotate counterclockwise as a unit.

| Issuer and reference | Illustrated face | Statement gradient | Light / dark action |
|---|---|---|---|
| [BDO](https://www.bdo.com.ph/personal/cards/debit-card) | Blue Mastercard with a yellow O | #032565 → #005CBF | #0048A0 / #FFCF54 |
| [BPI](https://www.bpi.com.ph/about-bpi/sustainability/sustainable-with-you/products-and-services/redesigned-bpi-debit-mastercard) | Red woven Debit Mastercard, rotated | #780C26 → #BD172A | #AD1229 / #FFB1B8 |
| [CIMB Bank](https://www.cimbbank.com.ph/en/products/save/fast-plus.html) | Crimson Fast Plus Visa with chevrons | #520D26 → #A40A2A | #930825 / #FF9F99 |
| [GoTyme](https://www.gotyme.com.ph/payments) | Charcoal and turquoise Visa, rotated | #0C202C → #005056 | #007276 / #42E3DD |
| [LANDBANK](https://landbank.com/personal/personal-cards/personal-landbank-visa-debit-card-lvdc) | Green Easy Save Visa | #005432 → #38821C | #136D2D / #BEF39A |
| [MariBank](https://www.maribank.ph/help-center/article/10219) | Orange numberless card, rotated | #AE3500 → #CA4806 | #B73603 / #FFB48B |
| [Metrobank](https://www.metrobank.com.ph/articles/mc-shop-anywhere) | Blue Prime Debit Mastercard with cyan curves | #002856 → #0063A6 | #004990 / #8DDCFF |
| [PNB](https://www.pnb.com.ph/wp-content/uploads/docs/PNB_Debit_Card_Terms_and_Conditions.pdf) | Turquoise Debit Mastercard based on an [earlier savings card](https://thepinoyofw.com/pnb-ofw-savings-account/) | #062D5F → #006B78 | #006677 / #7AE5DF |
| [Security Bank](https://www.securitybank.com/personal/accounts/debit-card/) | Blue and white Debit Mastercard with a lime accent | #003C69 → #005F89 | #004D83 / #B8E782 |
| [UnionBank](https://www.unionbankph.com/sites/default/files/2023-10/Visa%20Classic%20KV.jpg) | Orange Classic Visa | #812600 → #B44705 | #A63E00 / #FFB785 |
| [GCash](https://help.gcash.com/hc/en-us/articles/21907534783769-GCash-Card-FAQs) | Blue Visa, rotated | #001654 → #064DC2 | #055CCA / #88CAFF |
| [Maya](https://www.maya.ph/pay-maya-card) | Black Visa, green statement | #111918 → #143F32 | #00734B / #56F1AD |

[CIMB's advisory](https://www.cimbbank.com.ph/en/help-and-support/customer-advisories/2026/update-on-fast-plus-physical-cards.html)
explains the phaseout of Fast Plus physical cards. The illustration represents an
existing card and makes no claim about current availability.

For future additions, keep the journal's original reserved names fixed.
A previously valid issuer such as “SecurityBank” or a nickname such as “BPI”
must survive replay, archive and restore. Match bank aliases by normalized full
name and account type. Never guess from a nickname, prefix or balance. Add the
new face and statement palette together and exercise the picker on the isolated
Note 12 fixture.

Open `../Gasta-Design/Accounts/08-bank-cards/index.html` for the paired Note 12
screens, source links and palette comparison. The gallery includes full picker
screens, every institution in the carousel and the seven new statements. The
lightest gradient endpoint for each of the twelve institutions now gives at
least 4.7 to 1 contrast with white, including the slightly darker MariBank and
LANDBANK statement backgrounds.

## Home identity in 0.2.2

The wordmark follows Classic's `Masthead` in `ui/Home.kt`. A 2.5 second
periodic wave advances one letter every 300 ms. `BrandFlow.kt` samples
Classic's sine curve, color stops and opacity at 5 ms intervals and uses
the actual Jakarta glyph bounds to color the text. The animation reads a
clock in the draw phase. Greeting the bird, hiding balances and the pauses
between gestures leave this clock alone. The dock keeps its occasional
button pulse and two reflections.

`HomeMotion.kt` uses the display clock and limits decorative updates to
about 30 per second. The clock runs only while the header is visible on
unobscured, focused, resumed Home after the launch scene. Battery Saver
and a zero animator scale disable motion. Slower scales extend playback.
The continuous wordmark now uses frames between actions. The old idle
measurements below apply only to 0.2.1.

`BirdRoutine.kt` shuffles 13 idle gestures, excludes the previous three,
separates trips by at least three other actions and varies pace and rest
times. The tap greeting is a separate reaction. Taps and visibility
changes can animate the face and wing during a trip without resetting
position. The 48 dp tap target follows the bird across at most 96 dp
of free header width. The launch anchor and Settings button stay put.
The FAB shares the shaded face and continues to open expense entry.

### Movement references

The character is stylized. The screen timing and distances emphasize
readable poses at small size. They are not biological measurements.

- [Stanford's walking and hopping notes](https://web.stanford.edu/group/stanfordbirds/text/essays/Walking_vs_Hopping.html)
  distinguish alternating steps on a perch from lifting both feet together.
  [Head movement research](https://pubmed.ncbi.nlm.nih.gov/17987297/)
  informed the short forward thrust and steady gaze between steps.
- High-speed studies of zebra finches and diamond doves describe
  [leg-driven takeoff](https://pubmed.ncbi.nlm.nih.gov/22972887/) and
  [wing braking during landing](https://pubmed.ncbi.nlm.nih.gov/24855670/).
  The bird crouches, springs up, folds its feet, opens its wings and tail
  for braking, reaches for the perch and settles after contact.
- [Cornell Lab's preening example](https://academy.allaboutbirds.org/preening-stork-billed-kingfisher/)
  informed repeated strokes of the bill along the wing feathers.

### Note 12 timing check for 0.2.1

The non-debuggable verification target used speed compilation, 1× animation
scale and the synthetic 40-purchase Home in `RenderingCostTest`. These samples
include the transition out of the flight. The table reports the first frame
separately, then the overlapping Android frame durations and missed deadlines.

| Home arrival and sweep | First | Median | 95th percentile | Late | Frames in next idle second |
|---|---:|---:|---:|---:|---:|
| Update every display frame | 123 ms | 54 ms | 69 ms | 104/134 | 0 |
| About 30 updates per second, first run | 127 ms | 18 ms | 48 ms | 13/75 | 0 |
| Same limit, repeat | 69 ms | 13 ms | 15 ms | 2/76 | 0 |

The limit applies only to decorative drawing. Startup and scrolling remain
performance concerns. The two capped runs recorded 76/87 and 109/127 late
flight frames, then 121/263 and 126/269 late scroll frames. The earlier
uncapped run recorded 67/84 and 75/267 respectively. These short runs on one
phone do not establish causality or measure battery drain.

## Verifying the 0.2.3 design review

The 106-page reference is in the sibling Gasta-Design project. Its first
page is the index. The review uses matching page numbers for the designs
and distinguishes a direct screen capture from a related state. The
layered header bird and animated lettering follow the later direction
described above. The glass dock uses drawn highlights. The underlying
content is not sampled or blurred every frame.

The Android fixture exercises the same Compose screens and Room format
as the app. Its application ID ends in .verification and it has no launcher.
Build it with -PgastaDeviceFixture=true and the assembleDebug and
assembleDebugAndroidTest tasks. Use only a dedicated, disposable fixture
on the selected physical phone. Do not point instrumentation at the
official install.

### Generate fresh test ledgers

Run SampleBackupTest in the clean fixture with the instrumentation
arguments below. Use the serial of the intended phone. The samples flag
keeps the files in the private cache after verification. Omit that flag
to test the round trip without retaining the examples.

```bash
fixture=com.ggervzsss.gasta.app.verification
adb -s "$serial" shell am instrument -w \
  -e disposable GastaVerification -e samples true \
  -e class com.ggervzsss.gasta.app.SampleBackupTest \
  "$fixture.test/androidx.test.runner.AndroidJUnitRunner"
adb -s "$serial" shell run-as "$fixture" ls cache/verified-samples
```

Read each listed file with adb exec-out run-as using that same serial.
Use a private directory and umask 077. The examples use the portable
format and contain synthetic records. Use a fresh fixture for each export.
ExploreJourneyTest uses the same synthetic builder and needs an empty
fixture. Pass theme light or dark and screenshots true for visual checks.

The generator anchors records to the Manila budget day at export. Explore
shows a live day, Rollover leaves the preceding balance unassigned and
Empty has no entries. Reimporting replaces the active ledger and expires
drafts. It does not move historical dates forward. Generate new examples
after 4 AM Manila for a new current-day view. Only posted ledger data
travels in backups. Appearance, reminder permissions and daily backup
configuration belong to the installation.
