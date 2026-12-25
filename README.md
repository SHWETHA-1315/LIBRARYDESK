# LibraryDesk 2.0 — Real Library Catalog

A Java desktop-style library application for managing real books, student accounts and book circulation. Runs locally without internet. No demo accounts, books, or loan records are included.

## Windows setup
1. Extract the complete ZIP to a writable folder.
2. Install **Java JDK 17 or newer**; run `java -version` in PowerShell to verify.
3. Double-click **START.bat**. The Java server starts and opens the application in an Edge/Chrome app window if installed. Otherwise open http://localhost:8080 in your browser.
4. On the first screen, create your own admin ID, name and password (minimum 8 characters).
5. Sign in, open Students → Register student. Enter the student's official college register number (unique), name and temporary password. Share credentials privately. Students can change their password.
6. Open Book catalog → Add book. Enter real book metadata and total copies. Do not create a second row for the same book: edit the total copies instead.
7. Students sign in with their register number and password.

Optional: double-click `INSTALL-DESKTOP-SHORTCUT.bat` to create a LibraryDesk desktop shortcut. Keep the extracted project folder in place.

To test both roles, open the admin app window and a separate browser/private session for the student. Keep the Java console open. Ctrl+C stops the server. Linux/macOS: `./start.sh`, then open the displayed URL. To use a different port: `java CatalogDesk.java 8081 --desktop`.

## Due dates and reminders
Approved issues have a 15-day loan period, from the issue date (day 0). Example: issued Jan 1, due Jan 16.
- Day 13 (Jan 14): return in two days.
- Day 14 (Jan 15): return tomorrow.
- Day 15 (Jan 16): return today.

The backend checks once per minute, and when a dashboard is loaded, using India Standard Time. Each loan has at most one reminder per scheduled date, stored persistently with read/unread status. Returned books do not receive new reminders. Return-pending loans are still checked out until the librarian approves receipt. Overdue dates remain highlighted. Students see their own inbox and can enable optional desktop notifications while signed in and the app is running; browser/device permissions are required. Reminders are in-app, not SMS/email or remote push. The local server must be running on the applicable date for the reminder to be generated; days missed with the server off are not backfilled.

## Inventory and security
- Pending issue requests do not reduce stock. Approval reduces available copies by one; approved return increases it by one.
- Duplicate register numbers, duplicate catalog codes and duplicate title/author records (case-insensitive), and repeat active issue requests are prevented.
- Books, students, loans and reminders are saved to `data/catalog-v2.bin` (created automatically). Back up this file with the app stopped.
- This is a fresh V2 database. The original demo data folder is not packaged or imported. Any separately held older application data remains untouched.
- Passwords use salted PBKDF2 hashes; authorization is checked by the backend. Admin and student accounts are isolated.
- Local server is loopback-only. This version is suitable for running on one computer, not public internet or multi-device campus deployment. That would require hosted infrastructure, HTTPS, account recovery and production security review.

## Tests
- `java CatalogDesk.java --self-test` exercises day 12–16, exactly three reminders, duplicate prevention and returned-book suppression without creating data.
- `tests/test_api.py` requires Python 3 (standard library). Run only on a fresh isolated copy with no data directory: launch `java CatalogDesk.java 8765`, then `python tests/test_api.py`. It creates temporary test accounts and inventory.
- JavaScript syntax: `node --check web/app.js` (optional Node.js).

### Verification results
Validated Java launch, API integration, empty first-time setup, unique register numbers/books, access checks, 15-day due dates, 7→6→7 inventory, changed passwords, persistent accounts/loans after restart, reminder schedule self-test, and JavaScript syntax. Windows launcher/shortcut and visual browser interaction have not been tested on Windows in this environment.
