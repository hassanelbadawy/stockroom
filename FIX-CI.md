# Fix for the failing CI run

## What failed

The run at https://github.com/hassanelbadawy/stockroom/actions/runs/48933809789 failed in the step
"Build, unit tests and integration test", 24 seconds after the job started.

The 13 unit and slice tests passed. The failure is the end-to-end test,
`StockroomApiIT`, which starts PostgreSQL with Testcontainers. Testcontainers needs a
Docker daemon, and the runner this job landed on does not expose one. I reproduced it
on a machine with no Docker: the same step fails about a second after the 13 tests pass,
with

```
Could not find a valid Docker environment
org.testcontainers.containers.ContainerFetchException: Can't get Docker image ...
```

So the code was fine and the environment was not. Two things made it worse than it
needed to be: the integration test could only ever get a database from Docker, and when
it could not, it failed instead of saying so.

## What the patch changes

1. **CI runs PostgreSQL as a service container.** The workflow declares a
   `postgres:16-alpine` service and passes its connection details to the test through
   `IT_DB_URL`. A service container is started by the Actions runner itself, so the job
   no longer needs a Docker socket.
2. **The integration test can take a database from either place.** `StockroomApiIT` uses
   `IT_DB_URL` when it is set, and otherwise starts its own container with Testcontainers
   (what happens on your laptop with Docker Desktop running).
3. **It skips instead of failing when neither is available.** A small JUnit condition,
   `DatabaseAvailableCondition`, checks before Spring starts: external database, else
   Docker, else skip with a reason. The build stays green and the report says why the
   test did not run rather than pretending it passed.
4. The actions are bumped to `checkout@v5`, `setup-java@v5` and `upload-artifact@v5`,
   which also clears the Node 20 deprecation warnings on the run page.

Verified: with a PostgreSQL 16 database passed in through `IT_DB_URL` the integration
test runs and passes (13 unit tests plus the end-to-end test, BUILD SUCCESS); with no
database and no Docker it is skipped and the build still succeeds.

## How to apply it

From the root of your `stockroom` repository:

```bash
git apply stockroom-ci-fix.patch
git add -A && git commit -m "ci: run the integration test against a PostgreSQL service container" && git push
```

That is the whole fix. If you would rather not use the patch, the same files are in
`files/` in this zip; copy them over the matching paths, then commit and push.

## Checking it worked

The next run should show one job, "Build and test", green, with 14 tests run: 13 unit and
slice tests plus the end-to-end test against the PostgreSQL service. In the log,
`StockroomApiIT` should appear without "Skipped".

To run the same thing locally:

```bash
./mvnw verify                      # needs Docker Desktop, starts its own PostgreSQL
IT_DB_URL=jdbc:postgresql://localhost:5432/stockroom \
IT_DB_USERNAME=stockroom IT_DB_PASSWORD=stockroom ./mvnw verify   # or point it at a database you already run
```

## If it still fails

Send the name of the failing step and the last 30 lines of its log. The workflow no
longer has a hidden dependency on Docker, so a failure now points at the test or the
service container rather than the environment, and the log will say which.
