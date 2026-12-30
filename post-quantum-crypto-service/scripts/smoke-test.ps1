# End-to-end smoke test against a running instance.
# Usage: powershell -File scripts/smoke-test.ps1 [-BaseUrl http://localhost:8080]
param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"

$alg = Invoke-RestMethod -Uri "$BaseUrl/api/pq/algorithms"
Write-Host "ALGORITHMS: $($alg | ConvertTo-Json -Compress -Depth 5)"

$key = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/keys" -ContentType "application/json" `
    -Body '{"type":"ML-KEM","algorithm":"ML-KEM-768"}'
Write-Host "KEY: id=$($key.keyId) alg=$($key.algorithm) pubLenB64=$($key.publicKey.Length) privLenB64=$($key.privateKey.Length)"

$plaintext = "Hello from the post-quantum world!"
$encBody = @{ keyId = $key.keyId; plaintext = $plaintext; aad = "order-42" } | ConvertTo-Json -Compress
$payload = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/encrypt" -ContentType "application/json" -Body $encBody
Write-Host "ENCRYPTED: version=$($payload.version) alg=$($payload.algorithm) kemCtB64Len=$($payload.kemCiphertext.Length) ctB64Len=$($payload.ciphertext.Length)"

$decBody = @{ keyId = $key.keyId; payload = $payload } | ConvertTo-Json -Compress -Depth 5
$dec = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/decrypt" -ContentType "application/json" -Body $decBody
Write-Host "DECRYPTED: $($dec.plaintext)"
if ($dec.plaintext -ne $plaintext) { throw "Plaintext mismatch!" }

$dsa = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/keys" -ContentType "application/json" `
    -Body '{"type":"ML-DSA","algorithm":"ML-DSA-65"}'
$signBody = @{ keyId = $dsa.keyId; message = "I authorize this transfer" } | ConvertTo-Json -Compress
$sig = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/sign" -ContentType "application/json" -Body $signBody
Write-Host "SIGNED: alg=$($sig.algorithm) sigB64Len=$($sig.signature.Length)"

$verBody = @{ keyId = $dsa.keyId; message = "I authorize this transfer"; signature = $sig.signature } | ConvertTo-Json -Compress
$ver = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/verify" -ContentType "application/json" -Body $verBody
Write-Host "VERIFIED: valid=$($ver.valid) alg=$($ver.algorithm)"
if (-not $ver.valid) { throw "Signature should be valid!" }

$tampered = $payload.PSObject.Copy()
$first = $payload.ciphertext.Substring(0, 1)
$replacement = if ($first -eq "A") { "B" } else { "A" }
$tampered.ciphertext = $replacement + $payload.ciphertext.Substring(1)
try {
    $badBody = @{ keyId = $key.keyId; payload = $tampered } | ConvertTo-Json -Compress -Depth 5
    Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/pq/decrypt" -ContentType "application/json" -Body $badBody | Out-Null
    throw "Tampered ciphertext unexpectedly decrypted!"
} catch {
    $status = [int]$_.Exception.Response.StatusCode
    Write-Host "TAMPER: rejected with HTTP $status"
    if ($status -ne 400) { throw }
}

Write-Host "SMOKE TEST PASSED"
