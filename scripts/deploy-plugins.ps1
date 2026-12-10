[CmdletBinding(SupportsShouldProcess = $true)]
param(
  [string]$NetworkPath,
  [string]$ManifestPath,
  [ValidateSet('wild-core', 'wild-proxy-core', 'wild-login', 'wild-lobby', 'wild-academy', 'wild-hg', 'wild-duels', 'wild-hg-room', 'wild-duels-room')]
  [string[]]$Plugin,
  [switch]$ValidateOnly
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = Split-Path -Parent $PSScriptRoot
if (!$NetworkPath) {
  $NetworkPath = Join-Path (Split-Path -Parent $repositoryRoot) 'Network'
}
$networkRoot = (Resolve-Path -LiteralPath $NetworkPath).Path.TrimEnd('\', '/')
$release = Join-Path $repositoryRoot 'build/release/plugins'
if (!$ManifestPath) {
  $ManifestPath = Join-Path $repositoryRoot 'config/network-servers.local.json'
}
if (!(Test-Path -LiteralPath $ManifestPath -PathType Leaf)) {
  throw 'Create config/network-servers.local.json from config/network-servers.example.json or pass -ManifestPath.'
}
$manifest = Get-Content -LiteralPath $ManifestPath -Raw | ConvertFrom-Json

function Resolve-NetworkChild([string]$RelativePath) {
  if ([IO.Path]::IsPathRooted($RelativePath)) { throw 'Expected a relative network path.' }
  $resolved = [IO.Path]::GetFullPath((Join-Path $networkRoot $RelativePath))
  if (!$resolved.StartsWith($networkRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw "Path outside Network: $RelativePath"
  }
  return $resolved
}

$listening = @(Get-NetTCPConnection -State Listen | Select-Object -ExpandProperty LocalPort)
$plans = @()
foreach ($server in $manifest.servers) {
  $directory = Resolve-NetworkChild $server.path
  if (!(Test-Path -LiteralPath $directory -PathType Container)) { throw "Missing server: $($server.path)" }
  foreach ($name in $server.plugins) {
    if ($Plugin -and $name -notin $Plugin) { continue }
    if ($name -notmatch '^wild-[a-z-]+$' -or $server.id -notmatch '^[a-z0-9-]+$') {
      throw 'Invalid server or plugin name in manifest.'
    }
    $source = Join-Path $release "$name.jar"
    if (!(Test-Path -LiteralPath $source -PathType Leaf)) { throw "Build the plugin first: $name.jar" }
    $plugins = Join-Path $directory 'plugins'
    $running = $listening -contains $server.port
    $installed = Join-Path $plugins "$name.jar"
    $pending = Join-Path $plugins "update/$name.jar"
    $plans += [pscustomobject]@{
      Server = $server.id
      Plugin = $name
      Source = $source
      Installed = $installed
      Pending = $pending
      Destination = $(if ($running) { $pending } else { $installed })
      State = $(if ($running) { 'Next restart' } else { 'Offline installation' })
    }
  }
}
if (!$plans.Count) { throw 'No plugins selected for installation.' }
if ($ValidateOnly) {
  $plans | Select-Object Server, Plugin, State, Destination
  return
}

$backupRoot = Resolve-NetworkChild $manifest.backupDirectory
$batch = Join-Path $backupRoot ('deploy-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
foreach ($plan in $plans) {
  if (!$PSCmdlet.ShouldProcess($plan.Destination, "Install $($plan.Plugin) on $($plan.Server)")) { continue }
  $backup = Join-Path $batch $plan.Server
  New-Item -ItemType Directory -Path $backup -Force | Out-Null
  if (Test-Path -LiteralPath $plan.Installed) {
    Copy-Item -LiteralPath $plan.Installed -Destination (Join-Path $backup "$($plan.Plugin).jar")
  }
  if (Test-Path -LiteralPath $plan.Pending) {
    Copy-Item -LiteralPath $plan.Pending -Destination (Join-Path $backup "pending-$($plan.Plugin).jar")
  }
  New-Item -ItemType Directory -Path (Split-Path -Parent $plan.Destination) -Force | Out-Null
  Copy-Item -LiteralPath $plan.Source -Destination $plan.Destination -Force
  $expected = (Get-FileHash -LiteralPath $plan.Source -Algorithm SHA256).Hash
  if ((Get-FileHash -LiteralPath $plan.Destination -Algorithm SHA256).Hash -ne $expected) {
    throw "Plugin copy verification failed: $($plan.Server)/$($plan.Plugin)"
  }
  if ($plan.Destination -eq $plan.Installed -and (Test-Path -LiteralPath $plan.Pending)) {
    Copy-Item -LiteralPath $plan.Source -Destination $plan.Pending -Force
    if ((Get-FileHash -LiteralPath $plan.Pending -Algorithm SHA256).Hash -ne $expected) {
      throw "Pending plugin copy verification failed: $($plan.Server)/$($plan.Plugin)"
    }
  }
  $plan | Select-Object Server, Plugin, State, Destination
}
