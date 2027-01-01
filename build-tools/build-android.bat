@echo off
setlocal EnableExtensions DisableDelayedExpansion
title KataGO Android Builder

rem ==========================================================================
rem  KataGO Android APK builder for Windows
rem
rem  Usage:  build-tools\build-android.bat [command] [options]
rem  Help:   build-tools\build-android.bat help
rem
rem  This script packages the Android app with Gradle. It reuses the prebuilt
rem  arm64-v8a native libraries in KataGO_Android\app\src\main\jniLibs and
rem  KataGO_Android\app\builtinLibs; it does not rebuild KataGo or clvk.
rem
rem  Keep this file ASCII-only so it renders on every Windows code page.
rem ==========================================================================

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "ROOT=%%~fI"
set "ANDROID_DIR=%ROOT%\KataGO_Android"
set "APP_DIR=%ANDROID_DIR%\app"
set "WRAPPER_JAR=%ANDROID_DIR%\gradle\wrapper\gradle-wrapper.jar"
set "LOCAL_PROPS=%ANDROID_DIR%\local.properties"
set "BUILTIN_LIB=%APP_DIR%\builtinLibs\arm64-v8a\libOpenCL.so"
set "DEFAULT_KEYSTORE=%APP_DIR%\keystore\katago-release.keystore"

set "EXIT_CODE=0"
set "NO_ARGS="
if "%~1"=="" set "NO_ARGS=1"
set "MODE="
set "DO_CLEAN="
set "OFFLINE="
set "NO_DAEMON="
set "STACKTRACE="
set "INFO_LOG="
set "GRADLE_CMD="
set "GRADLE_RC="
if defined GRADLE set "GRADLE_CMD=%GRADLE%"
if not defined GRADLE_CMD if defined GRADLE_BIN set "GRADLE_CMD=%GRADLE_BIN%"

if exist "%ANDROID_DIR%\build.gradle.kts" goto :project_ok
echo [ERROR] Cannot find the Android project at "%ANDROID_DIR%".
echo         Keep this script inside the repository's build-tools directory.
set "EXIT_CODE=1"
goto :finish
:project_ok

rem --------------------------------------------------------------------------
rem  Parse the command word.
rem --------------------------------------------------------------------------
if "%~1"=="" goto :use_default_command
set "COMMAND=%~1"
if /i "%COMMAND%"=="debug" goto :command_known
if /i "%COMMAND%"=="builtin" goto :command_known
if /i "%COMMAND%"=="builtin-debug" goto :command_known
if /i "%COMMAND%"=="release" goto :command_known
if /i "%COMMAND%"=="builtin-release" goto :command_known
if /i "%COMMAND%"=="both" goto :command_known
if /i "%COMMAND%"=="all" goto :command_known
if /i "%COMMAND%"=="test" goto :command_known
if /i "%COMMAND%"=="verify" goto :command_known
if /i "%COMMAND%"=="clean" goto :command_known
if /i "%COMMAND%"=="help" goto :command_known
if /i "%COMMAND%"=="--help" goto :command_known
if /i "%COMMAND%"=="-h" goto :command_known
if "%COMMAND%"=="/?" goto :command_known
rem Anything else is treated as raw Gradle arguments, e.g. assembleDebug or -Pfoo=bar.
set "MODE=raw"
goto :gradle_env

:use_default_command
set "COMMAND=debug"
goto :parse_flags
:command_known
shift
if /i "%COMMAND%"=="help" goto :show_help
if /i "%COMMAND%"=="--help" goto :show_help
if /i "%COMMAND%"=="-h" goto :show_help
if "%COMMAND%"=="/?" goto :show_help

rem --------------------------------------------------------------------------
rem  Parse the options accepted by the built-in commands.
rem --------------------------------------------------------------------------
:parse_flags
if "%~1"=="" goto :flags_parsed
set "FLAG=%~1"
if /i "%FLAG%"=="--clean" goto :flag_clean
if /i "%FLAG%"=="--offline" goto :flag_offline
if /i "%FLAG%"=="--no-daemon" goto :flag_no_daemon
if /i "%FLAG%"=="--stacktrace" goto :flag_stacktrace
if /i "%FLAG%"=="--info" goto :flag_info
if /i "%FLAG%"=="--verbose" goto :flag_info
echo [ERROR] Unknown option "%FLAG%" for command "%COMMAND%".
echo.
call :print_usage
set "EXIT_CODE=2"
goto :finish
:flag_clean
set "DO_CLEAN=1"
shift
goto :parse_flags
:flag_offline
set "OFFLINE=1"
shift
goto :parse_flags
:flag_no_daemon
set "NO_DAEMON=1"
shift
goto :parse_flags
:flag_stacktrace
set "STACKTRACE=1"
shift
goto :parse_flags
:flag_info
set "INFO_LOG=1"
shift
goto :parse_flags

:flags_parsed
set "GRADLE_COMMON=--console=plain"
if defined OFFLINE set "GRADLE_COMMON=%GRADLE_COMMON% --offline"
if defined NO_DAEMON set "GRADLE_COMMON=%GRADLE_COMMON% --no-daemon"
if defined STACKTRACE set "GRADLE_COMMON=%GRADLE_COMMON% --stacktrace"
if defined INFO_LOG set "GRADLE_COMMON=%GRADLE_COMMON% --info"

rem --------------------------------------------------------------------------
rem  Locate Java, the Android SDK and the Gradle launcher.
rem --------------------------------------------------------------------------
:gradle_env
set "JAVA_EXE="
set "STUDIO_JBR="
if not defined JAVA_HOME goto :java_from_path
if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if defined JAVA_EXE goto :java_found
echo [WARN] JAVA_HOME is set but bin\java.exe was not found there; trying PATH.
set "JAVA_HOME="

:java_from_path
for /f "delims=" %%J in ('where java 2^>nul') do if not defined JAVA_EXE set "JAVA_EXE=%%~fJ"
if defined JAVA_EXE goto :java_found
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "STUDIO_JBR=%ProgramFiles%\Android\Android Studio\jbr"
if not defined STUDIO_JBR if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" set "STUDIO_JBR=%LOCALAPPDATA%\Programs\Android Studio\jbr"
if not defined STUDIO_JBR goto :java_missing
set "JAVA_EXE=%STUDIO_JBR%\bin\java.exe"
if not defined JAVA_HOME set "JAVA_HOME=%STUDIO_JBR%"
goto :java_found

:java_missing
echo [ERROR] No Java runtime found.
echo         Install JDK 17 or newer or Android Studio, or set JAVA_HOME.
set "EXIT_CODE=1"
goto :finish
:java_found

if not defined ANDROID_HOME if defined ANDROID_SDK_ROOT set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
if defined ANDROID_HOME goto :sdk_found
call :probe_sdk "%LOCALAPPDATA%\Android\Sdk"
call :probe_sdk "%USERPROFILE%\AppData\Local\Android\Sdk"
call :probe_sdk "%ProgramFiles%\Android\Sdk"
call :probe_sdk "%ProgramFiles%\Android\android-sdk"
call :probe_sdk "C:\Android\Sdk"
call :probe_sdk "C:\Android\android-sdk"
if defined ANDROID_HOME goto :sdk_found
if exist "%LOCAL_PROPS%" goto :gradle_ready
echo [ERROR] Android SDK not found.
echo         Set ANDROID_HOME to an Android SDK directory, or add sdk.dir=... to:
echo         "%LOCAL_PROPS%"
set "EXIT_CODE=1"
goto :finish
:sdk_found
if not defined ANDROID_SDK_ROOT set "ANDROID_SDK_ROOT=%ANDROID_HOME%"

:gradle_ready
cd /d "%ANDROID_DIR%"
if errorlevel 1 goto :cd_failed
if defined GRADLE_CMD goto :dispatch
if exist "%ANDROID_DIR%\gradlew.bat" goto :dispatch
if exist "%WRAPPER_JAR%" goto :dispatch
echo [ERROR] Gradle wrapper not found at "%WRAPPER_JAR%".
echo         Restore the Gradle wrapper or set GRADLE to a Gradle launcher.
set "EXIT_CODE=1"
goto :finish

:cd_failed
echo [ERROR] Cannot enter the project directory "%ANDROID_DIR%".
set "EXIT_CODE=1"
goto :finish

rem --------------------------------------------------------------------------
rem  Dispatch the command.
rem --------------------------------------------------------------------------
:dispatch
if "%MODE%"=="raw" goto :run_raw
if /i "%COMMAND%"=="debug" goto :mode_standard_debug
if /i "%COMMAND%"=="builtin" goto :mode_builtin_debug
if /i "%COMMAND%"=="builtin-debug" goto :mode_builtin_debug
if /i "%COMMAND%"=="release" goto :mode_release
if /i "%COMMAND%"=="builtin-release" goto :mode_builtin_release
if /i "%COMMAND%"=="both" goto :mode_both
if /i "%COMMAND%"=="all" goto :mode_both
if /i "%COMMAND%"=="test" goto :mode_test
if /i "%COMMAND%"=="verify" goto :mode_verify
if /i "%COMMAND%"=="clean" goto :mode_clean
goto :usage_error

rem --------------------------------------------------------------------------
rem  Raw Gradle pass-through: arguments are forwarded unchanged.
rem --------------------------------------------------------------------------
:run_raw
echo [INFO] Forwarding arguments to Gradle: %*
echo.
call :run_gradle %*
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed
echo.
echo [DONE] Gradle finished successfully.
set "EXIT_CODE=0"
goto :finish

rem --------------------------------------------------------------------------
rem  APK build modes.
rem --------------------------------------------------------------------------
:mode_standard_debug
set "LABEL=Standard debug APK"
set "TASKS=assembleDebug"
set "GRADLE_PROPS="
set "APK_REL=%APP_DIR%\build\outputs\apk\debug\app-debug.apk"
goto :build_single

:mode_builtin_debug
if not exist "%BUILTIN_LIB%" goto :builtin_missing
set "LABEL=Debug APK with built-in clvk"
set "TASKS=assembleDebug"
set "GRADLE_PROPS=-PKATA_BUILTIN_CLVK=true"
set "APK_REL=%APP_DIR%\build\outputs\apk\debug\app-debug.apk"
goto :build_single

:mode_release
set "LABEL=Signed release APK"
set "TASKS=assembleRelease"
set "GRADLE_PROPS="
set "APK_REL=%APP_DIR%\build\outputs\apk\release\app-release.apk"
goto :prepare_release

:mode_builtin_release
if not exist "%BUILTIN_LIB%" goto :builtin_missing
set "LABEL=Signed release APK with built-in clvk"
set "TASKS=assembleRelease"
set "GRADLE_PROPS=-PKATA_BUILTIN_CLVK=true"
set "APK_REL=%APP_DIR%\build\outputs\apk\release\app-release.apk"
goto :prepare_release

:mode_test
set "LABEL=Debug unit tests"
set "TASKS=testDebugUnitTest"
set "GRADLE_PROPS="
set "APK_REL="
goto :build_single

:mode_verify
set "LABEL=Native library 16 KB alignment check"
set "TASKS=:app:verifyNative16k"
set "GRADLE_PROPS="
set "APK_REL="
goto :build_single

:mode_clean
set "LABEL=Clean"
set "TASKS=clean"
set "GRADLE_PROPS="
set "APK_REL="
set "DO_CLEAN="
goto :build_single

rem --------------------------------------------------------------------------
rem  Release signing: expose the documented KATA_ANDROID_* environment
rem  variables to Gradle as project properties without printing the secrets.
rem --------------------------------------------------------------------------
:prepare_release
if defined KATA_ANDROID_KEYSTORE set "ORG_GRADLE_PROJECT_KATA_ANDROID_KEYSTORE=%KATA_ANDROID_KEYSTORE%"
if defined KATA_ANDROID_KEY_ALIAS set "ORG_GRADLE_PROJECT_KATA_ANDROID_KEY_ALIAS=%KATA_ANDROID_KEY_ALIAS%"
if defined KATA_ANDROID_KEYSTORE_PASSWORD set "ORG_GRADLE_PROJECT_KATA_ANDROID_KEYSTORE_PASSWORD=%KATA_ANDROID_KEYSTORE_PASSWORD%"
if defined KATA_ANDROID_KEY_PASSWORD set "ORG_GRADLE_PROJECT_KATA_ANDROID_KEY_PASSWORD=%KATA_ANDROID_KEY_PASSWORD%"
if defined KATA_ANDROID_KEYSTORE_PASSWORD goto :release_ks_ok
if defined ORG_GRADLE_PROJECT_KATA_ANDROID_KEYSTORE_PASSWORD goto :release_ks_ok
goto :release_missing_passwords
:release_ks_ok
if defined KATA_ANDROID_KEY_PASSWORD goto :release_key_ok
if defined ORG_GRADLE_PROJECT_KATA_ANDROID_KEY_PASSWORD goto :release_key_ok
goto :release_missing_passwords
:release_key_ok
if defined KATA_ANDROID_KEYSTORE goto :build_single
if defined ORG_GRADLE_PROJECT_KATA_ANDROID_KEYSTORE goto :build_single
if not exist "%DEFAULT_KEYSTORE%" goto :release_missing_keystore
goto :build_single

:release_missing_passwords
echo [ERROR] Release signing passwords are not set.
echo.
echo In this same Command Prompt window, set your real passwords first:
echo.
echo   set "KATA_ANDROID_KEYSTORE_PASSWORD=REPLACE_WITH_KEYSTORE_PASSWORD"
echo   set "KATA_ANDROID_KEY_PASSWORD=REPLACE_WITH_KEY_PASSWORD"
echo.
echo Then run this command again in the same window.
echo Optional overrides: KATA_ANDROID_KEYSTORE, KATA_ANDROID_KEY_ALIAS.
set "EXIT_CODE=1"
goto :finish

:release_missing_keystore
echo [ERROR] Release keystore not found at "%DEFAULT_KEYSTORE%".
echo         Put the keystore there or set KATA_ANDROID_KEYSTORE to its path.
set "EXIT_CODE=1"
goto :finish

:builtin_missing
echo [ERROR] Built-in clvk driver not found at "%BUILTIN_LIB%".
echo         Restore app\builtinLibs, or use the standard variant.
set "EXIT_CODE=1"
goto :finish

rem --------------------------------------------------------------------------
rem  Single Gradle task build.
rem --------------------------------------------------------------------------
:build_single
echo.
echo ============================================================
echo   KataGO Android - %LABEL%
echo ============================================================
echo   Project : "%ANDROID_DIR%"
echo   Java    : "%JAVA_EXE%"
if defined ANDROID_HOME echo   SDK     : "%ANDROID_HOME%"
if defined GRADLE_PROPS echo   Variant : built-in clvk driver
echo   Gradle  : %TASKS% %GRADLE_PROPS% %GRADLE_COMMON%
echo ============================================================
echo.
if not defined DO_CLEAN goto :skip_pre_clean
echo [INFO] Cleaning previous build outputs...
call :run_gradle clean %GRADLE_COMMON%
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed
:skip_pre_clean
call :run_gradle %TASKS% %GRADLE_PROPS% %GRADLE_COMMON%
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed
if not defined APK_REL goto :task_success
if not exist "%APK_REL%" goto :artifact_missing
echo.
for %%A in ("%APK_REL%") do echo [OK] APK: "%%~fA"  ^(%%~zA bytes^)
if exist "%APK_REL%.idsig" echo [OK] V4 signature: "%APK_REL%.idsig"
echo.
echo [DONE] %LABEL% built successfully.
set "EXIT_CODE=0"
goto :finish

:task_success
echo.
echo [DONE] %LABEL% finished successfully.
set "EXIT_CODE=0"
goto :finish

:artifact_missing
echo.
echo [ERROR] Gradle reported success but the APK was not found at:
echo         "%APK_REL%"
set "EXIT_CODE=1"
goto :finish

:build_failed
echo.
echo [ERROR] Gradle exited with code %GRADLE_RC%.
echo         See the Gradle output above for details.
set "EXIT_CODE=%GRADLE_RC%"
if "%EXIT_CODE%"=="0" set "EXIT_CODE=1"
goto :finish

rem --------------------------------------------------------------------------
rem  Build both debug flavours. Gradle writes both to app-debug.apk, so the
rem  standard one is archived before the built-in one overwrites it.
rem --------------------------------------------------------------------------
:mode_both
if not exist "%BUILTIN_LIB%" goto :builtin_missing
set "STD_APK=%APP_DIR%\build\outputs\apk\debug\app-debug.apk"
set "STD_IDSIG=%STD_APK%.idsig"
set "STD_COPY=%APP_DIR%\build\outputs\apk\debug\KataGO-Android-standard-debug.apk"
set "STD_COPY_IDSIG=%STD_COPY%.idsig"
set "BUILTIN_COPY=%APP_DIR%\build\outputs\apk\debug\KataGO-Android-builtin-debug.apk"
set "BUILTIN_COPY_IDSIG=%BUILTIN_COPY%.idsig"
set "APK_REL=%STD_APK%"
echo.
echo ============================================================
echo   KataGO Android - Both debug variants
echo ============================================================
echo   Project : "%ANDROID_DIR%"
echo   Java    : "%JAVA_EXE%"
if defined ANDROID_HOME echo   SDK     : "%ANDROID_HOME%"
echo   Gradle  : assembleDebug %GRADLE_COMMON%
echo ============================================================
echo.
if not defined DO_CLEAN goto :both_standard
echo [INFO] Cleaning previous build outputs...
call :run_gradle clean %GRADLE_COMMON%
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed

:both_standard
echo [INFO] Building the standard debug APK...
call :run_gradle assembleDebug %GRADLE_COMMON%
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed
if not exist "%STD_APK%" goto :artifact_missing
if not exist "%STD_IDSIG%" goto :idsig_missing
copy /y "%STD_APK%" "%STD_COPY%" >nul
if errorlevel 1 goto :copy_failed
copy /y "%STD_IDSIG%" "%STD_COPY_IDSIG%" >nul
if errorlevel 1 goto :copy_failed
echo [OK] Standard debug APK: "%STD_COPY%"
echo [OK] Standard debug V4 signature: "%STD_COPY_IDSIG%"

echo.
echo [INFO] Building the debug APK with built-in clvk...
call :run_gradle assembleDebug -PKATA_BUILTIN_CLVK=true %GRADLE_COMMON%
set "GRADLE_RC=%ERRORLEVEL%"
if not "%GRADLE_RC%"=="0" goto :build_failed
if not exist "%STD_APK%" goto :artifact_missing
if not exist "%STD_IDSIG%" goto :idsig_missing
copy /y "%STD_APK%" "%BUILTIN_COPY%" >nul
if errorlevel 1 goto :copy_failed
copy /y "%STD_IDSIG%" "%BUILTIN_COPY_IDSIG%" >nul
if errorlevel 1 goto :copy_failed
echo [OK] Built-in debug APK: "%BUILTIN_COPY%"
echo [OK] Built-in debug V4 signature: "%BUILTIN_COPY_IDSIG%"
echo [INFO] app-debug.apk now contains the built-in variant.
echo.
echo [DONE] Both debug variants built successfully.
set "EXIT_CODE=0"
goto :finish

:copy_failed
echo [ERROR] Failed to archive the debug APK or its V4 signature.
set "EXIT_CODE=1"
goto :finish

:idsig_missing
echo [ERROR] Gradle did not generate the V4 signature sidecar:
echo         "%STD_IDSIG%"
echo         Make sure enableV4Signing is true for the debug signing config.
set "EXIT_CODE=1"
goto :finish

rem --------------------------------------------------------------------------
rem  Help.
rem --------------------------------------------------------------------------
:show_help
call :print_usage
set "EXIT_CODE=0"
goto :finish

:usage_error
call :print_usage
set "EXIT_CODE=2"
goto :finish

rem --------------------------------------------------------------------------
rem  Leave the window open only when launched without arguments from Explorer.
rem --------------------------------------------------------------------------
:finish
call :maybe_pause
endlocal & exit /b %EXIT_CODE%

rem ==========================================================================
rem  Subroutines
rem ==========================================================================

:run_gradle
if defined GRADLE_CMD goto :run_gradle_custom
if exist "%ANDROID_DIR%\gradlew.bat" goto :run_gradle_project
"%JAVA_EXE%" -Xmx64m -Xms64m -Dorg.gradle.appname=gradlew -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*
exit /b %ERRORLEVEL%
:run_gradle_project
call "%ANDROID_DIR%\gradlew.bat" %*
exit /b %ERRORLEVEL%
:run_gradle_custom
call "%GRADLE_CMD%" %*
exit /b %ERRORLEVEL%

:probe_sdk
if defined ANDROID_HOME exit /b 0
if exist "%~1\platforms" set "ANDROID_HOME=%~1"
exit /b 0

:maybe_pause
if not defined NO_ARGS exit /b 0
if defined KATA_NO_PAUSE exit /b 0
echo %cmdcmdline% | find /i "%~nx0" >nul
if errorlevel 1 exit /b 0
echo.
echo Press any key to close this window...
pause >nul
exit /b 0

:print_usage
echo KataGO Android - Windows build script
echo.
echo Usage:
echo   "%~nx0" [command] [options]
echo.
echo Commands:
echo   debug                 Build the standard debug APK. This is the default.
echo   builtin               Build the debug APK with the built-in clvk driver.
echo   builtin-debug         Same as "builtin".
echo   release               Build a signed standard release APK.
echo   builtin-release       Build a signed release APK with the built-in driver.
echo   both                  Build both standard and built-in debug APKs.
echo   all                   Same as "both".
echo   test                  Run the debug unit tests.
echo   verify                Check bundled native libraries for 16 KB alignment.
echo   clean                 Delete Gradle build outputs.
echo   help                  Show this help.
echo.
echo Options for the commands above:
echo   --clean               Run Gradle clean before building.
echo   --offline             Run Gradle without network access.
echo   --no-daemon           Do not reuse the Gradle daemon.
echo   --info                Run Gradle with info logging.
echo   --stacktrace          Print stack traces when Gradle fails.
echo.
echo Raw Gradle mode:
echo   Any other first argument is forwarded to Gradle with all remaining
echo   arguments, for example:
echo     "%~nx0" assembleDebug --stacktrace
echo     "%~nx0" installDebug -PKATA_BUILTIN_CLVK=true
echo     "%~nx0" :app:tasks --all
echo.
echo Environment:
echo   JAVA_HOME             JDK 17 or newer. Android Studio JBR is auto-detected.
echo   ANDROID_HOME          Android SDK. Common locations are auto-detected.
echo   GRADLE                Optional Gradle launcher override, full path.
echo   KATA_ANDROID_KEYSTORE, KATA_ANDROID_KEY_ALIAS,
echo   KATA_ANDROID_KEYSTORE_PASSWORD, KATA_ANDROID_KEY_PASSWORD
echo                         Release signing overrides. The release commands
echo                         require both passwords; values are never printed.
echo.
echo The script packages the prebuilt arm64-v8a native libraries. It does not
echo cross-compile KataGo or clvk on Windows.
exit /b 0
