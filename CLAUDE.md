# ShelfSafe project rules

## Databases
- `shelfsafe` holds the user's real data. Never add, change or delete data in it. If something there needs changing,
  give the user the command to run.
- Run your own app checks on port 8081 with `shelfsafe_test` only. The user's app often runs on port 8080; leave it alone.
- Before adding any data, check the startup log: it must show port 8081 and `shelfsafe_test`.

```powershell
$env:SERVER_PORT='8081'; $env:SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/shelfsafe_test'; .\mvnw.cmd spring-boot:run
```

## Passwords
- Never print or save passwords. The database password comes only from the `SHELFSAFE_DB_PASSWORD` environment variable.

## Git
- Commit and push only after the user approves.
- Never force push.
