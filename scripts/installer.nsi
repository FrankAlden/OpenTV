Unicode true
ManifestDPIAware true
RequestExecutionLevel user
SetCompressor /SOLID lzma
SetCompressorDictSize 32
AllowSkipFiles off
!include "MUI2.nsh"
!include "x64.nsh"
!include "Win\COM.nsh"
!include "${STAGE}\files.nsh"
!define ARP "Software\Microsoft\Windows\CurrentVersion\Uninstall\FrankAlden.OpenTV"
!define SITE "https://frankalden.github.io/OpenTV/"
!define MUI_ICON "..\assets\opentv.ico"
!define MUI_UNICON "..\assets\opentv.ico"
Name "OpenTV"
OutFile "${OUTPUT}"
InstallDir "$LOCALAPPDATA\Programs\OpenTV"
VIProductVersion "${VERSION}.0"
VIAddVersionKey /LANG=2052 "ProductName" "OpenTV"
VIAddVersionKey /LANG=2052 "CompanyName" "FrankAlden"
VIAddVersionKey /LANG=2052 "FileDescription" "OpenTV 安装程序"
VIAddVersionKey /LANG=2052 "LegalCopyright" "OpenTV Contributors (MIT)"
VIAddVersionKey /LANG=2052 "FileVersion" "${VERSION}"
VIAddVersionKey /LANG=2052 "ProductVersion" "${VERSION}"
BrandingText "OpenTV  v${VERSION}"
!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TEXT "即将为当前用户安装 OpenTV v${VERSION}。$\r$\n$\r$\n请先退出正在运行的 OpenTV。安装时可以选择存放位置和是否创建桌面快捷方式。"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_COMPONENTS
!define MUI_PAGE_CUSTOMFUNCTION_LEAVE CheckDestination
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\OpenTV.exe"
!insertmacro MUI_PAGE_FINISH
!define MUI_UNCONFIRMPAGE_TEXT_TOP "将卸载 OpenTV，并保留 data 文件夹中的配置、收藏和观看记录。请先退出 OpenTV。"
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "SimpChinese"

Var OriginalDir
Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_OK|MB_ICONSTOP "此版本需要 64 位 Windows。" /SD IDOK
    Abort
  ${EndIf}
  SetRegView 64
  SetShellVarContext current
  ReadRegStr $OriginalDir HKCU "${ARP}" "InstallLocation"
  ${If} $OriginalDir != ""
    StrCpy $INSTDIR "$OriginalDir"
  ${EndIf}
FunctionEnd

; Never merge with a portable copy or an unrelated directory.
Function CheckDestination
  ${If} $OriginalDir != ""
    ${If} "$INSTDIR" != "$OriginalDir"
      MessageBox MB_OK|MB_ICONSTOP "已安装 OpenTV。请使用原安装目录，或先卸载再更换目录。" /SD IDOK
      Abort
    ${EndIf}
    Return
  ${EndIf}
  FindFirst $0 $1 "$INSTDIR\*"
  ${DoWhile} $1 != ""
    ${If} $1 != "."
    ${AndIf} $1 != ".."
    ${AndIf} $1 != "data"
      FindClose $0
      MessageBox MB_OK|MB_ICONSTOP "请选择空目录，以免覆盖其他文件。" /SD IDOK
      Abort
    ${EndIf}
    FindNext $0 $1
  ${Loop}
  FindClose $0
FunctionEnd

Section "OpenTV 播放器" Core
  SectionIn RO
  Call CheckDestination
  !insertmacro CopyApp
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "${ARP}" "DisplayName" "OpenTV"
  WriteRegStr HKCU "${ARP}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${ARP}" "Publisher" "FrankAlden"
  WriteRegStr HKCU "${ARP}" "URLInfoAbout" "${SITE}"
  WriteRegStr HKCU "${ARP}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${ARP}" "DisplayIcon" "$INSTDIR\OpenTV.exe"
  WriteRegStr HKCU "${ARP}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKCU "${ARP}" "NoModify" 1
  WriteRegDWORD HKCU "${ARP}" "NoRepair" 1
  WriteRegDWORD HKCU "${ARP}" "EstimatedSize" ${SIZE_KIB}
  IfSilent done
  IfFileExists "$SMPROGRAMS\OpenTV.lnk" done
  CreateShortcut "$SMPROGRAMS\OpenTV.lnk" "$INSTDIR\OpenTV.exe"
done:
SectionEnd
Section "创建桌面快捷方式" DesktopIcon
  IfSilent done
  IfFileExists "$DESKTOP\OpenTV.lnk" done
  CreateShortcut "$DESKTOP\OpenTV.lnk" "$INSTDIR\OpenTV.exe"
done:
SectionEnd
!insertmacro MUI_FUNCTION_DESCRIPTION_BEGIN
  !insertmacro MUI_DESCRIPTION_TEXT ${Core} "为当前用户安装播放器，并添加到开始菜单。"
  !insertmacro MUI_DESCRIPTION_TEXT ${DesktopIcon} "在桌面创建 OpenTV 快捷方式。已有同名快捷方式时会保留原有快捷方式。"
!insertmacro MUI_FUNCTION_DESCRIPTION_END

; Delete a shortcut only if it still points at this installed copy.
!macro RemoveLink folder
  ${If} ${FileExists} "${folder}\OpenTV.lnk"
    !insertmacro ComHlpr_CreateInProcInstance ${CLSID_ShellLink} ${IID_IShellLink} r0 ""
    ${If} $0 P<> 0
      ${IUnknown::QueryInterface} $0 '("${IID_IPersistFile}",.r1)'
      ${If} $1 P<> 0
        ${IPersistFile::Load} $1 '("${folder}\OpenTV.lnk",0).r2'
        ${If} $2 = 0
          StrCpy $3 ""
          ${IShellLink::GetPath} $0 '(.r3,${NSIS_MAX_STRLEN},0,0).r2'
          ${If} $2 = 0
          ${AndIf} $3 == "$INSTDIR\OpenTV.exe"
            Delete "${folder}\OpenTV.lnk"
          ${EndIf}
        ${EndIf}
        ${IUnknown::Release} $1 ""
      ${EndIf}
      ${IUnknown::Release} $0 ""
    ${EndIf}
  ${EndIf}
!macroend

Section "Uninstall"
  SetRegView 64
  SetShellVarContext current
  ReadRegStr $0 HKCU "${ARP}" "InstallLocation"
  ${If} $0 != "$INSTDIR"
    MessageBox MB_OK|MB_ICONSTOP "请从 Windows 应用列表卸载 OpenTV。" /SD IDOK
    Abort
  ${EndIf}
  ClearErrors
  Delete "$INSTDIR\OpenTV.exe"
  ${If} ${Errors}
    MessageBox MB_OK|MB_ICONSTOP "请退出正在运行的 OpenTV 后重试。" /SD IDOK
    Abort
  ${EndIf}
  !insertmacro RemoveLink "$SMPROGRAMS"
  !insertmacro RemoveLink "$DESKTOP"
  !insertmacro RemoveApp
  DeleteRegKey HKCU "${ARP}"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
SectionEnd
