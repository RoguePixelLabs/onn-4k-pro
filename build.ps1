param(
    [Parameter(Mandatory)][string]$AndroidJar,
    [Parameter(Mandatory)][string]$Aapt2,
    [Parameter(Mandatory)][string]$R8Jar,
    [Parameter(Mandatory)][string]$LibVlcAar
)
$ErrorActionPreference = 'Stop'
foreach ($paramName in 'AndroidJar','Aapt2','R8Jar','LibVlcAar') {
    Set-Variable -Name $paramName -Value (Resolve-Path -LiteralPath (Get-Variable -Name $paramName -ValueOnly)).Path
}
Set-Location $PSScriptRoot
function Invoke-Checked([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed ($LASTEXITCODE)" }
}
$build = Join-Path $PSScriptRoot 'build'
New-Item -ItemType Directory -Force "$build/vlc-classes" | Out-Null
Invoke-Checked python @('tools/package.py','extract',$LibVlcAar,$build)
Invoke-Checked javac @('-encoding','UTF-8','--release','8','-cp',"$AndroidJar;$build/vlc-original.jar",'-d',"$build/vlc-classes",'third-party/libvlc/AWindow.java')
Invoke-Checked python @('third-party/libvlc/patch-jar.py',"$build/vlc-original.jar","$build/vlc-classes","$build/vlc.jar")
foreach ($module in @('live-tv','cinema','catalog')) {
    $dir = Join-Path $build $module
    $classes = Join-Path $dir ([guid]::NewGuid().ToString())
    New-Item -ItemType Directory -Force $classes | Out-Null
    $sources = @(Get-ChildItem "$module/src" -Recurse -Filter '*.java' | ForEach-Object FullName)
    if ($module -eq 'cinema') { $sources += (Resolve-Path 'shared/NativePlayback.java').Path }
    $classpath = "$AndroidJar;$build/media3/*"
    $deps = @(Get-ChildItem "$build/media3/*.jar" | ForEach-Object FullName)
    if(!$deps){throw 'Run tools/media3.py first'}
    $inputs = @("$dir/classes.jar")
    if ($module -eq 'catalog') { $deps=@() } else {
        $classpath += ";$build/vlc.jar"
        $inputs += "$build/vlc.jar"
    }
    Invoke-Checked javac (@('-encoding','UTF-8','--release','8','-cp',$classpath,'-d',$classes) + $sources)
    Invoke-Checked jar @('cf',"$dir/classes.jar",'-C',$classes,'.')
    $dex = Join-Path $classes 'dex'
    New-Item -ItemType Directory $dex | Out-Null
    Invoke-Checked java (@('-cp',$R8Jar,'com.android.tools.r8.D8','--lib',$AndroidJar,'--min-api','26','--output',$dex) + $inputs + $deps)
    $link = @('link','-I',$AndroidJar,'--manifest',"$module/AndroidManifest.xml",'-o',"$dir/resources.apk")
    if (Test-Path "$module/res") {
        Invoke-Checked $Aapt2 @('compile','--dir',"$module/res",'-o',"$dir/res.zip")
        $link += "$dir/res.zip"
    }
    Invoke-Checked $Aapt2 $link
    Invoke-Checked python @('tools/package.py','assemble',"$dir/resources.apk",$dex,$LibVlcAar,$module,"$build/$module-unsigned.apk")
}


