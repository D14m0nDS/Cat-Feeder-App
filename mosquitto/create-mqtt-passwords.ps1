# Creates two MQTT passwords without printing them.
# Writes mosquitto/config/mqtt.local.env and mosquitto/config/passwords.
# Does not restart Mosquitto and does not change who can connect.

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $root "docker-compose.yml"))) {
    $root = $PSScriptRoot
}
Set-Location $root

function New-MqttPassword {
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return [Convert]::ToBase64String($bytes).TrimEnd("=").Replace("+", "-").Replace("/", "_")
}

$apiPassword = New-MqttPassword
$devicePassword = New-MqttPassword
$localEnv = Join-Path $root "mosquitto\config\mqtt.local.env"
$utf8 = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText(
    $localEnv,
    "MQTT_USERNAME=catfeeder-api`nMQTT_PASSWORD=$apiPassword`nMQTT_DEVICE_USERNAME=catfeeder-device`nMQTT_DEVICE_PASSWORD=$devicePassword`n",
    $utf8
)

docker exec -e API_PASS="$apiPassword" -e DEV_PASS="$devicePassword" cat-feeder-mqtt sh -c 'mosquitto_passwd -b -c /mosquitto/config/passwords catfeeder-api "$API_PASS" && mosquitto_passwd -b /mosquitto/config/passwords catfeeder-device "$DEV_PASS"'
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

docker exec -u root cat-feeder-mqtt sh -c 'chown mosquitto:mosquitto /mosquitto/config/passwords && chmod 600 /mosquitto/config/passwords'
if ($LASTEXITCODE -ne 0) {
    Write-Host "password-file-created-chmod-failed"
    exit 0
}
Write-Host "password-file-created"
