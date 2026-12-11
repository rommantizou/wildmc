[CmdletBinding()]
param(
  [Parameter(Mandatory=$true)][string]$ServerJar,
  [Parameter(Mandatory=$true)][string]$TerrainControlJar,
  [Parameter(Mandatory=$true)][string]$Destination,
  [Parameter(Mandatory=$true)][string]$MapsDirectory
)
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath($Destination)
if(Test-Path -LiteralPath $root){throw "Use uma pasta nova para o gerador: $root"}
$repository=Split-Path -Parent $PSScriptRoot
$plugin=Join-Path $repository 'build/release/plugins/wild-map-generator.jar'
if(!(Test-Path -LiteralPath $plugin)){throw 'Compile :wild-map-generator:jar e copie o JAR para build/release/plugins.'}
if((Get-FileHash -LiteralPath $TerrainControlJar).Hash -ne '3629A6919297B1A859F9764478D308FBA7190F83D3174E11363DD942BFFC2EE1'){
  throw 'Use o TerrainControl-Bukkit.jar oficial 2.7.2. Consulte docs/terraincontrol.md.'
}
New-Item -ItemType Directory -Path (Join-Path $root 'plugins/wild-map-generator') -Force | Out-Null
Copy-Item -LiteralPath $ServerJar -Destination (Join-Path $root 'server.jar')
Copy-Item -LiteralPath $TerrainControlJar -Destination (Join-Path $root 'plugins/TerrainControl.jar')
Copy-Item -LiteralPath $plugin -Destination (Join-Path $root 'plugins/wild-map-generator.jar')
'eula=true' | Set-Content -LiteralPath (Join-Path $root 'eula.txt')
@'
server-ip=127.0.0.1
server-port=25596
online-mode=false
level-name=generator-lobby
level-type=FLAT
generator-settings=2;0;1;
allow-nether=false
spawn-protection=0
view-distance=3
max-players=1
'@ | Set-Content -LiteralPath (Join-Path $root 'server.properties')
@'
settings:
  allow-end: false
spawn-limits:
  monsters: 0
  animals: 0
  water-animals: 0
  ambient: 0
'@ | Set-Content -LiteralPath (Join-Path $root 'bukkit.yml')
$maps=[IO.Path]::GetFullPath($MapsDirectory).Replace('\','/').Replace("'","''")
@"
output-directory: '$maps'
preset: harvy-v2
auto-start: true
shutdown-when-finished: true
chunks-per-tick: 12
radius: 512
jobs:
  - harvy-tree-01:8472391
  - harvy-tree-02:98472391
  - harvy-tree-03:68472391
"@ | Set-Content -LiteralPath (Join-Path $root 'plugins/wild-map-generator/config.yml') -Encoding UTF8
@'
@echo off
cd /d "%~dp0"
set "MAP_JAVA="
for /d %%J in ("C:\Program Files\Eclipse Adoptium\jdk-8*") do set "MAP_JAVA=%%~J\bin\java.exe"
if not defined MAP_JAVA (
  echo Instale Java 8 para executar este servidor 1.8.8.
  pause
  exit /b 1
)
"%MAP_JAVA%" -Xms256M -Xmx2G -jar server.jar nogui
pause
'@ | Set-Content -LiteralPath (Join-Path $root 'iniciar.bat') -Encoding ASCII
Write-Output "Gerador preparado em $root. Execute iniciar.bat."
