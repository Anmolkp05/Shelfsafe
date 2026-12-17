# ShelfSafe

A web app that helps small Indian shops lose less money on expired stock and missed supplier returns.

## The problem

Many suppliers take back unsold stock, but only if it is returned a set number of days before it expires. A small shop
with many products and suppliers can easily miss that date. The stock then expires on the shelf, and the shop loses
the money.

ShelfSafe keeps track of the dates, shows what needs attention first, and adds up the money at risk, recovered and lost.

## Features

- **Shop accounts:** register a shop and log in. Each shop sees only its own data.
- **Login limit:** 5 wrong attempts for the same email and IP address mean a 30-second wait. Every 5 more double the
  wait, up to 15 minutes. The login page shows the tries left and counts down the wait.
- **Suppliers:** each has a return window in days before expiry, or takes no returns. Suppliers can be deactivated and
  reactivated.
- **Stock batches:** product, supplier, quantity, cost and expiry date, with filters by product, supplier and status.
  The nearest deadline comes first, and batches with none left come last.
- **Restock:** opens Add batch with the product, supplier and cost of a finished batch filled in. The old batch does not
  change.
- **Warnings:** near expiry, return due, return missed and expired.
- **Daily job:** updates the warnings at 6:00 AM India time, and when the app starts.
- **Return claims:** pending, paid (in full or in part) or rejected.
- **Dashboard:** ₹ at risk, ₹ recovered, ₹ lost, a 30-day timeline of deadlines, and the stock that needs action, with
  the nearest deadline first.

### How the dates work

| Status | When |
|---|---|
| Near expiry | From 30 days before the expiry date until that date |
| Return due | From 7 days before the return deadline until the deadline |
| Return missed | From the day after the return deadline until the expiry date |
| Expired | From the day after the expiry date |

The return deadline is the expiry date minus the supplier's return window.

### How the money is counted

| Total | What it includes |
|---|---|
| At risk | Unexpired stock with a warning, plus pending claims |
| Recovered | Money received from paid claims |
| Lost | Expired stock, including disposed stock, plus the unpaid part of paid claims |

## Tech used

- Java 25, Spring Boot 4.1.3, Maven wrapper
- Spring MVC, Spring Security, Spring Data JPA, Bean Validation
- MySQL 8.0, with Flyway for database changes
- Thymeleaf, Bootstrap 5.3, plain CSS and three small plain JavaScript files
- The Figtree font, stored in the project under the SIL Open Font License
- JUnit, Mockito, AssertJ and Spring's MockMvc for tests

## How to run it

The commands are for Windows PowerShell, where the app was built and tested. You need Java 25 and MySQL 8.0 running on
`localhost:3306`.

**1. Create the databases and user.** Run this in MySQL as an administrator, with your own password:

```sql
CREATE DATABASE shelfsafe CHARACTER SET utf8mb4;
CREATE DATABASE shelfsafe_test CHARACTER SET utf8mb4;
CREATE USER 'shelfsafe_app'@'localhost' IDENTIFIED BY '<your password>';
GRANT ALL PRIVILEGES ON shelfsafe.* TO 'shelfsafe_app'@'localhost';
GRANT ALL PRIVILEGES ON shelfsafe_test.* TO 'shelfsafe_app'@'localhost';
```

**2. Save the password** in a Windows environment variable named `SHELFSAFE_DB_PASSWORD`. Search Windows for "Edit
environment variables for your account", then open a new terminal.

**3. Start the app** from the project folder:

```powershell
.\mvnw.cmd spring-boot:run
```

Open http://localhost:8080 and register a shop. Flyway creates the tables the first time the app starts.

## How to run the tests

```powershell
.\mvnw.cmd clean test
```

Many tests use a real MySQL database, so MySQL must be running and the password variable must be set. The tests **delete
everything** in `shelfsafe_test`, so never keep real data there. They stop before connecting if they are pointed at any
other database.

The tests cover the date rules on the day before, the day of and the day after each deadline, access between two shops,
claims made at the same moment, and dashboard totals worked out by hand.

## Main design decisions

- **Shop access:** the shop ID comes only from the logged-in user. Every web page search for suppliers, stock or claims
  includes it, and another shop's record gives a 404. The database also refuses to link one shop's batch to another
  shop's supplier, or a claim to another shop's batch.
- **One query for all shops:** only the daily job reads every shop's stock. Its repository is not public, so web code
  cannot use it.
- **Claims at the same moment:** the batch row is locked while a claim is saved, so two claims can never take more than
  the stock.
- **Fixed claim amounts:** the amount is saved when the claim is created, and the batch's supplier, expiry date and cost
  are then locked.
- **Dates and money:** `LocalDate` for dates and `BigDecimal` for money. "Today" is always today in India, and tests use
  a fixed clock.
- **Safe daily job:** running it twice gives the same result, and one failing batch does not stop the others.
- **Login limit:** an attempt is counted before the password is checked, so guesses sent at the same moment cannot get
  past it. The server decides the time left, so refreshing the page cannot shorten the wait. The messages are the same
  whether or not the email is registered.
- **Passwords:** user passwords are hashed with BCrypt. The database password is read from an environment variable and is
  not stored in the code.

## Known limits

- Each shop has one login. There is no password reset or email check.
- HTTPS is not set up. Fix this before putting the app on the internet.
- The login limit counts each email and IP address together, so someone who keeps changing their IP address gets more
  attempts. Behind a proxy, every visitor can look like one IP address, and the app would need extra settings.
- The login limit is kept in memory. A successful login, an hour with no wrong attempts, or restarting the app clears
  it. It remembers at most 10,000 pairs. When that is full, the oldest one is forgotten.
- Sales are not recorded. You lower the quantity yourself as items sell.
- There are no email, SMS or WhatsApp reminders. You have to open the app to see warnings.
- The 30-day and 7-day warning periods are the same for every shop.
- The app must be running at 6:00 AM for the daily job. If it was off, the job runs when the app next starts.
- The app is meant to run as one copy. With several copies, each would run the daily job.
- Lists are not split into pages, so a shop with a very large amount of stock would see long pages.
- GST and other taxes are not calculated.
