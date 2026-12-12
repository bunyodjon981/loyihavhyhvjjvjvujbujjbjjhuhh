#define MyAppName "USB Manager Pro"
#define MyAppVersion "1.0.0"
#define MyAppPublisher "USB Manager Pro"
#define MyAppExeName "USBManagerPro.exe"

[Setup]
AppId={{A7C93B12-4F81-4E2A-9B0D-77E5C1D20432}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={autopf32}\USB Manager Pro
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
ArchitecturesAllowed=x86 x64
OutputDir=dist_installer
OutputBaseFilename=USBManagerPro_Setup_x86
SetupIconFile=assets\usb_manager.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
PrivilegesRequired=lowest

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a Desktop shortcut"; GroupDescription: "Additional shortcuts:"
Name: "autostart"; Description: "Start USB Manager Pro automatically with Windows"; GroupDescription: "Startup:"

[Files]
Source: "dist\USBManagerPro.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "assets\usb_icon.png"; DestDir: "{app}\assets"; Flags: ignoreversion
Source: "assets\usb_manager.ico"; DestDir: "{app}\assets"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "USBManagerPro"; ValueData: """{app}\{#MyAppExeName}"" --tray"; Flags: uninsdeletevalue; Tasks: autostart

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Launch {#MyAppName}"; Flags: nowait postinstall skipifsilent
