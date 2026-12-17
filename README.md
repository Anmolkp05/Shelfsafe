# ShelfSafe

A web app that helps small Indian shops lose less money on expired stock and missed supplier returns.

**Live demo:** https://shelfsafe-5iwu.onrender.com

It runs on a free plan that sleeps when nobody uses it, so the first visit can take up to 2 minutes to load.

## What it does

Many suppliers take back unsold stock, but only if it is returned a set number of days before it expires. A small shop
with many products and suppliers can easily miss that date. The stock then expires on the shelf, and the shop loses
the money.

ShelfSafe keeps track of the dates, shows what needs attention first, and adds up the money at risk, recovered and lost.

## Screenshots

The shop, suppliers and stock are made-up examples.

**Home**

![Home page with the headline "Stop losing money to expired stock and missed returns" and an example dashboard](docs/screenshots/home.png)

**Dashboard:** the money at risk, recovered and lost, and the next 30 days of deadlines

![Dashboard with three money cards and a timeline in four groups: Urgent, Soon, Watch and Early](docs/screenshots/dashboard.png)

**Stock:** the nearest deadline first, with warnings and the next action

![Stock list with filters, return dates, status labels and buttons such as Claim return and Restock](docs/screenshots/stock.png)

**Claims:** what was sent back to suppliers, and what they paid

![Return claims list with pending, rejected and paid claims](docs/screenshots/claims.png)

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
- MySQL 8.0 on a laptop, or TiDB Cloud online, with Flyway for database changes
- Docker, for running online on Render
- Thymeleaf, Bootstrap 5.3, plain CSS and three small plain JavaScript files
- The Figtree font, stored in the project under the SIL Open Font License
- JUnit, Mockito, AssertJ and Spring's MockMvc for tests

## Main design decisions

**Shop data separation.** The shop ID comes only from the logged-in user, never from a web address or a form. Every search
for suppliers, stock or claims needs it, and those
[repositories](src/main/java/com/shelfsafe/repository/SupplierRepository.java) have no `findById` or `findAll`, so the
check cannot be forgotten. Another shop's record gives a 404. As a second safeguard, the database refuses to link one
shop's batch to another shop's supplier, or a claim to another shop's batch. Only the daily job reads every shop's stock,
through a repository that web code cannot use.

**Stock locking for claims.** Saving a [claim](src/main/java/com/shelfsafe/service/ReturnClaimService.java) first locks the
batch's row in the database. If two claims arrive at the same moment, the second waits and then sees what the first one left, so
together they can never take more than the stock. The tests check this by sending claims from several threads at once.

**Repeatable daily job.** The [job](src/main/java/com/shelfsafe/job/DailyFlagJob.java) works out each warning again from
the dates and the quantity. Running it twice on the same day therefore gives the same result, so it can also run safely
each time the app starts. Each batch is saved separately, so one failure does not stop the others.

**Login wait.** Wrong [attempts](src/main/java/com/shelfsafe/security/LoginAttempts.java) are counted for each email and IP
address together. An attempt is counted before the password is checked, so many guesses sent at once cannot get past the
limit. The server decides the time left, so refreshing the page does not shorten the wait. The login messages are the same
whether or not the email is registered.

**Other choices**

- The claim amount is saved when the claim is created. The batch's supplier, expiry date and cost are then locked.
- Money uses `BigDecimal` and dates use `LocalDate`. "Today" is always today in India.
- User passwords are hashed with BCrypt. The database password is read from an environment variable and is not stored in
  the code.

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

## Running it online (Render and TiDB Cloud)

The [Dockerfile](Dockerfile) builds the app and runs it with the `prod` settings in
[application-prod.properties](src/main/resources/application-prod.properties). It is made for Render's free plan, which
has 512 MB of memory, with a free TiDB Cloud Starter database. On a laptop nothing changes, because those settings are used
only inside Docker.

Settings come from environment variables, never from files:

| Variable | Value |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://<TiDB host>:4000/shelfsafe` |
| `SPRING_DATASOURCE_USERNAME` | The TiDB user, which starts with your cluster's prefix, like `abc123.shelfsafe_app` |
| `SHELFSAFE_DB_PASSWORD` | That user's password |
| `PORT` | Set by Render. Without it the app uses 8080 |

**What the prod settings do**

- The database connection is always encrypted, and the server's certificate must match its address. The URL cannot turn
  this off.
- Each database connection is replaced after 5 minutes, because TiDB Cloud closes connections that have been idle for
  340 seconds.
- The session cookie is sent only over HTTPS. Render handles HTTPS and tells the app with `X-Forwarded-Proto`.
- The login limit uses the visitor's address from `CF-Connecting-IP`. Cloudflare, which is in front of every Render app,
  sets it and refuses requests that already have one. `X-Forwarded-For` is not used, because a visitor can put any address
  at its start.
- Error pages show no details. They are written to Render's log instead.
- `/health` answers `OK` without logging in. It shows nothing else and does not use the database.

**Differences between TiDB and MySQL.** The migrations are the same for both. The `prod` settings handle the rest:

- TiDB Cloud Starter does not understand MySQL's `FOR UPDATE OF <table>`, so the app uses Hibernate's TiDB dialect,
  which writes `FOR UPDATE`.
- TiDB refuses read-only transactions, so the driver does not ask for them.
- In TiDB, a transaction sees the data from its start, even after waiting for a locked row. The app uses READ COMMITTED,
  so each query sees the newest saved data. The dashboard alone keeps REPEATABLE READ, so all its numbers come from
  one moment.
- TiDB ignores CHECK rules unless they are turned on, and by default it compares text with upper and lower case as
  different. The setup below turns the rules on and uses MySQL's way of comparing text.
- New row IDs are not always in order. This only changes which of two claims made on the same day is listed first.

**1. Set up TiDB Cloud.** Create a Starter cluster in the AWS region closest to your Render region. In its SQL editor, as
the main user, run these before the app first starts, with your own password:

```sql
SET GLOBAL tidb_enable_check_constraint = ON;
CREATE DATABASE shelfsafe CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER '<prefix>.shelfsafe_app' IDENTIFIED BY '<your password>';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES ON shelfsafe.* TO '<prefix>.shelfsafe_app';
```

The tables must be created after the first line, or their CHECK rules are not kept. Check with
`SHOW CREATE TABLE shelfsafe.return_claims;`, which must list `ck_claims_status`.

**2. Create a Render web service** from this repository, using Docker on the free plan. Set the health check path to
`/health`, and add the three database variables above.

**What to expect on the free plans**

- The app sleeps after 15 minutes without visitors. The next visitor then waits about two minutes: Render's own wake-up,
  plus about 80 seconds for the app to start on 0.1 CPU.
- Sleeping logs everyone out and clears the login limit. If the app was asleep at 6:00 AM, the daily job runs when it
  next starts.
- Pages are slower than on a laptop. Logging in takes a few seconds, because checking a password is meant to be slow.
- With heavy use in testing, the app used about 320 MB of its 512 MB.
- TiDB Cloud Starter is free up to 5 GiB of data and 50 million request units a month. After that it refuses new
  connections until the next month.

## How to run the tests

```powershell
.\mvnw.cmd clean test
```

There are 295 tests, counting each repeat and each set of test values. 213 of them use a real MySQL database, so MySQL
must be running and the password variable must be set.

The tests **delete everything** in `shelfsafe_test`, so never keep real data there. They stop before connecting if they are
pointed at any other database.

They cover:

- the date rules on the day before, the day of and the day after each deadline
- access between two shops
- claims made at the same moment
- dashboard totals worked out by hand
- the login waits, up to 15 minutes
- the prod settings, behind a pretend Render proxy with faked addresses

Tests that depend on the date or time use a fixed clock, so they give the same result on any day.

## Known limits

- Each shop has one login. There is no password reset or email check.
- The Register page says when an email is already in use, so it can show that someone has an account.
- HTTPS needs a host that provides it, like Render. On a laptop the app uses plain HTTP.
- The login limit counts each email and IP address together, so someone who keeps changing their IP address gets more
  attempts. Online it trusts `CF-Connecting-IP`, so it depends on all visitors coming through Cloudflare, as they do on
  Render.
- The login limit is kept in memory. A successful login, an hour with no wrong attempts, or restarting the app clears
  it. It remembers at most 10,000 pairs. When that is full, the oldest one is forgotten.
- Sales are not recorded. You lower the quantity yourself as items sell.
- There are no email, SMS or WhatsApp reminders. You have to open the app to see warnings.
- The 30-day and 7-day warning periods are the same for every shop.
- The app must be running at 6:00 AM for the daily job. If it was off or asleep, the job runs when the app next starts.
- The app is meant to run as one copy. With several copies, each would run the daily job.
- Lists are not split into pages, so a shop with a very large amount of stock would see long pages.
- GST and other taxes are not calculated.
