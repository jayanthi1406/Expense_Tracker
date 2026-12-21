
pipeline {
    agent any

    environment {
        PYTHON_EXE = 'C:/Users/pjaya/AppData/Local/Python/pythoncore-3.11-64/python.exe'
        CHROMEDRIVER_PATH = 'C:/Tools/chromedriver/chromedriver.exe'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
    }

    parameters {
        booleanParam(name: 'RUN_SONAR', defaultValue: false, description: 'Run SonarQube analysis (requires a configured Jenkins SonarQube server named below).')
        string(name: 'SONARQUBE_SERVER', defaultValue: 'SonarQube', description: 'Exact SonarQube installation name from Manage Jenkins > System.')
        booleanParam(name: 'WAIT_FOR_QUALITY_GATE', defaultValue: true, description: 'Wait for the SonarQube Quality Gate webhook result when RUN_SONAR is enabled.')
        booleanParam(name: 'RUN_DOCKER_TESTS', defaultValue: false, description: 'Build the Docker Compose stack and run browser tests against it (requires Docker Desktop and Jenkins Docker access).')
        string(name: 'DOCKER_APP_PORT', defaultValue: '8081', description: 'Host port for the Docker frontend. Keep 8081 to avoid ports 5500 and 8080.')
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm
                echo 'Repository checked out successfully.'
            }
        }

        stage('Verify Windows Environment') {
            steps {
                echo 'Checking Java, Maven, Python, Git and Chrome...'

                bat 'java -version'
                bat 'mvn -version'
                bat '"%PYTHON_EXE%" --version'
                bat 'git --version'

                powershell '''
                    $chrome = Join-Path $env:ProgramFiles 'Google/Chrome/Application/chrome.exe'

                    if (!(Test-Path -LiteralPath $chrome -PathType Leaf)) {
                        throw "Google Chrome was not found at: $chrome"
                    }

                    $chromeVersion = (Get-Item -LiteralPath $chrome).VersionInfo.ProductVersion

                    if ([string]::IsNullOrWhiteSpace($chromeVersion)) {
                        throw "Unable to read Google Chrome version."
                    }

                    Write-Host "Google Chrome version: $chromeVersion"
                '''

                echo 'Environment verification completed.'
            }
        }

        stage('Backend Build and Tests') {
            steps {
                echo 'Building backend and running JUnit tests...'

                dir('backend') {
                    bat 'mvn -B clean verify'
                }
            }
        }

        stage('SonarQube Analysis') {
            when {
                expression { params.RUN_SONAR }
            }
            steps {
                echo "Running SonarQube analysis using Jenkins installation: ${params.SONARQUBE_SERVER}"

                withSonarQubeEnv("${params.SONARQUBE_SERVER}") {
                    dir('backend') {
                        bat 'mvn -B org.sonarsource.scanner.maven:sonar-maven-plugin:5.8.0.7211:sonar -Dsonar.projectKey=expense-tracker -Dsonar.projectName=ExpenseTracker'
                    }
                }
            }
        }

        stage('SonarQube Quality Gate') {
            when {
                expression { params.RUN_SONAR && params.WAIT_FOR_QUALITY_GATE }
            }
            options {
                timeout(time: 10, unit: 'MINUTES')
            }
            steps {
                echo 'Waiting for the SonarQube Quality Gate webhook...'
                waitForQualityGate abortPipeline: true
            }
        }

        stage('Start Backend and Frontend') {
            options {
                timeout(time: 9, unit: 'MINUTES')
            }

            steps {
                echo 'Starting Spring Boot backend and frontend server using detached Python processes...'

                powershell '''
                    $ErrorActionPreference = "Stop"

                    # Check that both required ports are available before starting either application.
                    foreach ($port in @(8080, 5500)) {
                        $listeners = @(
                            Get-NetTCPConnection `
                                -LocalPort $port `
                                -State Listen `
                                -ErrorAction SilentlyContinue
                        )

                        if ($listeners.Count -gt 0) {
                            $owners = @(
                                $listeners |
                                Select-Object -ExpandProperty OwningProcess -Unique
                            )

                            throw "Port $port is already in use. Process ID(s): $($owners -join ', ')"
                        }
                    }

                    # Verify the Python executable configured for the Jenkins service.
                    $pythonExe = $env:PYTHON_EXE

                    if ([string]::IsNullOrWhiteSpace($pythonExe) -or
                        !(Test-Path -LiteralPath $pythonExe -PathType Leaf)) {
                        throw "Python executable not found: $pythonExe"
                    }

                    # Create a temporary Python launcher. It starts both application
                    # processes with Windows detached-process flags, so Jenkins does
                    # not wait for the long-running servers to exit.
                    $launcher = @'
import os
import subprocess
import time
import urllib.request
from pathlib import Path

workspace = Path(os.environ["WORKSPACE"])
python_exe = Path(os.environ["PYTHON_EXE"])
backend_jar = workspace / "backend" / "target" / "expense-tracker-0.0.1-SNAPSHOT.jar"
frontend_dir = workspace / "frontend"

if not backend_jar.is_file():
    raise FileNotFoundError(f"Backend JAR not found: {backend_jar}")

if not python_exe.is_file():
    raise FileNotFoundError(f"Python executable not found: {python_exe}")

if not frontend_dir.is_dir():
    raise NotADirectoryError(f"Frontend directory not found: {frontend_dir}")

# This combination was verified successfully in the Windows Jenkins diagnostic job.
detached_flags = subprocess.DETACHED_PROCESS | subprocess.CREATE_NEW_PROCESS_GROUP


def launch_application(name, command, stdout_file, stderr_file, pid_file):
    # Redirect all standard streams to files / DEVNULL so the child does not
    # retain Jenkins' console or input handles.
    with stdout_file.open("wb") as stdout_handle, stderr_file.open("wb") as stderr_handle:
        process = subprocess.Popen(
            command,
            cwd=str(workspace),
            stdin=subprocess.DEVNULL,
            stdout=stdout_handle,
            stderr=stderr_handle,
            creationflags=detached_flags,
            close_fds=True,
        )

    pid_file.write_text(str(process.pid), encoding="ascii")
    print(f"{name} started. PID: {process.pid}", flush=True)
    return process


def read_log_tail(path, max_lines=40):
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
        return "\\n".join(lines[-max_lines:]) or "(Log file is empty)"
    except OSError as error:
        return f"(Unable to read log: {error})"


def wait_for_http(name, url, timeout_seconds, process, stdout_file, stderr_file):
    deadline = time.monotonic() + timeout_seconds
    last_error = "No response received yet"

    while time.monotonic() < deadline:
        exit_code = process.poll()
        if exit_code is not None:
            raise RuntimeError(
                f"{name} exited before becoming ready (exit code {exit_code}).\\n"
                f"STDOUT:\\n{read_log_tail(stdout_file)}\\n"
                f"STDERR:\\n{read_log_tail(stderr_file)}"
            )

        try:
            with urllib.request.urlopen(url, timeout=3) as response:
                if response.status == 200:
                    print(f"{name} is responding successfully at {url}.", flush=True)
                    return
                last_error = f"Unexpected HTTP status: {response.status}"
        except Exception as error:
            last_error = repr(error)

        time.sleep(2)

    raise TimeoutError(
        f"{name} did not become ready within {timeout_seconds} seconds. "
        f"Last request error: {last_error}\\n"
        f"STDOUT:\\n{read_log_tail(stdout_file)}\\n"
        f"STDERR:\\n{read_log_tail(stderr_file)}"
    )


backend_stdout = workspace / "backend-jenkins.out.log"
backend_stderr = workspace / "backend-jenkins.err.log"
frontend_stdout = workspace / "frontend-jenkins.out.log"
frontend_stderr = workspace / "frontend-jenkins.err.log"

backend = launch_application(
    "Backend",
    ["java.exe", "-jar", str(backend_jar)],
    backend_stdout,
    backend_stderr,
    workspace / ".backend.pid",
)

frontend = launch_application(
    "Frontend",
    [
        str(python_exe),
        "-m",
        "http.server",
        "5500",
        "--bind",
        "127.0.0.1",
        "--directory",
        str(frontend_dir),
    ],
    frontend_stdout,
    frontend_stderr,
    workspace / ".frontend.pid",
)

# The backend may need time to initialize Spring Boot. The stage timeout
# is longer than these readiness limits to leave room for Jenkins overhead.
wait_for_http(
    "Backend",
    "http://127.0.0.1:8080/api/expenses",
    300,
    backend,
    backend_stdout,
    backend_stderr,
)

wait_for_http(
    "Frontend",
    "http://127.0.0.1:5500/",
    45,
    frontend,
    frontend_stdout,
    frontend_stderr,
)

print("Backend and frontend are ready for Selenium tests.", flush=True)
'@

                    $launcherPath = Join-Path $env:WORKSPACE '.jenkins-start-apps.py'
                    Set-Content -LiteralPath $launcherPath -Value $launcher -Encoding UTF8

                    # Run only the short-lived launcher in the foreground.
                    # The backend and frontend remain detached in their own processes.
                    & $pythonExe $launcherPath

                    if ($LASTEXITCODE -ne 0) {
                        throw "Python application launcher failed with exit code $LASTEXITCODE"
                    }
                '''

                echo 'Backend and frontend startup completed successfully.'
            }
        }

        stage('Docker Compose Integration') {
            when {
                expression { params.RUN_DOCKER_TESTS }
            }
            options {
                timeout(time: 20, unit: 'MINUTES')
            }
            steps {
                script {
                    withEnv(["APP_PORT=${params.DOCKER_APP_PORT}"]) {
                        try {
                            echo 'Checking Docker and building the Compose application...'
                            bat 'docker version'
                            bat 'docker compose version'

                            powershell '''
                                if ($env:APP_PORT -notmatch '^\\d{2,5}
            options {
                timeout(time: 10, unit: 'MINUTES')
            }

            steps {
                echo 'Running Selenium browser automation tests...'

                timeout(time: 10, unit: 'MINUTES') {
                    dir('selenium-testing') {
                        bat 'mvn -B clean test'
                    }
                }
            }
        }
    }

    post {
        always {
            if (params.RUN_DOCKER_TESTS) {
                echo 'Ensuring Docker Compose containers are stopped...'
                bat(returnStatus: true, script: 'docker compose down --remove-orphans')
            }

            echo 'Cleaning up application processes and publishing test reports...'

            powershell(
                returnStatus: true,
                script: '''
                    $taskkill = Join-Path $env:SystemRoot 'System32/taskkill.exe'

                    # Terminate backend and frontend process trees.
                    foreach ($name in @('.backend.pid', '.frontend.pid')) {

                        $pidFile = Join-Path $env:WORKSPACE $name

                        if (Test-Path -LiteralPath $pidFile) {

                            $rawPid = Get-Content -LiteralPath $pidFile |
                                Select-Object -First 1

                            if ($rawPid -match '^[0-9]+$') {

                                $processId = [int]$rawPid

                                # /T terminates child processes as well.
                                # /F forces termination.
                                $killOutput = & $taskkill `
                                    /PID $processId `
                                    /T `
                                    /F 2>&1

                                $killExitCode = $LASTEXITCODE

                                if ($killExitCode -eq 0) {
                                    Write-Host "Successfully terminated process tree: $processId"
                                }
                                else {
                                    Write-Host "Process tree $processId may already have stopped or exited."
                                    Write-Host ($killOutput -join ' ')
                                }
                            }
                            else {
                                Write-Host "Invalid PID found in $name"
                            }

                            Remove-Item -LiteralPath $pidFile -Force
                        }
                    }

                    # Remove temporary startup files.
                    $launcher = Join-Path $env:WORKSPACE '.jenkins-start-apps.py'

                    if (Test-Path -LiteralPath $launcher) {
                        Remove-Item -LiteralPath $launcher -Force
                    }

                    $emptyInput = Join-Path $env:WORKSPACE '.jenkins-empty.stdin'

                    if (Test-Path -LiteralPath $emptyInput) {
                        Remove-Item -LiteralPath $emptyInput -Force
                    }

                    Write-Host 'Application process cleanup completed.'
                '''
            )

            junit(
                allowEmptyResults: true,
                testResults: '**/target/surefire-reports/TEST-*.xml'
            )

            publishHTML(target: [
                allowMissing: true,
                alwaysLinkToLastBuild: true,
                keepAll: true,
                reportDir: 'selenium-testing/target/surefire-reports',
                reportFiles: 'index.html',
                reportName: 'Selenium TestNG Report'
            ])

            archiveArtifacts(
                artifacts: '*-jenkins*.log',
                allowEmptyArchive: true
            )
        }
    }
}
 -or
                                    [int]$env:APP_PORT -lt 1024 -or
                                    [int]$env:APP_PORT -gt 65535) {
                                    throw "DOCKER_APP_PORT must be a TCP port between 1024 and 65535."
                                }
                            '''

                            bat 'docker compose up -d --build'

                            powershell '''
                                $ErrorActionPreference = "Stop"
                                $baseUrl = "http://127.0.0.1:$env:APP_PORT"
                                $ready = $false

                                for ($i = 0; $i -lt 45; $i++) {
                                    try {
                                        $response = Invoke-WebRequest -Uri "$baseUrl/" -UseBasicParsing -TimeoutSec 3
                                        if ($response.StatusCode -eq 200) {
                                            $ready = $true
                                            break
                                        }
                                    }
                                    catch {
                                        Start-Sleep -Seconds 2
                                    }
                                }

                                if (!$ready) {
                                    docker compose ps
                                    docker compose logs --tail 80
                                    throw "Docker frontend did not become ready at $baseUrl"
                                }

                                $api = Invoke-WebRequest -Uri "$baseUrl/api/expenses" -UseBasicParsing -TimeoutSec 10
                                if ($api.StatusCode -ne 200) {
                                    throw "Docker backend API health check failed."
                                }

                                Write-Host "Docker frontend and proxied backend are responding at $baseUrl."
                            '''

                            dir('selenium-testing') {
                                bat "mvn -B clean test -Dapp.base.url=http://127.0.0.1:${params.DOCKER_APP_PORT}"
                            }
                        }
                        finally {
                            echo 'Stopping Docker Compose containers...'
                            bat(returnStatus: true, script: 'docker compose down --remove-orphans')
                        }
                    }
                }
            }
        }

        stage('Selenium and TestNG Tests') {
            options {
                timeout(time: 10, unit: 'MINUTES')
            }

            steps {
                echo 'Running Selenium browser automation tests...'

                timeout(time: 10, unit: 'MINUTES') {
                    dir('selenium-testing') {
                        bat 'mvn -B clean test'
                    }
                }
            }
        }
    }

    post {
        always {
            echo 'Cleaning up application processes and publishing test reports...'

            powershell(
                returnStatus: true,
                script: '''
                    $taskkill = Join-Path $env:SystemRoot 'System32/taskkill.exe'

                    # Terminate backend and frontend process trees.
                    foreach ($name in @('.backend.pid', '.frontend.pid')) {

                        $pidFile = Join-Path $env:WORKSPACE $name

                        if (Test-Path -LiteralPath $pidFile) {

                            $rawPid = Get-Content -LiteralPath $pidFile |
                                Select-Object -First 1

                            if ($rawPid -match '^[0-9]+$') {

                                $processId = [int]$rawPid

                                # /T terminates child processes as well.
                                # /F forces termination.
                                $killOutput = & $taskkill `
                                    /PID $processId `
                                    /T `
                                    /F 2>&1

                                $killExitCode = $LASTEXITCODE

                                if ($killExitCode -eq 0) {
                                    Write-Host "Successfully terminated process tree: $processId"
                                }
                                else {
                                    Write-Host "Process tree $processId may already have stopped or exited."
                                    Write-Host ($killOutput -join ' ')
                                }
                            }
                            else {
                                Write-Host "Invalid PID found in $name"
                            }

                            Remove-Item -LiteralPath $pidFile -Force
                        }
                    }

                    # Remove temporary startup files.
                    $launcher = Join-Path $env:WORKSPACE '.jenkins-start-apps.py'

                    if (Test-Path -LiteralPath $launcher) {
                        Remove-Item -LiteralPath $launcher -Force
                    }

                    $emptyInput = Join-Path $env:WORKSPACE '.jenkins-empty.stdin'

                    if (Test-Path -LiteralPath $emptyInput) {
                        Remove-Item -LiteralPath $emptyInput -Force
                    }

                    Write-Host 'Application process cleanup completed.'
                '''
            )

            junit(
                allowEmptyResults: true,
                testResults: '**/target/surefire-reports/TEST-*.xml'
            )

            publishHTML(target: [
                allowMissing: true,
                alwaysLinkToLastBuild: true,
                keepAll: true,
                reportDir: 'selenium-testing/target/surefire-reports',
                reportFiles: 'index.html',
                reportName: 'Selenium TestNG Report'
            ])

            archiveArtifacts(
                artifacts: '*-jenkins*.log',
                allowEmptyArchive: true
            )
        }
    }
}
