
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
            options {
                timeout(time: 7, unit: 'MINUTES')
            }

            steps {
                echo 'Starting Spring Boot backend and frontend server...'

                powershell '''
                    $ErrorActionPreference = "Stop"

                    # Check that both required ports are available.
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

                    # Create an empty input file.
                    # This prevents background applications from inheriting
                    # Jenkins' standard input stream.
                    $emptyInput = Join-Path $env:WORKSPACE '.jenkins-empty.stdin'

                    [System.IO.File]::WriteAllText(
                        $emptyInput,
                        [string]::Empty
                    )

                    # Locate the executable backend JAR.
                    $backendJar = Join-Path $env:WORKSPACE 'backend/target/expense-tracker-0.0.1-SNAPSHOT.jar'

                    if (!(Test-Path -LiteralPath $backendJar -PathType Leaf)) {
                        throw "Backend JAR not found: $backendJar"
                    }

                    # Prepare backend log files.
                    $backendOut = Join-Path $env:WORKSPACE 'backend-jenkins.out.log'
                    $backendErr = Join-Path $env:WORKSPACE 'backend-jenkins.err.log'

                    # Start the Spring Boot backend as a detached process.
                    $backendArgs = "-jar `"$backendJar`""

                    $backend = Start-Process `
                        -FilePath 'java.exe' `
                        -ArgumentList $backendArgs `
                        -WorkingDirectory $env:WORKSPACE `
                        -PassThru `
                        -WindowStyle Hidden `
                        -RedirectStandardInput $emptyInput `
                        -RedirectStandardOutput $backendOut `
                        -RedirectStandardError $backendErr

                    Set-Content `
                        -Path (Join-Path $env:WORKSPACE '.backend.pid') `
                        -Value $backend.Id

                    Write-Host "Backend process started. PID: $($backend.Id)"

                    # Verify Python executable.
                    $pythonExe = $env:PYTHON_EXE

                    if ([string]::IsNullOrWhiteSpace($pythonExe) -or
                        !(Test-Path -LiteralPath $pythonExe -PathType Leaf)) {
                        throw "Python executable not found: $pythonExe"
                    }

                    & $pythonExe --version

                    if ($LASTEXITCODE -ne 0) {
                        throw "Python execution failed."
                    }

                    # Prepare frontend log files.
                    $frontendDir = Join-Path $env:WORKSPACE 'frontend'
                    $frontendOut = Join-Path $env:WORKSPACE 'frontend-jenkins.out.log'
                    $frontendErr = Join-Path $env:WORKSPACE 'frontend-jenkins.err.log'

                    # Start the frontend HTTP server as a detached process.
                    $frontendArgs = "-m http.server 5500 --bind 127.0.0.1 --directory `"$frontendDir`""

                    $frontend = Start-Process `
                        -FilePath $pythonExe `
                        -ArgumentList $frontendArgs `
                        -WorkingDirectory $env:WORKSPACE `
                        -PassThru `
                        -WindowStyle Hidden `
                        -RedirectStandardInput $emptyInput `
                        -RedirectStandardOutput $frontendOut `
                        -RedirectStandardError $frontendErr

                    Set-Content `
                        -Path (Join-Path $env:WORKSPACE '.frontend.pid') `
                        -Value $frontend.Id

                    Write-Host "Frontend process started. PID: $($frontend.Id)"

                    # Wait for the backend API to become ready.
                    $backendReady = $false

                    for ($i = 0; $i -lt 60; $i++) {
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

                    # Wait for the frontend HTTP server to become ready.
                    $frontendReady = $false

                    for ($i = 0; $i -lt 15; $i++) {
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

                    # Explicitly terminate the startup PowerShell process
                    # with a success exit code after completing initialization.
                    exit 0
                '''

                echo 'Backend and frontend startup step completed successfully.'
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

                    # Remove the temporary standard input file.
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
