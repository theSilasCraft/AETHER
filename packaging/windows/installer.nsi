; AETHER per-user Windows installer.
; Compiled by packaging/build-windows-exe.sh; expects STAGE_DIR, OUTFILE, APP_VERSION and ICON_PATH.

Unicode true
ManifestDPIAware true
ManifestSupportedOS all

!include "MUI2.nsh"
!include "FileFunc.nsh"
!include "LogicLib.nsh"

!ifndef APP_VERSION
  !define APP_VERSION "1.0.0"
!endif
!ifndef STAGE_DIR
  !error "STAGE_DIR must be defined"
!endif
!ifndef OUTFILE
  !error "OUTFILE must be defined"
!endif
!ifndef ICON_PATH
  !define ICON_PATH ""
!endif

!define APP_NAME "AETHER"
!define APP_EXE "AETHER.exe"
!define APP_PUBLISHER "AETHER"
!define UNINST_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\AETHER"

Name "${APP_NAME} ${APP_VERSION}"
OutFile "${OUTFILE}"
InstallDir "$LOCALAPPDATA\Programs\AETHER"
InstallDirRegKey HKCU "Software\AETHER" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
SetCompressorDictSize 64
CRCCheck on
BrandingText "${APP_NAME} ${APP_VERSION}"

VIProductVersion "${APP_VERSION}.0"
VIAddVersionKey /LANG=1033 "ProductName" "${APP_NAME}"
VIAddVersionKey /LANG=1033 "ProductVersion" "${APP_VERSION}"
VIAddVersionKey /LANG=1033 "FileDescription" "${APP_NAME} setup"
VIAddVersionKey /LANG=1033 "FileVersion" "${APP_VERSION}"
VIAddVersionKey /LANG=1033 "CompanyName" "${APP_PUBLISHER}"
VIAddVersionKey /LANG=1033 "LegalCopyright" "${APP_PUBLISHER}"

!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TITLE "Install AETHER ${APP_VERSION}"
!define MUI_WELCOMEPAGE_TEXT "AETHER is a Minecraft Java Edition launcher and client.$\r$\n$\r$\nSetup installs AETHER for the current user and does not need administrator rights. It bundles a private Java 21 runtime, so no separate Java installation is required.$\r$\n$\r$\nYour game files and settings are stored separately in %APPDATA%\AETHER."
!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP_EXE}"
!define MUI_FINISHPAGE_RUN_TEXT "Launch AETHER"
!define MUI_UNCONFIRMPAGE_TEXT_TOP "Setup will remove AETHER from this PC. Your settings and downloaded Minecraft files in %APPDATA%\AETHER are kept."

!if "${ICON_PATH}" != ""
  !define MUI_ICON "${ICON_PATH}"
  !define MUI_UNICON "${ICON_PATH}"
!endif

Function .onInit
    nsExec::ExecToStack 'cmd /C tasklist /FI "IMAGENAME eq AETHER.exe" /NH | find /I "AETHER.exe" >NUL'
    Pop $0
    Pop $1
    ${If} $0 == 0
        MessageBox MB_OK|MB_ICONEXCLAMATION "AETHER is running. Close AETHER, then run setup again."
        Abort
    ${EndIf}
FunctionEnd

Function un.onInit
    nsExec::ExecToStack 'cmd /C tasklist /FI "IMAGENAME eq AETHER.exe" /NH | find /I "AETHER.exe" >NUL'
    Pop $0
    Pop $1
    ${If} $0 == 0
        MessageBox MB_OK|MB_ICONEXCLAMATION "AETHER is running. Close AETHER, then uninstall again."
        Abort
    ${EndIf}
FunctionEnd

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

Section "AETHER" SEC_MAIN
    SetShellVarContext current

    SetOutPath "$INSTDIR"
    File "${STAGE_DIR}/AETHER.exe"

    SetOutPath "$INSTDIR\app"
    File /r "${STAGE_DIR}/app/*"

    SetOutPath "$INSTDIR\runtime"
    File /r "${STAGE_DIR}/runtime/*"

    SetOutPath "$INSTDIR"
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    CreateDirectory "$SMPROGRAMS\AETHER"
    CreateShortcut "$SMPROGRAMS\AETHER\AETHER.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
    CreateShortcut "$SMPROGRAMS\AETHER\Uninstall AETHER.lnk" "$INSTDIR\Uninstall.exe"
    CreateShortcut "$DESKTOP\AETHER.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0

    WriteRegStr HKCU "Software\AETHER" "InstallDir" "$INSTDIR"
    WriteRegStr HKCU "${UNINST_KEY}" "DisplayName" "${APP_NAME} ${APP_VERSION}"
    WriteRegStr HKCU "${UNINST_KEY}" "DisplayVersion" "${APP_VERSION}"
    WriteRegStr HKCU "${UNINST_KEY}" "Publisher" "${APP_PUBLISHER}"
    WriteRegStr HKCU "${UNINST_KEY}" "DisplayIcon" "$INSTDIR\${APP_EXE}"
    WriteRegStr HKCU "${UNINST_KEY}" "InstallLocation" "$INSTDIR"
    WriteRegStr HKCU "${UNINST_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
    WriteRegStr HKCU "${UNINST_KEY}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
    WriteRegDWORD HKCU "${UNINST_KEY}" "NoModify" 1
    WriteRegDWORD HKCU "${UNINST_KEY}" "NoRepair" 1

    ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
    IntFmt $0 "0x%08X" $0
    WriteRegDWORD HKCU "${UNINST_KEY}" "EstimatedSize" "$0"
SectionEnd

Section "Uninstall"
    SetShellVarContext current
    Delete "$DESKTOP\AETHER.lnk"
    RMDir /r "$SMPROGRAMS\AETHER"
    RMDir /r "$INSTDIR"
    DeleteRegKey HKCU "${UNINST_KEY}"
    DeleteRegKey HKCU "Software\AETHER"
SectionEnd
