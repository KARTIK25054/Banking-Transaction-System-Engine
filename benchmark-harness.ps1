# Benchmark Runner Script for High-Concurrency Banking Transaction Engine
# Author: kartik-2502 <kartikpal2502@gmail.com>

param(
    [int]$Threads = 20,
    [int]$Transactions = 50000,
    [string]$LogProfile = "benchmark",
    [string]$SimulationRunId = ("SIM-" + (Get-Date -Format "yyyyMMddHHmmss"))
)

Write-Host "========================================================================" -ForegroundColor Cyan
Write-Host "  BANKING TRANSACTION SYSTEM - HIGH CONCURRENCY BENCHMARK HARNESS" -ForegroundColor Cyan
Write-Host "========================================================================" -ForegroundColor Cyan
Write-Host " Simulation Run ID  : $SimulationRunId" -ForegroundColor Yellow
Write-Host " Target Concurrency : $Threads Threads" -ForegroundColor Yellow
Write-Host " Target Volume      : $Transactions Transactions" -ForegroundColor Yellow
Write-Host " Logging Profile    : $LogProfile" -ForegroundColor Yellow
Write-Host "========================================================================" -ForegroundColor Cyan

$mavenPath = "D:\Users\kfork\Downloads\apache-maven-3.9.11-bin\apache-maven-3.9.11\bin\mvn.cmd"
$backendDir = "$PSScriptRoot\backend"

Set-Location $backendDir

Write-Host "Executing HighConcurrencyBenchmarkTest#testConfigurableTransactionSimulation via Maven..." -ForegroundColor Green
& $mavenPath test -Dtest=HighConcurrencyBenchmarkTest#testConfigurableTransactionSimulation "-Dsimulation.volume=$Transactions" "-Dsimulation.threads=$Threads" "-Dsimulation.runId=$SimulationRunId" "-Dspring.profiles.active=$LogProfile"

Write-Host "`nBenchmark execution complete! Review reports in backend/target/surefire-reports/" -ForegroundColor Cyan
