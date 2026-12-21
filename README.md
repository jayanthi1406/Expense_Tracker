# Expense Tracker — DevOps Integration

This branch contains the Windows Jenkins pipeline, backend unit tests, Selenium/TestNG browser tests, SonarQube analysis integration, and Docker Compose deployment for the Expense Tracker project.

## Application layout

- `backend/`: Spring Boot REST API, built with Java 25 and Maven.
- `frontend/`: static HTML/CSS/JavaScript application.
- `selenium-testing/`: Selenium 4 and TestNG browser automation.
- `Jenkinsfile`: declarative Jenkins CI pipeline.
- `compose.yaml`: Docker Compose deployment (frontend + backend).
- `compose.sonar.yaml`: optional SonarQube Community Build + PostgreSQL stack.
- `.env.example`: sample local SonarQube database settings (never commit your real `.env`).

The backend currently uses in-memory expense storage. Data is not persisted when the backend container/process is restarted.

## Local development

### Backend

Requires JDK 25 and Maven 3.10.x (or a compatible Maven 3.x release).

```powershell
cd backend
mvn -B clean verify
mvn -B spring-boot:run
```

The API is available at `http://localhost:8080`.

### Frontend

In another terminal:

```powershell
cd frontend
python -m http.server 5500
```

Open `http://localhost:5500`. On ports 5500 and 5173, the frontend uses the local API URL `http://localhost:8080`.

## Docker Compose

Requires Docker Desktop with the Compose v2 plugin.

From the repository root:

```powershell
docker compose config
docker compose up -d --build
docker compose ps
```

Open `http://localhost:8081`. The frontend Nginx container serves the static application and reverse-proxies `/api/*` to the backend container over the private Compose network. The API is not published directly to the host.

Stop the stack:

```powershell
docker compose down
```

To use a different host port, set `APP_PORT` before running Compose:

```powershell
$env:APP_PORT = "8082"
docker compose up -d --build
```

The Docker deployment has no persistent database volume because the current backend storage is in memory.

## Jenkins pipeline

The Jenkins job should be configured as **Pipeline script from SCM**:

- Repository: `https://github.com/jayanthi1406/Expense_Tracker.git`
- Branch: `*/feature/devops`
- Script path: `Jenkinsfile`

The current Windows Jenkins service environment used by this project is configured in the Jenkinsfile:

- Java 25
- Maven 3.10.3
- Python 3.11
- Chrome installed machine-wide
- ChromeDriver at `C:\\Tools\\chromedriver\\chromedriver.exe`

The Jenkins service account must have Read & Execute permission on ChromeDriver and Chrome. The `CHROMEDRIVER_PATH` variable bypasses Selenium Manager on Windows; local machines without the variable continue using Selenium Manager.

The normal pipeline runs:

1. Checkout and environment verification.
2. Backend `mvn clean verify` (32 JUnit tests at the time this integration was prepared).
3. Detached backend/frontend startup and HTTP readiness checks.
4. Selenium/TestNG browser tests against `http://localhost:5500`.
5. Cleanup, JUnit report publishing, Selenium report publishing, and log archiving.

### Optional SonarQube analysis

Install the **SonarQube Scanner for Jenkins** plugin and configure a SonarQube installation in **Manage Jenkins → System**. The configured installation name must match the `SONARQUBE_SERVER` build parameter (default: `SonarQube`).

Create a SonarQube project with key `expense-tracker`, then create a token and store it in the Jenkins SonarQube installation configuration. Do not commit tokens or passwords to this repository.

The SonarQube server must be reachable from the Jenkins controller/agent. For the pipeline's Quality Gate wait, configure a SonarQube webhook to:

```text
https://<your-jenkins-host>/sonarqube-webhook/
```

Use the actual externally reachable Jenkins URL (HTTP or HTTPS as configured). The webhook is required for `waitForQualityGate`.

When the Jenkins SonarQube installation and webhook are ready, run the job with:

- `RUN_SONAR = true`
- `SONARQUBE_SERVER = SonarQube` (or the exact installation name)
- `WAIT_FOR_QUALITY_GATE = true`

The scanner runs against the backend Maven project. The scanner version is pinned to 5.8.0.7211. JaCoCo 0.8.14 generates `backend/target/site/jacoco/jacoco.xml` during `mvn verify`; this is the coverage file consumed by SonarQube. Jenkins also publishes the JaCoCo HTML report.

#### Start a local SonarQube server with Docker

From the repository root, create a private local environment file:

```powershell
Copy-Item .env.example .env
notepad .env
```

Replace the example database password with a strong local password. The root `.gitignore` excludes `.env`.

Start SonarQube and PostgreSQL:

```powershell
docker compose -f compose.sonar.yaml config
docker compose -f compose.sonar.yaml up -d
docker compose -f compose.sonar.yaml ps
docker compose -f compose.sonar.yaml logs -f sonarqube
```

When SonarQube has finished starting, open `http://localhost:9000`. Complete the initial administrator password change, create the `expense-tracker` project and generate an analysis token.

In Jenkins, configure the SonarQube Scanner for Jenkins plugin and add a SonarQube installation named `SonarQube` (or set the job parameter to the exact name you choose). Set the server URL to `http://localhost:9000` when Jenkins and Docker Desktop are on the same Windows host, and store the generated token in Jenkins credentials. Do not put the token into the Jenkinsfile or repository.

For Quality Gate waiting, add a SonarQube webhook pointing to the Jenkins host address reachable from the SonarQube container, for example:

```text
http://host.docker.internal:<JENKINS_PORT>/sonarqube-webhook/
```

Replace `<JENKINS_PORT>` with the actual Jenkins HTTP port. The trailing slash is required. Enable `WAIT_FOR_QUALITY_GATE` only after verifying the webhook can reach Jenkins.

Stop the local SonarQube stack when it is no longer needed:

```powershell
docker compose -f compose.sonar.yaml down
```

Keep its named volumes if you want to preserve SonarQube projects and analysis history. Use `docker compose -f compose.sonar.yaml down -v` only when you intentionally want to delete that data.

### Optional Docker integration test

The Docker stage is opt-in and requires Docker Desktop running and the Jenkins service account able to execute Docker CLI commands against the Docker daemon. Verify this from a Jenkins build (`docker version`), not only from Jayanti's interactive PowerShell window.

Run the job with:

- `RUN_DOCKER_TESTS = true`
- `DOCKER_APP_PORT = 8081` (use an unused host port)

The stage builds the Compose stack, checks the frontend and reverse-proxied backend API, runs Selenium/TestNG against the Docker-served app, and tears down the Compose stack even if the test fails.

The standard Windows pipeline's local app uses ports 8080 and 5500; the Docker test uses frontend host port 8081 to avoid a port conflict.

## Important operational notes

- SonarQube analysis and Docker integration tests are disabled by default until their Jenkins-side prerequisites are configured.
- Jenkins cannot be considered fully integrated until both optional stages have been run successfully on the actual Jenkins host.
- ChromeDriver must match the installed Chrome major/build version. Update the installed ChromeDriver when Chrome is updated.
- The current frontend signup/login is client-side localStorage functionality and is not a backend authentication service.
- The current backend stores expenses in memory; use a database and persistent volume before production deployment.
