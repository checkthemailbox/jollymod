//! The computer's own window to choose a file with.
use std::path::PathBuf;
use std::process::{Command, Stdio};

/// Waits until the player has chosen a picture; None if they did not. Not for the game's own threads.
pub fn picture(title: &str) -> Result<Option<PathBuf>, &'static str> {
    let run = |program: &str, args: &[&str]| Command::new(program).args(args).stdin(Stdio::null()).stderr(Stdio::null()).output().ok();
    let chosen = |out: std::process::Output| {
        let name = String::from_utf8_lossy(&out.stdout).trim().to_string();
        Some(PathBuf::from(name)).filter(|p| out.status.success() && !p.as_os_str().is_empty())
    };
    if cfg!(windows) {
        let script = format!(
            "Add-Type -AssemblyName System.Windows.Forms;$f=New-Object System.Windows.Forms.Form -Property @{{TopMost=$true;ShowInTaskbar=$false}};\
             $d=New-Object System.Windows.Forms.OpenFileDialog;$d.Title='{}';$d.Filter='Images|*.png;*.jpg;*.jpeg;*.webp|All files|*.*';\
             [Console]::OutputEncoding=[Text.Encoding]::UTF8;if($d.ShowDialog($f) -eq 'OK'){{[Console]::Out.Write($d.FileName)}}",
            title.replace('\'', "")
        );
        return run("powershell", &["-NoProfile", "-STA", "-Command", &script]).map(chosen).ok_or("PowerShell did not start.");
    }
    if cfg!(target_os = "macos") {
        let script = format!("POSIX path of (choose file with prompt \"{}\" of type {{\"public.image\"}})", title.replace('"', ""));
        return run("osascript", &["-e", &script]).map(chosen).ok_or("The file window did not open.");
    }
    let named = format!("--title={title}");
    let home = std::env::var("HOME").unwrap_or_else(|_| "/".into()) + "/";
    let from = format!("--filename={home}");
    let all: [(&str, &[&str]); 3] = [
        ("zenity", &["--file-selection", &named, &from, "--file-filter=Pictures | *.png *.PNG *.jpg *.JPG *.jpeg *.webp", "--file-filter=All files | *"]),
        ("kdialog", &["--title", title, "--getopenfilename", &home, "image/png image/jpeg image/webp"]),
        ("yad", &["--file", &named]),
    ];
    all.iter().find_map(|(program, args)| run(program, args)).map(chosen).ok_or("No file window found. Install zenity or kdialog, or drop the file on the game.")
}
