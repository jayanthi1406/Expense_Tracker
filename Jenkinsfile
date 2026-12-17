
pipeline {
    agent any

    environment {
        PYTHON_EXE = 'C:/Users/pjaya/AppData/Local/Python/pythoncore-3.11-64/python.exe'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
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

        stage('Start Backend and Frontend') {
            steps {
                echo 'Starting Spring Boot backend and frontend server...'

                powershell '''
                    $ErrorActionPreference = "Stop"

                    # Ensure the required ports are available.
                    foreach ($port in @(8080, 5500)) {
                        if (Test-NetConnection 127.0.0.1 -Port $port -InformationLevel Quiet) {
                            throw "Port $port is already in use. Stop the existing application before running Jenkins."
                        }
                    }

                    # Locate the executable backend JAR.
                    $backendJar = Join-Path $env:WORKSPACE 'backend/target/expense-tracker-0.0.1-SNAPSHOT.jar'

                    if (!(Test-Path -LiteralPath $backendJar -PathType Leaf)) {
                        throw "Backend JAR not found: $backendJar"
                    }

                    # Start the Spring Boot backend.
                    $backendOut = Join-Path $env:WORKSPACE 'backend-jenkins.out.log'
                    $backendErr = Join-Path $env:WORKSPACE 'backend-jenkins.err.log'

                    $backendArgs = "-jar `"$backendJar`""

                    $backend = Start-Process `
                        -FilePath 'java.exe' `
                        -ArgumentList $backendArgs `
                        -WorkingDirectory $env:WORKSPACE `
                        -PassThru `
                        -WindowStyle Hidden `
                        -RedirectStandardOutput $backendOut `
                        -RedirectStandardError $backendErr

                    Set-Content -Path (Join-Path $env:WORKSPACE '.backend.pid') -Value $backend.Id

                    Write-Host "Backend process started. PID: $($backend.Id)"

                    # Locate and verify Python 3.
                    $pythonExe = $env:PYTHON_EXE

                    if ([string]::IsNullOrWhiteSpace($pythonExe) -or
                        !(Test-Path -LiteralPath $pythonExe -PathType Leaf)) {
                        throw "Python executable not found: $pythonExe"
                    }

                    & $pythonExe --version

                    if ($LASTEXITCODE -ne 0) {
                        throw "Python execution failed."
                    }

                    # Start the frontend HTTP server.
                    $frontendDir = Join-Path $env:WORKSPACE 'frontend'
                    $frontendOut = Join-Path $env:WORKSPACE 'frontend-jenkins.out.log'
                    $frontendErr = Join-Path $env:WORKSPACE 'frontend-jenkins.err.log'

                    $frontendArgs = "-m http.server 5500 --bind 127.0.0.1 --directory `"$frontendDir`""

                    $frontend = Start-Process `
                        -FilePath $pythonExe `
                        -ArgumentList $frontendArgs `
                        -WorkingDirectory $env:WORKSPACE `
                        -PassThru `
                        -WindowStyle Hidden `
                        -RedirectStandardOutput $frontendOut `
                        -RedirectStandardError $frontendErr

                    Set-Content -Path (Join-Path $env:WORKSPACE '.frontend.pid') -Value $frontend.Id

                    Write-Host "Frontend process started. PID: $($frontend.Id)"

                    # Wait for the backend API to become ready.
                    $backendReady = $false

                    for ($i = 0; $i -lt 60; $i++) {
                        if (!(Get-Process -Id $backend.Id -ErrorAction SilentlyContinue)) {
                            break
                        }

                        try {
                            $response = Invoke-WebRequest `
                                -Uri 'http://127.0.0.1:8080/api/expenses' `
                                -UseBasicParsing `
                                -TimeoutSec 3

                            if ($response.StatusCode -eq 200) {
                                $backendReady = $true
                                break
                            }
                        }
                        catch {
                            Start-Sleep -Seconds 2
                        }
                    }

                    if (!$backendReady) {
                        Write-Host 'Backend startup logs:'

                        if (Test-Path $backendOut) {
                            Get-Content $backendOut -Tail 40
                        }

                        if (Test-Path $backendErr) {
                            Get-Content $backendErr -Tail 40
                        }

                        throw 'Backend did not become ready on port 8080.'
                    }

                    Write-Host 'Backend API is responding successfully.'

                    # Wait for the frontend to become ready.
                    $frontendReady = $false

                    for ($i = 0; $i -lt 15; $i++) {
                        if (!(Get-Process -Id $frontend.Id -ErrorAction SilentlyContinue)) {
                            break
                        }

                        try {
                            $response = Invoke-WebRequest `
                                -Uri 'http://127.0.0.1:5500/' `
                                -UseBasicParsing `
                                -TimeoutSec 3

                            if ($response.StatusCode -eq 200) {
                                $frontendReady = $true
                                break
                            }
                        }
                        catch {
                            Start-Sleep -Seconds 2
                        }
                    }

                    if (!$frontendReady) {
                        if (Test-Path $frontendErr) {
                            Get-Content $frontendErr -Tail 40
                        }

                        throw 'Frontend did not become ready on port 5500.'
                    }

                    Write-Host 'Frontend server is responding successfully.'
                    Write-Host 'Backend and frontend are ready for Selenium tests.'
                '''
            }
        }

        stage('Selenium and TestNG Tests') {
            steps {
                echo 'Running Selenium browser automation tests...'

                dir('selenium-testing') {
                    bat 'mvn -B clean test'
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
                    foreach ($name in @('.backend.pid', '.frontend.pid')) {
                        $pidFile = Join-Path $env:WORKSPACE $name

                        if (Test-Path -LiteralPath $pidFile) {
                            $rawPid = Get-Content -LiteralPath $pidFile |
                                Select-Object -First 1

                            if ($rawPid -match '^[0-9]+$') {
                                $processId = [int]$rawPid

                                Stop-Process `
                                    -Id $processId `
                                    -Force `
                                    -ErrorAction SilentlyContinue

                                Write-Host "Stopped process ID: $processId"
                            }

                            Remove-Item -LiteralPath $pidFile -Force
                        }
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
