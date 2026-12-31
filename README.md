<img align="right" src="app/src/main/res/drawable-nodpi/widget_bird_0.webp" width="104" alt="Gasta’s blue bird beside a peso coin">

# Gasta

**How much do I have left to spend today?**

Gasta is an Android app that tracks your daily budget in Philippine pesos. Each time you record an expense against your budget, you can see what’s left. It works offline, with no sign-up required.

## Your first day with Gasta

Want to practice first? Try the introduction when you open Gasta or replay it from **Settings → About Gasta → Replay introduction**. Practice expenses won’t affect your balance.

1. **Set your budget.** On Home, enter what you want to add today. **Set budget** shows the total, including any carry-over. To use just the carry-over, leave the field blank. Let’s say you start with ₱500.
2. **Tap the bird** at the bottom of the screen. Enter ₱30 for a jeepney ride, choose a category and select **Daily budget** under **Payment**. Save the expense, then do the same for a ₱120 lunch.
3. **Check Home.** You have **₱350 left**. Whatever you don’t spend carries over when you start your next budget. A new budget day starts at 4 AM in Manila.

Take the same ride every morning? Save the fare as a **Quick Add** preset. You can also put a widget on your phone’s home screen to check your balance or record an expense without opening the full app.

**Add note** sits between **Payment** and **Paid for someone**. Switching between Manual Entry and Quick Add keeps your work. When you close an unfinished expense, choose **Keep editing** or **Discard**. Discarded entries cannot be resumed.

In **Manual Entry**, swipe down on the keypad or the three-button dock to lower the keys. The close button becomes a short handle. **Save expense** stays under **Paid for someone**. To restore the dock, swipe up on the keypad or handle. You can also tap the handle. Switching to **Quick Add** restores the dock, and it stays open when you return to Manual Entry.

Swipe down from the heading or body of a bottom sheet to close it. In a long list, scroll to the top first. A short pull lets the sheet settle back into place. You can also tap the handle, tap outside or use Android Back. In a split payment or receipt editor, each gesture takes you back one step. Closing a picker returns you to the form underneath. If closing the form would lose your changes, Gasta asks first. The same controls work when you add an expense from a widget.

If you start a manual expense in a widget and then record a Quick Add preset, you’ll return to your manual entry after the save message or **Undo**. In widget setup, **Cancel** and Android Back ask before discarding changed settings. You can save once the new preview is ready. Trying a preview size alone won’t trigger a warning.

In **Quick Add**, tap a preset to record it or hold it to review the amount and time for this purchase. You can also tap **Browse** and choose a preset to review. The saved preset stays the same. Change it permanently in **Settings → Quick Add presets**. In **Library**, choose **Reorder**, drag the handles and save the order. Tap a handle for move actions. Pinned positions stay separate.

Open **⋯** in Expense details to edit or delete a purchase. Use **Now** in the time editor to return to the current date and time. In Accounts, use list view to find and restore archived accounts.

To record an earlier time, tap **Now → Time**. Tap or drag on the clock to select the hour and minutes. You can also tap the digits to type, or use the arrows. Check AM or PM, then tap **Use time** and **Set time**.

## Make Gasta your own

Open **Settings → Appearance**. Try **Classic** for the blended background and glass cards, **Blend** for matte cards on a gradient, or **Minimal** for flat surfaces. **Azure** keeps the original clear dock. Changes apply as you choose them. Tap the preview to see sample screens without showing your records.

- Open **Style → Separate styles** to customize light and dark independently. **Display mode** controls when Gasta switches between them.
- In **Colors**, choose a preset, use Android’s accent or enter a hex color. Gasta adjusts shades for readability. The bird stays blue and income and spending keep their familiar colors.
- With **Floating dock → Classic**, light flows from the center toward the edges. Turn off **Glass highlights** to remove the reflections or choose **Reduce motion** to keep the glass still.
- Adjust the background, cards, dock and category icons separately. **Visual effects** can reduce motion and transparency or increase contrast. **Text** controls the font and size.
- Use **My themes → +** to save the look you’re editing. Tap a saved theme to apply it. **Restore defaults** brings back Azure while keeping your library, display schedule, text and accessibility choices.
- **Widgets** sets the default style and mode. In an individual widget’s setup, select **Gasta** for the shared style and **Default** for the shared mode. **Automatic** follows Android even when you pick a different default.

## Choose category and preset icons

Open **Settings → Categories** or **Settings → Quick Add presets** and edit an item. Choose one of 42 icons, or tap a suggested icon to preview it. Save when the selection looks right. For example, you can keep Transportation as a bus and give individual fares their own tricycle or jeepney icons. For Gas, choose **Fuel pump** or **LPG cylinder**.

Updating Gasta keeps your saved choices. A new ledger starts with revised icons for seven categories. A receipt with a saved category keeps that icon even if you change the preset later. Backups of ledgers started with these new defaults require Gasta 0.15.0 or later.

## Suggestions and spending estimates

Enter a familiar amount in **Manual Entry**. If you often record a ₱20 tricycle fare, Gasta can suggest the note and category you used before. Tap a suggestion to open the category picker or note editor. Tap **✓** to use the suggested value directly. Tap **×** to dismiss it for this amount. When you often use the two together, tap **Use note and category** to fill both fields. You can still edit them before saving. Tap **Add note** to see alternatives or write your own. Saving without choosing a suggestion leaves it out.

Expense suggestions come from up to 500 recent purchases in the past 90 budget days. Gasta gives more weight to exact amounts, recent purchases, similar times of day and weekday or weekend routines. If two trips cost the same, the previous purchase can help tell them apart. A suggestion needs examples on at least two different days, or three if the amounts are only close.

Gasta groups notes that differ only in capitalization, spacing or dash style and shows the most recent spelling. If the timing is unusual or several notes fit, check **Add note** for alternatives. **Use note and category** appears only when the pair has a consistent history together. Your saved receipts stay as you entered them.

Open **Analytics → Summary → Spending insights** just below **Net cash flow**. Gasta estimates how much you might spend before refunds by the end of today, this week and this month. It counts spending already recorded once and estimates only what remains. Days without a budget or recorded spending are skipped.

On a Friday, for example, Gasta looks for at least three tracked Fridays in the past eight weeks, including one in the past two. With enough history it also checks your other weekdays. Tap **How it works** to see how much you spent after this time on previous Fridays. When at least five amounts are available and the middle values differ, Gasta shows the range after removing the highest and lowest. Today's spending can fall outside that range.

For later days, Gasta compares the same stretch of days across fully tracked weeks. This helps when a regular purchase moves from one day to another. With five or more complete weeks it drops the highest and lowest totals before averaging. With three or four it uses the middle total. With fewer weeks it falls back to typical amounts for individual weekdays.

If you start with an unusually large daily budget, Gasta checks whether you also spent more on similar days. It can raise the estimate for the hours left today, within the limits of your opening budget and past spending. **How it works** shows any increase.

Gasta also checks the next unpaid bill cycles with known amounts. For each due date it uses the higher of the usual estimate and the total still due, so the same cost isn't added twice. Paying a bill through Gasta updates the forecast. Bills use Manila calendar dates. Overdue bills, loan principal and bills without an amount stay out of this adjustment.

Tap a weekly comparison to see how many spending receipts you recorded. Open a category to compare receipt counts and average amounts, or check the receipts from either period. Gasta can also flag an unusually large purchase from the last seven budget dates when it has enough earlier purchases in the same category.

For a regular fare or a purchase you make on the same day each week, tap **Create Quick Add preset** to review and save it. Gasta uses the first free position. If all 12 are taken, the preset goes into your library.

## Suggestions in forms

In **Manual Entry → Add note**, type part of a familiar description. Gasta narrows the choices using your amount, category and timing. Tap a row to fill the note and hide the list. Edit the text if needed, then tap **Done**. You can also ignore the list and keep typing. With a familiar note or category, **Payment** can suggest an account that covers the expense. The same controls work when you open Manual Entry from a widget.

In **Transfer**, open **To** to choose or create an account. To split daily cash between accounts, select **Use several accounts** and enter an amount for each destination. To send money from several accounts to one place, choose **Combine balances** in **From**. You can include daily cash while today's budget is active. The centered arrows reverse the transfer with the amounts you've entered. **Outside Gasta** is available in **To** when sending from one tracked account.

Review the individual amounts and changed balances together. One confirmation saves the whole transfer. Each destination has its own entry in History.

A familiar destination may appear below **To** if it differs from the default. Tap **✓** to accept a familiar amount, choose a shortcut or enter your own. For a recurring note like “May 2 Savings”, Gasta can offer the selected budget date in the same format. Date ranges stay out of these suggestions. Check **Available after** for a transfer from daily cash, then review and record it as usual.

Deposits, withdrawals and budget adjustments keep their own histories. Repeated amounts can show how many days you used them in the last 28 budget days. An underline marks a familiar starting budget without selecting it. **Set aside** labels frequently reserved presets. Account and preset orders stay the same.

In **New loan**, begin typing a name or purpose. Suggestions depend on whether you borrowed or lent money. Repayments can suggest a familiar balance. Shared expenses show recent names for the selected role first. Group expense descriptions come only from the same group.

Muted text inside a field is a preview. Tap **✓** to use it, **×** to dismiss it or type your own value. Unaccepted previews stay out of totals, reviews and saved entries. Account suggestions appear separately so you can always see which account is selected. When several suggestions match or one is too long to fit, tap a row or amount shortcut to use it.

Accepting a suggestion only changes the form. Gasta reads up to 500 earlier records of the relevant type within 90 budget days. It gives more weight to recent activity and looks for repeats across different dates. Shared expense name pickers use the latest 64 shared purchases.

Open **Settings → Personalization** below **Appearance**, or tap the gear in **Spending insights**. You can control expense suggestions, transaction suggestions, people suggestions, spending patterns and spending estimates separately. All five work offline without a download. If expense suggestions were off before the update, transaction and people suggestions start off too.

## When you share a bill

Say you pay ₱400 for dinner for two. In **Paid for someone**, enter your friend’s ₱200 share. Choose **Treat** if dinner’s on you or **Lent** if they’ll pay you back. You can see both in **Analytics → People**.

If your friend pays for your ride and you don’t owe them anything, choose **Payment → Treat for me** below **Borrowed** and enter their name. If they cover only part of the fare, use **Split → Add source → Treat for me** and enter their share. Use **Contribution** for the part they paid for themselves.

Open **Analytics → People → Treats for me** to review what others covered. Choose **Treats for me** under **By person** to compare givers, then tap a name to see categories and receipts. Only the amount you cover counts toward your spending. The treat adds no income or debt.

For a longer trip with friends, use **Groups** to record who paid for each meal or ride, who joined in and who still owes money. Expenses and settlements default to **Group only**. Choose a balance under **My payment** or **Record in** to record a new payment there.

## Hold money for someone else

In **Accounts → Deposit**, choose **Held funds**. Enter the amount and who it belongs to. Add a purpose such as Household bills, or add the money to an existing fund. If your recorded account balance already includes the money, open the account statement and choose **Held funds → Mark existing money as held**. This changes ownership without adding a second deposit. Existing records stay as you entered them.

Your account shows the full balance. **Your money** is available for personal payments and transfers. Tap **Held funds** to see who the rest belongs to. Open a fund and tap **Use funds**, or choose the account under **Payment** when recording an expense or scheduled bill. Select one fund or choose **Split** and enter the held share. For example, a ₱4,500 bill paid with ₱4,000 from a fund and ₱500 of your own money takes ₱4,500 out of the account and adds ₱500 to personal spending.

- In the fund’s **⋯** menu, use **Transfer funds** to move money between accounts for the same owner. **Return funds** records money sent back. **Make mine** counts money you can keep as personal money in, with no change to the bank balance.
- Open the original expense and choose **⋯ → Refund held funds** to put a refund back into that fund. You can complete a fund at zero and reopen it from **Completed**.
- Interest estimates use the full bank balance. When reconciling a credit, choose **Keep all** or **Split manually**. Assign a share to one fund and the rest counts as your income. Gasta records the bank credit once.

## Estimate account interest

Open **Account settings → Interest**. Choose **Single rate** if the same annual rate applies to the entire balance. For **Tiered rates**, enter the first rate, the balance it covers and the rate on the excess. Enter percentages before tax. Withholding tax is the percentage taken from interest earned. If your bank only quotes a net rate, check its gross rate and withholding before saving.

For MariBank Mobile Savings, **Fill MariBank rates** copies the [published example for Philippine residents](https://www.maribank.ph/help-center/article/10034) into the form. It is an offline example effective January 15, 2026. Check the terms for your account and edit any field before tapping **Use these rates from today**.

Estimates use completed Manila calendar days and carry fractions of a centavo forward. They do not compound unconfirmed credits. When the bank pays interest, reconcile the actual net amount. If you already entered the credit as a deposit, choose **Already recorded as a deposit** to avoid counting it twice.

## Beyond today’s budget

Open **Accounts** from the dock or choose a page from the **App Menu**. The page lifts into view. Back takes you straight to Home. Open a group, loan or note and its details slide in. Back returns you to the same list.

- To add an account, tap **+** in Accounts or choose **To → New account** in Transfer. Pick a bank, e-wallet or cash wallet. For an unlisted provider, choose **Other bank** or **Other e-wallet** and enter its name. Add a nickname if you like. A blank opening balance starts at ₱0.00. Tap **Change** to switch cards without losing your entries.
- In **Accounts**, track cash, bank accounts and e-wallets. You enter the amounts yourself. In **Simple view → Reorder**, drag the handles on the left or tap one to move an account. **Save order** also updates account pickers. Gasta doesn’t connect to your bank or move money for you.
- In a loan group, tap **Individual loans** to show or hide the members. **Manage** and the group payment action work with the list closed.
- **Payments** and **Loans** help you keep up with bills, due dates, installments and repayments. Tap **Left to pay** to see the breakdown.
- Use **Money Notes** to remember an amount or a possible purchase. Add a title, description, date or breakdown if useful. Archive or restore beside **Edit note**. Use the trash icon in the header to delete a note. Deleting a note requires confirmation and leaves your budget, accounts and spending unchanged.
- **Analytics** shows how much you spent, how much came in and where your money went over a day, week, month or year. Swipe left or right to change tabs. Use the arrows to move between periods or tap the date to change the period.

Use **⋯** in a category, bill, repayment schedule, group expense or transaction to see its available actions. Save any category or schedule edits before using its menu. In Group expenses, review how removal affects everyone’s share before confirming.

## Reminders

In **Settings → Reminders**, turn on **Allow reminders** and allow notifications when Android asks. Declining leaves reminders off. Changes save automatically. Tap **Done** to apply a timing or quiet-hours change. Turning off the last reminder type turns reminders off. If you enable reminders again with no types selected, Gasta starts with Payments.

## Keeping your records safe

Android can show the current Gasta screen in Recent Apps. Anyone who can open Recent Apps on your unlocked phone may see the amounts on that screen.

Your records stay on your phone. Before switching phones or uninstalling Gasta, go to **Settings → Backup & recovery** and save a copy in a private location you can access from another device. Anyone with the backup file can read your records.

Choose a **Backup folder** and use **Back up now** to write there. **Choose & save** writes a backup elsewhere without changing an existing folder. The first folder you use becomes the default. Turning off **Daily backup** keeps the portable backup folder available. **Restore from a file** opens the file picker and verifies the selected file before you confirm. When replacing or clearing existing records, Gasta first saves and verifies a portable backup in your chosen folder. Keep this folder private. Use Gasta 0.12.0 or later to restore a backup containing treats for you.

---

Created by **ggervzsss** · [See what’s new in Gasta (PDF)](documents/Gasta-Changelog.pdf)
