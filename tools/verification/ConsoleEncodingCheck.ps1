param([int]$Port, [string]$OutFile, [switch]$Utf8Terminal, [switch]$ViaGradle)
# Real console check: hidden consoles run server and client through Gradle,
# keys are injected with WriteConsoleInput, text is read back from the screen buffer.
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path

Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
using System.Text;
public static class Con {
    [StructLayout(LayoutKind.Explicit, Size = 20)]
    public struct Rec {
        [FieldOffset(0)] public ushort Type;
        [FieldOffset(4)] public int Down;
        [FieldOffset(8)] public ushort Repeat;
        [FieldOffset(10)] public ushort Vk;
        [FieldOffset(12)] public ushort Scan;
        [FieldOffset(14)] public ushort Ch;
        [FieldOffset(16)] public uint Ctrl;
    }
    [StructLayout(LayoutKind.Sequential)]
    public struct Info {
        public short SizeX, SizeY, CurX, CurY, Attr, L, T, R, B, MaxX, MaxY;
    }
    [DllImport("kernel32.dll")] public static extern bool FreeConsole();
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool AttachConsole(uint pid);
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    public static extern IntPtr CreateFileW(string n, uint a, uint s, IntPtr sec, uint d, uint f, IntPtr t);
    [DllImport("kernel32.dll")] public static extern bool CloseHandle(IntPtr h);
    [DllImport("kernel32.dll", SetLastError = true)]
    public static extern bool WriteConsoleInputW(IntPtr h, Rec[] r, uint n, out uint w);
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool GetConsoleScreenBufferInfo(IntPtr h, out Info i);
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    public static extern bool ReadConsoleOutputCharacterW(IntPtr h, StringBuilder b, uint len, int coord, out uint read);
    [DllImport("kernel32.dll")] public static extern uint GetConsoleCP();
    [DllImport("kernel32.dll")] public static extern uint GetConsoleOutputCP();

    static IntPtr Open(string name) {
        IntPtr h = CreateFileW(name, 0xC0000000, 3, IntPtr.Zero, 3, 0, IntPtr.Zero);
        if (h == new IntPtr(-1)) throw new Exception("open " + name + " " + Marshal.GetLastWin32Error());
        return h;
    }
    static void Attach(uint pid) {
        FreeConsole();
        if (!AttachConsole(pid)) throw new Exception("attach " + pid + " " + Marshal.GetLastWin32Error());
    }
    public static string Screen(uint pid) {
        Attach(pid);
        IntPtr h = Open("CONOUT$");
        Info i; GetConsoleScreenBufferInfo(h, out i);
        StringBuilder all = new StringBuilder();
        for (int y = 0; y <= i.CurY; y++) {
            StringBuilder b = new StringBuilder(i.SizeX + 1);
            uint read;
            ReadConsoleOutputCharacterW(h, b, (uint)i.SizeX, y << 16, out read);
            all.Append(b.ToString().TrimEnd()).Append('\n');
        }
        CloseHandle(h); FreeConsole();
        return all.ToString();
    }
    public static string CodePages(uint pid) {
        Attach(pid);
        string s = "in=" + GetConsoleCP() + " out=" + GetConsoleOutputCP();
        FreeConsole();
        return s;
    }
    public static void Type(uint pid, string text) {
        Attach(pid);
        IntPtr h = Open("CONIN$");
        foreach (char c in text + "\r") {
            Rec[] r = new Rec[2];
            for (int k = 0; k < 2; k++) {
                r[k].Type = 1; r[k].Down = k == 0 ? 1 : 0; r[k].Repeat = 1;
                r[k].Vk = (ushort)(c == '\r' ? 13 : 0); r[k].Ch = c;
            }
            uint w;
            if (!WriteConsoleInputW(h, r, 2, out w)) throw new Exception("write " + Marshal.GetLastWin32Error());
        }
        CloseHandle(h); FreeConsole();
    }
}
'@

function Start-Hidden([string]$command) {
    $prefix = "Set-Location '$repo'; "
    if ($Utf8Terminal) { $prefix += 'chcp 65001 | Out-Null; ' }
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($prefix + $command))
    Start-Process powershell.exe -WindowStyle Hidden -PassThru -ArgumentList '-NoProfile', '-NoExit', '-EncodedCommand', $encoded
}

function Wait-Screen([uint32]$id, [string]$pattern, [int]$seconds) {
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        try { if ([Con]::Screen($id) -match $pattern) { return $true } } catch { }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

$serverCommand = if ($ViaGradle) { "./gradlew.bat :server:run --console=plain --args=`"$Port`"" } else { "./run-server.bat $Port" }
$clientCommand = if ($ViaGradle) { "./gradlew.bat :client:run --console=plain --args=`"localhost $Port`"" } else { "./run-client.bat localhost $Port" }
$server = Start-Hidden $serverCommand
Start-Sleep -Seconds 1
$client = $null
$report = New-Object Text.StringBuilder
try {
    $serverReady = Wait-Screen $server.Id "$Port" 120
    $client = Start-Hidden $clientCommand
    $clientReady = Wait-Screen $client.Id '1~12' 120
    [void]$report.AppendLine("serverReady=$serverReady clientReady=$clientReady")
    [void]$report.AppendLine("codepages=" + [Con]::CodePages($client.Id))
    Start-Sleep -Seconds 1
    [Con]::Type($client.Id, ([string][char]0xD0DC + [char]0xC2DD))   # korean nickname
    Start-Sleep -Seconds 2
    [Con]::Type($client.Id, 'select usagi')
    Start-Sleep -Seconds 2
    [Con]::Type($client.Id, 'ready')
    Start-Sleep -Seconds 2
    # 012: ready no longer starts; the solo leader confirms with start + y.
    [Con]::Type($client.Id, 'start')
    Start-Sleep -Seconds 1
    [Con]::Type($client.Id, 'y')
    Start-Sleep -Seconds 3
    [Con]::Type($client.Id, 'hand')
    Start-Sleep -Seconds 2
    [void]$report.AppendLine('===== CLIENT =====')
    [void]$report.Append([Con]::Screen($client.Id))
    [void]$report.AppendLine('===== SERVER =====')
    [void]$report.Append([Con]::Screen($server.Id))
} finally {
    [IO.File]::WriteAllText($OutFile, $report.ToString(), (New-Object Text.UTF8Encoding($false)))
    foreach ($p in @($client, $server)) { if ($p) { & taskkill.exe /T /F /PID $p.Id 2>$null | Out-Null } }
    Start-Sleep -Seconds 1
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
        Where-Object { $_.CommandLine -match "chiikawa\.(server|client)\.\w+Main.*\b$Port\b" -or $_.CommandLine -match "(server|client):run.*\b$Port\b" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}
