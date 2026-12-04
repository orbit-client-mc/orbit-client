; Hooks for the NSIS installer Tauri builds (bundle.windows.nsis.installerHooks).

; Before the launcher's files go, it takes back what game isolation granted: the folder
; permissions it added and the AppContainer profiles. Not when the uninstaller only runs to
; update the launcher, which keeps isolation working. The uninstaller already runs as
; administrator (perMachine), which the system folders need. A failure does not stop it.
!macro NSIS_HOOK_PREUNINSTALL
  ${If} $UpdateMode <> 1
    DetailPrint "Quitando los permisos del aislamiento del juego..."
    ExecWait '"$INSTDIR\${MAINBINARYNAME}.exe" --orbit-isolation-cleanup' $0
    ${If} $0 <> 0
      DetailPrint "No se pudieron quitar todos los permisos del aislamiento (código $0)."
    ${EndIf}
  ${EndIf}
!macroend
