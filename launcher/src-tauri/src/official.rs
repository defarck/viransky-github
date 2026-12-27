use std::{path::{Path,PathBuf},process::Command};
use crate::{Result,error};
pub fn start_official(launcher_exe: &str) -> Result<()> {
    if !launcher_exe.is_empty() {
        let path = Path::new(launcher_exe);
        if !path.is_file() || !path.is_absolute() || path.extension().and_then(|x| x.to_str())
            .map(|s| s.eq_ignore_ascii_case("exe")) != Some(true) {
            return Err("Указанный Minecraft Launcher не найден. Очисти путь для автопоиска.".into());
        }
        Command::new(path).spawn().map_err(error)?;
        return Ok(());
    }
    #[cfg(target_os = "windows")]
    {
        for env in ["ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"] {
            if let Some(root) = std::env::var_os(env) {
                let path = PathBuf::from(root).join("Minecraft Launcher").join("MinecraftLauncher.exe");
                if path.is_file() {
                    Command::new(path).spawn().map_err(error)?;
                    return Ok(());
                }
            }
        }
        // Microsoft's Store edition has a Start-menu app ID instead of a normal EXE.
        use std::os::windows::process::CommandExt;
        let status = Command::new("powershell.exe")
            .creation_flags(0x08000000)
            .args(["-NoProfile", "-NonInteractive", "-Command",
                r"$a = Get-StartApps | Where-Object { $_.Name -eq 'Minecraft Launcher' } | Select-Object -First 1; if (-not $a) { exit 1 }; Start-Process explorer.exe -ArgumentList ('shell:AppsFolder\' + $a.AppID); if (-not $?) { exit 1 }"])
            .status().map_err(error)?;
        if status.success() { return Ok(()); }
    }
    Err("Установленный Minecraft Launcher не найден. Установи его или укажи путь в настройках.".into())
}
