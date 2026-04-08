# helper script to generate reliability evidence file with configurable parameters, and optionally run validation tests against SLO thresholds

param(
    [string]$EvidenceFile = "src/test/output/reliability-evidence.properties",
    [double]$StandardHours = 10,
    [double]$ReleaseHours = 24,
    [double]$SessionSeconds = 5,
    [int]$CoreCycles = 300,
    [double]$CoreSessionSeconds = 0.2,
    [int]$SaveOps = 2000,
    [switch]$Validate
)

$ErrorActionPreference = "Stop"

Write-Host "Generating reliability evidence file: $EvidenceFile"
.\mvnw.cmd test `
    -DgenerateReliabilityEvidence=true `
    "-DreliabilityEvidenceFile=$EvidenceFile" `
    "-DreliabilityAutoStandardHours=$StandardHours" `
    "-DreliabilityAutoReleaseHours=$ReleaseHours" `
    "-DreliabilityAutoSessionSeconds=$SessionSeconds" `
    "-DreliabilityAutoCoreCycles=$CoreCycles" `
    "-DreliabilityAutoCoreSessionSeconds=$CoreSessionSeconds" `
    "-DreliabilityAutoSaveOps=$SaveOps" `
    -Dtest=ReliabilityEvidenceAutoGenerationTest

if ($Validate) {
    Write-Host "Validating generated evidence against SLO thresholds"
    .\mvnw.cmd test `
        -DrunReliabilityEvidenceTests=true `
        "-DreliabilityEvidenceFile=$EvidenceFile" `
        -Dtest=ReliabilitySloEvidenceTest
}

Write-Host "Done. Evidence written to: $EvidenceFile"
