$ErrorActionPreference = "Stop"
$ff = "C:\Users\kspro\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.1-full_build\bin\ffmpeg.exe"
$out = "D:\4 курс\Курсач\App\App\demo-video\raw\screen-native.mp4"
$node = "node"
$script = "D:\4 курс\Курсач\App\App\demo-video\record.js"

Add-Type @"
using System;
using System.Text;
using System.Runtime.InteropServices;
public class WinCap {
  public delegate bool EnumProc(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc lp, IntPtr l);
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int n);
  [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr after, int x, int y, int cx, int cy, uint flags);
  [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint msg, IntPtr w, IntPtr l);
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  public struct RECT { public int Left; public int Top; public int Right; public int Bottom; }
}
"@

[WinCap]::EnumWindows({ param($h, $l)
  if ([WinCap]::IsWindowVisible($h)) {
    $sb = New-Object System.Text.StringBuilder 512
    [void][WinCap]::GetWindowText($h, $sb, 512)
    if ($sb.ToString() -eq "Potok technical check") {
      [WinCap]::PostMessage($h, 0x0010, [IntPtr]::Zero, [IntPtr]::Zero) | Out-Null
    }
  }
  return $true
}, [IntPtr]::Zero) | Out-Null

$env:SCREEN = "1"
$env:SCALE = "4"
$nodeProc = Start-Process -FilePath $node -ArgumentList "`"$script`"" -WorkingDirectory "D:\4 курс\Курсач\App\App\demo-video" -PassThru -NoNewWindow
Write-Output ("NODE " + $nodeProc.Id)

function Find-PotokWindow {
  $script:hwnd = [IntPtr]::Zero
  [WinCap]::EnumWindows({ param($h, $l)
    if (-not [WinCap]::IsWindowVisible($h)) { return $true }
    $sb = New-Object System.Text.StringBuilder 512
    [void][WinCap]::GetWindowText($h, $sb, 512)
    if ($sb.ToString() -match "аналитика отклонений") { $script:hwnd = $h }
    return $true
  }, [IntPtr]::Zero) | Out-Null
  return $script:hwnd
}

function Place-PotokWindow([IntPtr]$hwnd) {
  if ($hwnd -eq [IntPtr]::Zero) { return }
  [WinCap]::ShowWindow($hwnd, 9) | Out-Null
  [WinCap]::ShowWindow($hwnd, 3) | Out-Null
  [WinCap]::SetWindowPos($hwnd, [IntPtr](-1), 0, 0, 0, 0, 0x0043) | Out-Null
}

$hwnd = [IntPtr]::Zero
$deadline = (Get-Date).AddSeconds(25)
while ((Get-Date) -lt $deadline -and $hwnd -eq [IntPtr]::Zero) {
  $hwnd = Find-PotokWindow
  if ($hwnd -eq [IntPtr]::Zero) { Start-Sleep -Milliseconds 400 }
}
if ($hwnd -eq [IntPtr]::Zero) { throw "Окно браузера не найдено" }
Write-Output ("HWND " + $hwnd)
Place-PotokWindow $hwnd
[WinCap]::SetForegroundWindow($hwnd) | Out-Null

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = $ff
$psi.Arguments = "-y -f gdigrab -framerate 30 -draw_mouse 1 -offset_x 0 -offset_y 0 -video_size 2880x1704 -i desktop -c:v libx264 -preset veryfast -crf 18 -pix_fmt yuv420p -r 30 -movflags +frag_keyframe+empty_moov+default_base_moof `"$out`""
$psi.UseShellExecute = $false
$psi.RedirectStandardInput = $true
$ffProc = [System.Diagnostics.Process]::Start($psi)
Write-Output ("FFMPEG " + $ffProc.Id)

while (-not $nodeProc.HasExited) {
  $live = Find-PotokWindow
  if ($live -ne [IntPtr]::Zero) {
    $rect = New-Object WinCap+RECT
    [void][WinCap]::GetWindowRect($live, [ref]$rect)
    $wide = $rect.Right - $rect.Left
    $tall = $rect.Bottom - $rect.Top
    if ($rect.Left -lt -100 -or $rect.Top -lt -100 -or $wide -lt 1000 -or $tall -lt 600) {
      Place-PotokWindow $live
      Write-Output ("REPLACED " + $rect.Left + "," + $rect.Top + " " + $wide + "x" + $tall)
    }
  }
  Start-Sleep -Seconds 1
}
$nodeProc.WaitForExit()
Write-Output ("NODE_EXIT " + $nodeProc.ExitCode)
Start-Sleep -Seconds 1
try { $ffProc.StandardInput.WriteLine("q") } catch {}
if (-not $ffProc.WaitForExit(15000)) { $ffProc.Kill() }
[WinCap]::SetWindowPos($hwnd, [IntPtr](-2), 0, 0, 0, 0, 0x0001 -bor 0x0002) | Out-Null
Write-Output "CAPTURE_DONE"
exit $nodeProc.ExitCode
