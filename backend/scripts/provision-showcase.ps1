# Windows PowerShell 5.1+. Run from the matching checkout after Flyway and before public traffic.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^ep-[a-z0-9-]+(\.[a-z0-9-]+)+\.neon\.tech$')]
    [string]$NeonHost,
    [Parameter(Mandatory)][ValidatePattern('^[a-f0-9]{32}$')][string]$MediaId,
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z0-9_-]{1,100}$')][string]$CloudName,
    [Parameter(Mandatory)][string]$ImageRoot,
    [switch]$Apply
)
$ErrorActionPreference = 'Stop'
if ($NeonHost -match '-pooler\.') { throw 'Use the direct Neon endpoint.' }
$jar = Get-Item -LiteralPath (Join-Path $PSScriptRoot '..\target\estatevista-backend-0.1.0-SNAPSHOT.jar')
$root = Get-Item -LiteralPath $ImageRoot
if (!$root.PSIsContainer) { throw 'ImageRoot must be a directory.' }
$folder = "estatevista/showcase-$MediaId"
$records = Join-Path $env:LOCALAPPDATA 'EstateVista\showcase'
[void][IO.Directory]::CreateDirectory($records)
$manifest = Join-Path $records "$CloudName-$MediaId.txt"

function Read-ProvisioningSecret([string]$Prompt) {
    $protectedValue = Read-Host $Prompt -AsSecureString
    if (!$protectedValue.Length) { throw 'A nonempty value is required.' }
    return [Net.NetworkCredential]::new('', $protectedValue).Password
}

# Use an isolated child environment so Spring overrides, JVM options and mail
# credentials from the operator session cannot change the target or the plan.
$launch = [Diagnostics.ProcessStartInfo]::new()
$launch.FileName = (Get-Command java.exe -CommandType Application | Select-Object -First 1).Source
$launch.UseShellExecute = $false
$launch.WorkingDirectory = $records
$vars = $launch.EnvironmentVariables
$vars.Clear()
foreach ($name in 'SystemRoot','TEMP','TMP','USERPROFILE','APPDATA','LOCALAPPDATA','PATH') {
    $vars[$name] = [Environment]::GetEnvironmentVariable($name)
}
$vars['SPRING_CONFIG_LOCATION'] = 'classpath:/'
$vars['SPRING_PROFILES_ACTIVE'] = 'showcase'
$vars['SHOWCASE_HOST'] = $NeonHost
$vars['SHOWCASE_MANIFEST'] = $manifest
$vars['DB_URL'] = "jdbc:postgresql://$($NeonHost):5432/estatevista_showcase?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10"
$vars['DB_USERNAME'] = 'estatevista_app'
$vars['DB_POOL_SIZE'] = '3'
$vars['CLOUDINARY_ENABLED'] = 'true'
$vars['CLOUDINARY_CLOUD_NAME'] = $CloudName
$vars['CLOUDINARY_FOLDER'] = $folder
$vars['SEED_IMAGE_DIR'] = $root.FullName
$command = '-jar "' + $jar.FullName + '" seed-full --images --confirm-database=estatevista_showcase'
Write-Host "Check Neon project and branch for $NeonHost / estatevista_showcase / estatevista_app"
Write-Host "Check Cloudinary environment $CloudName and unique prefix $folder"
Write-Host "Planned media inventory $manifest"
try {
    $vars['DB_PASSWORD'] = Read-ProvisioningSecret 'Neon role password'
    $vars['CLOUDINARY_API_KEY'] = Read-ProvisioningSecret 'Cloudinary API key'
    $vars['CLOUDINARY_API_SECRET'] = Read-ProvisioningSecret 'Cloudinary API secret'
    $launch.Arguments = "$command --dry-run"
    $preview = [Diagnostics.Process]::Start($launch)
    $preview.WaitForExit()
    if ($preview.ExitCode -ne 0) { throw 'Preview failed. Resolve blockers before retrying.' }
    if (!$Apply) { return }

    $expected = "APPLY $NeonHost/estatevista_showcase $CloudName/$folder"
    if ((Read-Host "Type exactly $expected") -cne $expected) { throw 'Target not confirmed.' }
    $vars['SHOWCASE_CONFIRM_HOST'] = $NeonHost
    foreach ($role in 'ADMIN','AGENT','BUYER') {
        $vars["SEED_$($role)_PASSWORD"] = Read-ProvisioningSecret "Saved password manager value for $role (24-64 printable non-space ASCII)"
    }
    $launch.Arguments = $command
    $run = [Diagnostics.Process]::Start($launch)
    $run.WaitForExit()
    if ($run.ExitCode -ne 0) { throw 'Apply failed. Reconcile database and media inventory before retry.' }
} finally {
    $vars.Clear()
}
