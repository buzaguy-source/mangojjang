@echo off
setlocal EnableExtensions EnableDelayedExpansion
chcp 949 >nul
title 망고짱 알람 - 실제 울림 APK 자동 빌드 (v4)
color 0B

rem ==================================================================
rem  망고짱 알람 - 실제 알람 울림 + 전체화면 알람 + 부팅 복원 빌드
rem  소스 파일 위치를 스스로 찾아서 넣습니다.
rem  아래 네 줄의 경로가 내 PC와 다르면 고쳐 주세요.
rem ==================================================================
set "PROJECT=C:\Users\suichi\AndroidStudioProjects"
set "JAVA_HOME=D:\Android\Android Studio\jbr"
set "APK_DIR=D:\Android\APK"
set "APK_NAME=MangoJjangAlarm-debug.apk"

set "SRC=%~dp0src"
set "TOOLS=%~dp0tools"
set "LOG=%~dp0last_build_log.txt"
set "BACKUP_NAME=_mango_build_backup"

echo ============================================================
echo  망고짱 알람 - 실제 울림 APK 자동 빌드 (v4)
echo ============================================================
echo  프로젝트 : %PROJECT%
echo  Java     : %JAVA_HOME%
echo  APK 폴더 : %APK_DIR%
echo.

if not exist "%SRC%\MainActivity.kt" goto E_SRC
if not exist "%SRC%\AlarmModel.kt" goto E_SRC
if not exist "%SRC%\MangoAudio.kt" goto E_SRC
if not exist "%SRC%\AlarmReceiver.kt" goto E_SRC
if not exist "%SRC%\AlarmService.kt" goto E_SRC
if not exist "%SRC%\AlarmRingActivity.kt" goto E_SRC
if not exist "%TOOLS%\PlaceSources.ps1" goto E_SRC
if not exist "%TOOLS%\PatchManifest.ps1" goto E_SRC

call :FIND_PROJECT
call :FIND_JAVA

if not exist "%PROJECT%\gradlew.bat" goto E_GRADLE
if not exist "%JAVA_HOME%\bin\java.exe" goto E_JAVA

set "BACKUP=%PROJECT%\%BACKUP_NAME%"
if not exist "%BACKUP%" md "%BACKUP%" >nul 2>nul

echo [1/5] 소스 위치 자동 판별 + 백업 + 새 소스 복사
powershell -NoProfile -ExecutionPolicy Bypass -File "%TOOLS%\PlaceSources.ps1" -ProjectRoot "%PROJECT%" -SrcDir "%SRC%" -BackupDir "%BACKUP%"
if errorlevel 1 goto E_PLACE
echo.

echo [2/5] AndroidManifest.xml 자동 수정
echo       (권한, 알람 서비스, 알람 리시버, 부팅 리시버, 알람 화면)
powershell -NoProfile -ExecutionPolicy Bypass -File "%TOOLS%\PatchManifest.ps1" -ProjectRoot "%PROJECT%"
if errorlevel 1 goto E_PATCH
echo.

echo [3/5] APK 빌드 - 몇 분 걸립니다. 창을 닫지 마세요.
set "PATH=%JAVA_HOME%\bin;%PATH%"
pushd "%PROJECT%"
call gradlew.bat --no-daemon assembleDebug > "%LOG%" 2>&1
set "BUILD_RC=%ERRORLEVEL%"
popd
if not "%BUILD_RC%"=="0" goto E_BUILD
echo.

echo [4/5] APK 파일 찾기
set "APKSRC=%PROJECT%\app\build\outputs\apk\debug\app-debug.apk"
if not exist "%APKSRC%" if exist "%PROJECT%\app\build\outputs\apk" (
  for /r "%PROJECT%\app\build\outputs\apk" %%f in (*debug*.apk) do set "APKSRC=%%f"
)
if not exist "%APKSRC%" goto E_NOAPK
if not exist "%APK_DIR%" md "%APK_DIR%" >nul 2>nul

echo [5/5] APK 복사
copy /Y "%APKSRC%" "%APK_DIR%\%APK_NAME%" >nul
if errorlevel 1 goto E_COPYAPK

echo.
echo ============================================================
echo  성공 : 새 APK 가 만들어졌습니다.
echo  APK  : %APK_DIR%\%APK_NAME%
echo  백업 : %BACKUP%
echo ============================================================
echo  휴대폰 설치
echo   1) APK 파일을 휴대폰으로 옮긴 뒤 실행해서 설치
echo   2) 기존 앱 위에 업데이트로 설치됩니다 (알람 데이터는 그대로)
echo.
echo  설치 후 휴대폰 설정 (한 번만)
echo   - 설정 ^> 앱 ^> 망고짱 알람 ^> 알림 : 허용
echo   - 특별 권한 ^> 알람 및 리마인더 : 허용
echo   - 특별 권한 ^> 전체 화면 알림 : 허용
echo   - 배터리 : 제한 없음
echo   - HyperOS : 자동 시작 허용, 잠금화면 알림 표시
echo.
echo  시험 : 2분 뒤 알람을 만들고 화면을 꺼 두세요.
echo.
pause
exit /b 0

:FIND_PROJECT
if exist "%PROJECT%\gradlew.bat" if exist "%PROJECT%\app\src\main\AndroidManifest.xml" exit /b 0
set "FOUND="
if exist "%USERPROFILE%\AndroidStudioProjects" (
  for /d %%d in ("%USERPROFILE%\AndroidStudioProjects\*") do (
    if not defined FOUND if exist "%%d\gradlew.bat" if exist "%%d\app\src\main\AndroidManifest.xml" set "FOUND=%%d"
  )
)
if defined FOUND set "PROJECT=%FOUND%"
exit /b 0

:FIND_JAVA
if exist "%JAVA_HOME%\bin\java.exe" exit /b 0
if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"
if not exist "%JAVA_HOME%\bin\java.exe" if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
exit /b 0

:E_SRC
echo [E1] src 또는 tools 폴더의 파일이 없습니다.
echo      BAT 파일, src 폴더, tools 폴더를 같은 위치에 두세요.
goto FAIL

:E_GRADLE
echo [E2] gradlew.bat 을 찾지 못했습니다.
echo      현재 PROJECT : %PROJECT%
echo      BAT 위쪽 PROJECT 값을 실제 앱 프로젝트 폴더로 고치세요.
goto FAIL

:E_JAVA
echo [E3] java.exe 를 찾지 못했습니다.
echo      현재 JAVA_HOME : %JAVA_HOME%
echo      BAT 위쪽 JAVA_HOME 값을 Android Studio 의 jbr 폴더로 고치세요.
goto FAIL

:E_PLACE
echo [E4] 소스 파일 위치 정리에 실패했습니다.
echo      위쪽 [E3-1] / [E3-2] 안내를 확인해 주세요.
goto FAIL

:E_PATCH
echo [E5] AndroidManifest.xml 자동 수정에 실패했습니다.
echo      백업으로 되돌리려면 %BACKUP% 폴더를 확인하세요.
goto FAIL

:E_BUILD
echo [E6] APK 빌드에 실패했습니다.
echo      같은 폴더의 last_build_log.txt 마지막 30줄을 보내 주세요.
goto FAIL

:E_NOAPK
echo [E7] 빌드는 끝났지만 APK 파일을 찾지 못했습니다.
echo      last_build_log.txt 마지막 30줄을 보내 주세요.
goto FAIL

:E_COPYAPK
echo [E8] APK 복사에 실패했습니다.
echo       %APK_DIR% 폴더 권한을 확인하세요.
goto FAIL

:FAIL
echo.
echo 작업이 중단되었습니다. 위 안내를 확인해 주세요.
echo 되돌리기 : %BACKUP% 폴더의 파일을 원래 위치로 복사
if exist "%BACKUP%" dir /b "%BACKUP%"
pause
exit /b 1
