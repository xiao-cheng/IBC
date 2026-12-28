# IBC — quantshop fork

Fork of [IbcAlpha/IBC](https://github.com/IbcAlpha/IBC) (archived 2026-09) for one unattended
IB Gateway (paper) on an Ubuntu GNOME/Wayland desktop. Branch `quantshop`, based on tag `3.24.2`.
Releases are tagged `<upstream>-qsN` and carry only `IBC.jar`; the scripts are upstream's
(take them from the upstream `IBCLinux-<ver>.zip`).

All patches are opt-in settings (default `no` = upstream behaviour):

| Setting | Effect |
|---|---|
| `SkipConfigOnAutoRestart=yes` | On a daily auto-restart (`-Drestart` set), do not open Configure > Settings again. The settings applied at the last cold start persist in Gateway's settings files. |
| `HideExitSessionWarning=yes` | Hide Gateway's "Exit Session Setting" countdown frame (shown for 5 minutes before an auto-restart / auto-logoff and re-shown every ~30 s): hidden on its first showing and removed from the countdown's listeners, so it is not shown again. The restart still happens on time; it is driven by Gateway's countdown thread, not the frame. |
| `ReleaseHiddenLoginFrame=yes` | After login, release the native window of a Gateway login frame Java has already hidden. Fixes the dead login screen that stays on an Xwayland desktop (upstream issue #253). |

Build: `qs/build.sh [~/Jts/ibgateway/<ver>/jars] [out.jar]` (JDK 17+).
Update to a new upstream release: `git fetch upstream --tags && git rebase <tag>`, bump `qs/VERSION`,
build, test, tag, release.
