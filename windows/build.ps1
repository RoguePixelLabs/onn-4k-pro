$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$out=(Resolve-Path ../bundle).Path
$framework="$env:WINDIR/Microsoft.NET/Framework64/v4.0.30319"
$env:TEMP=$out
$env:TMP=$out
$hashes=foreach($name in 'OnTV','Cinema','Catalog'){(Get-FileHash "$out/apps/$name.apk").Hash}
('static class Release {public static string[] Hashes={"'+($hashes -join '","')+'"};}')|Set-Content -Encoding ascii Release.g.cs
& "$framework/csc.exe" /nologo /target:winexe /platform:x64 /optimize+ /codepage:65001 "/out:$out/OnnSetup.exe" /r:System.Security.dll /r:System.Web.Extensions.dll /r:System.Xaml.dll "/r:$framework/WPF/WindowsBase.dll" "/r:$framework/WPF/PresentationFramework.dll" "/r:$framework/WPF/PresentationCore.dll" Release.g.cs Setup.cs Transfer.cs

